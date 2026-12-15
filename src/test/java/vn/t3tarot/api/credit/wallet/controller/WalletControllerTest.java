package vn.t3tarot.api.credit.wallet.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import vn.t3tarot.api.credit.CreditIntegrationTest;
import vn.t3tarot.api.credit.CreditTestProperties;

class WalletControllerTest extends CreditIntegrationTest {

    private static final String PATH = "/credits/wallet";
    private static final String NOT_AUTHENTICATED = "error.auth.unauthenticated";
    private static final String FORBIDDEN = "error.auth.forbidden";
    private static final Instant LAST_MILLI_OF_DAY_7_VN = Instant.parse("2026-11-07T16:59:59.999Z");
    private static final Instant FIRST_MILLI_OF_DAY_8_VN = Instant.parse("2026-11-07T17:00:00.000Z");

    private ResultActions view(UUID userId) throws Exception {
        return mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)));
    }

    @Nested
    class ForANewUser {

        @Test
        void createsTheWalletOnFirstViewWithTheFirstGrant() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(noonOf(day(1)));

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.freeBalance").value(GRANT))
                    .andExpect(jsonPath("$.paidBalance").value(0))
                    .andExpect(jsonPath("$.totalBalance").value(GRANT))
                    .andExpect(jsonPath("$.cycleNo").value(1))
                    .andExpect(jsonPath("$.cycleStartDate").value("2026-11-01"))
                    .andExpect(jsonPath("$.cycleEndDate").value("2026-11-07"))
                    .andExpect(jsonPath("$.nextGrantDate").value("2026-11-08"))
                    .andExpect(jsonPath("$.nextGrantTokens").value(GRANT))
                    .andExpect(jsonPath("$.isNextGrantEligible").value(false));

            assertThat(countLedger(userId, "GRANT")).isEqualTo(1);
        }

        @Test
        void carriesThePriceListOfTheCurrentVersion() throws Exception {
            UUID userId = createUser();

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pricing.priceVersion").value(CreditTestProperties.PRICE_VERSION))
                    .andExpect(jsonPath("$.pricing.spreads.length()").value(4))
                    .andExpect(jsonPath("$.pricing.spreads[0].spreadType").value("ONE_CARD"))
                    .andExpect(jsonPath("$.pricing.spreads[0].cardCount").value(1))
                    .andExpect(jsonPath("$.pricing.spreads[0].cost").value(10))
                    .andExpect(jsonPath("$.pricing.spreads[3].spreadType").value("SEVEN_CARD"))
                    .andExpect(jsonPath("$.pricing.spreads[3].cost").value(25))
                    .andExpect(jsonPath("$.pricing.questionSurcharge").value(5))
                    .andExpect(jsonPath("$.pricing.minQuestions").value(1))
                    .andExpect(jsonPath("$.pricing.maxQuestions").value(3));
        }

        @Test
        void answersTheSameWalletWhenViewedTwice() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(noonOf(day(3)));

            view(userId).andExpect(status().isOk());
            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.freeBalance").value(GRANT))
                    .andExpect(jsonPath("$.cycleNo").value(1));

            assertThat(countLedger(userId, "GRANT")).isEqualTo(1);
        }

        @Test
        void exposesNoInternalFields() throws Exception {
            UUID userId = createUser();

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(10))
                    .andExpect(jsonPath("$.userId").doesNotExist());
        }
    }

    @Nested
    class Eligibility {

        @Test
        void isEligibleWhenTheUserWasActiveInTheCycle() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            recordActivity(userId, day(2));
            clock.freezeAt(noonOf(day(3)));

            view(userId).andExpect(status().isOk()).andExpect(jsonPath("$.isNextGrantEligible").value(true));
        }

        @Test
        void ignoresAUserIdSentInTheQuery() throws Exception {
            UUID caller = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            UUID other = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            recordActivity(other, day(2));
            clock.freezeAt(noonOf(day(3)));

            mockMvc.perform(get(PATH)
                            .param("userId", other.toString())
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(caller)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isNextGrantEligible").value(false));

            assertThat(countLedger(other, "GRANT")).isZero();
        }
    }

    @Nested
    class AtTheVietnamMidnightBoundary {

        @Test
        void staysInCycleOneUntilTheLastMilliOfDaySeven() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            recordActivity(userId, day(7));
            clock.freezeAt(LAST_MILLI_OF_DAY_7_VN);

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cycleNo").value(1))
                    .andExpect(jsonPath("$.cycleStartDate").value("2026-11-01"))
                    .andExpect(jsonPath("$.freeBalance").value(GRANT))
                    .andExpect(jsonPath("$.isNextGrantEligible").value(true));

            assertThat(countLedger(userId, "EXPIRE")).isZero();
        }

        @Test
        void grantsANewCycleAtTheFirstMilliOfDayEightWhenActiveOnDaySeven() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            recordActivity(userId, day(7));
            clock.freezeAt(FIRST_MILLI_OF_DAY_8_VN);

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cycleNo").value(2))
                    .andExpect(jsonPath("$.cycleStartDate").value("2026-11-08"))
                    .andExpect(jsonPath("$.freeBalance").value(GRANT));

            assertThat(countLedger(userId, "GRANT")).isEqualTo(2);
            assertThat(countLedger(userId, "EXPIRE")).isEqualTo(1);
        }

        @Test
        void grantsNothingAtDayEightWhenTheUserWasNeverActive() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(FIRST_MILLI_OF_DAY_8_VN);

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cycleNo").value(2))
                    .andExpect(jsonPath("$.freeBalance").value(0))
                    .andExpect(jsonPath("$.totalBalance").value(0));
        }

        @Test
        void keepsPaidTokensWhenFreeTokensExpire() throws Exception {
            UUID userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
            clock.freezeAt(noonOf(day(1)));
            view(userId).andExpect(status().isOk());
            setBalances(userId, 20, 30);
            clock.freezeAt(FIRST_MILLI_OF_DAY_8_VN);

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.freeBalance").value(0))
                    .andExpect(jsonPath("$.paidBalance").value(30))
                    .andExpect(jsonPath("$.totalBalance").value(30));
        }
    }

    @Nested
    class WhenAccessIsNotAllowed {

        @Test
        void rejectsARequestWithoutToken() throws Exception {
            mockMvc.perform(get(PATH))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void refusesAnAccountThatIsNotActiveAndCreatesNoWallet() throws Exception {
            UUID userId = createUser("BLOCKED", 7, "LOCKED");

            view(userId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));

            assertThat(scalar(Long.class, "SELECT count(*) FROM credit_wallet WHERE user_id = ?", userId)).isZero();
        }

        @Test
        void refusesATokenOfAUserThatDoesNotExist() throws Exception {
            view(UUID.randomUUID()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }

        @Test
        void rejectsWritingMethods() throws Exception {
            UUID userId = createUser();

            mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                    .andExpect(status().isMethodNotAllowed());
        }
    }
}
