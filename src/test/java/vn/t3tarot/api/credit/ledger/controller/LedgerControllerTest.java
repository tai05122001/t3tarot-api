package vn.t3tarot.api.credit.ledger.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import vn.t3tarot.api.credit.CreditIntegrationTest;

class LedgerControllerTest extends CreditIntegrationTest {

    private static final String PATH = "/credits/ledger";
    private static final String NOT_AUTHENTICATED = "error.auth.unauthenticated";
    private static final String FORBIDDEN = "error.auth.forbidden";
    private static final String INVALID_PARAM = "error.invalid_param.is_invalid";

    private ResultActions list(UUID userId, String... queryPairs) throws Exception {
        var request = get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId));
        for (int index = 0; index < queryPairs.length; index += 2) {
            request.param(queryPairs[index], queryPairs[index + 1]);
        }
        return mockMvc.perform(request);
    }

    private void insertGrant(UUID userId, int cycleNo) {
        jdbcClient.sql("""
                        INSERT INTO credit_ledger (user_id, entry_type, amount, free_delta, paid_delta,
                                                   balance_after, cycle_no, price_version)
                        VALUES (:userId, 'GRANT', 50, 50, 0, 50, :cycleNo, :priceVersion)
                        """)
                .param("userId", userId)
                .param("cycleNo", cycleNo)
                .param("priceVersion", "2026-12-v1")
                .update();
    }

    @Nested
    class Listing {

        @Test
        void returnsAnEmptyPageForAUserWithoutEntries() throws Exception {
            UUID userId = createUser();

            list(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(0))
                    .andExpect(jsonPath("$.totalItems").value(0))
                    .andExpect(jsonPath("$.totalPages").value(0))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        void returnsEntriesNewestFirstWithEveryField() throws Exception {
            UUID userId = createUser();
            insertGrant(userId, 1);
            insertGrant(userId, 2);
            insertGrant(userId, 3);

            list(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(3))
                    .andExpect(jsonPath("$.items.length()").value(3))
                    .andExpect(jsonPath("$.items[0].cycleNo").value(3))
                    .andExpect(jsonPath("$.items[1].cycleNo").value(2))
                    .andExpect(jsonPath("$.items[2].cycleNo").value(1))
                    .andExpect(jsonPath("$.items[0].type").value("GRANT"))
                    .andExpect(jsonPath("$.items[0].amount").value(50))
                    .andExpect(jsonPath("$.items[0].freeDelta").value(50))
                    .andExpect(jsonPath("$.items[0].paidDelta").value(0))
                    .andExpect(jsonPath("$.items[0].balanceAfter").value(50))
                    .andExpect(jsonPath("$.items[0].priceVersion").value("2026-12-v1"))
                    .andExpect(jsonPath("$.items[0].occurredAt").exists())
                    .andExpect(jsonPath("$.items[0].userId").doesNotExist());
        }

        @Test
        void pagesThroughTheEntries() throws Exception {
            UUID userId = createUser();
            for (int cycleNo = 1; cycleNo <= 5; cycleNo++) {
                insertGrant(userId, cycleNo);
            }

            list(userId, "page", "0", "size", "2")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(2))
                    .andExpect(jsonPath("$.items[0].cycleNo").value(5))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andExpect(jsonPath("$.hasNext").value(true));
            list(userId, "page", "2", "size", "2")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].cycleNo").value(1))
                    .andExpect(jsonPath("$.hasNext").value(false));
            list(userId, "page", "9", "size", "2")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(0));
        }

        @Test
        void neverShowsEntriesOfAnotherUser() throws Exception {
            UUID caller = createUser();
            UUID other = createUser();
            insertGrant(other, 1);
            insertGrant(other, 2);

            list(caller)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(0))
                    .andExpect(jsonPath("$.items.length()").value(0));
        }

        @Test
        void ignoresAUserIdSentInTheQuery() throws Exception {
            UUID caller = createUser();
            UUID other = createUser();
            insertGrant(other, 1);

            list(caller, "userId", other.toString())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(0));
        }
    }

    @Nested
    class WhenParametersAreInvalid {

        @ParameterizedTest
        @ValueSource(strings = {"page=-1", "size=0", "size=51", "page=abc", "size=abc"})
        void rejectsOutOfRangeOrMalformedPaging(String parameter) throws Exception {
            UUID userId = createUser();
            String[] pair = parameter.split("=");

            list(userId, pair[0], pair[1])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(INVALID_PARAM));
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
        void refusesAnAccountThatIsNotActive() throws Exception {
            UUID userId = createUser("BLOCKED", 7, "LOCKED");
            insertGrant(userId, 1);

            list(userId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }

        @Test
        void refusesATokenOfAUserThatDoesNotExist() throws Exception {
            list(UUID.randomUUID()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }

        @Test
        void offersNoWayToDeleteEntries() throws Exception {
            UUID userId = createUser();

            mockMvc.perform(delete(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                    .andExpect(status().isMethodNotAllowed());
        }
    }
}
