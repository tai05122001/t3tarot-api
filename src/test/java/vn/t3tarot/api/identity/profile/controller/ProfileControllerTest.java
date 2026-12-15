package vn.t3tarot.api.identity.profile.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.identity.ProfileFixtures;
import vn.t3tarot.api.reading.ReadingFixtures;

class ProfileControllerTest extends ApiIntegrationTest {

    private static final String PATH = "/users/me";
    private static final Instant NOON_DEC_14_VN = Instant.parse("2026-12-14T05:00:00Z");
    private static final Instant IN_A_WEEK = NOON_DEC_14_VN.plus(Duration.ofDays(7));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final String NOT_AUTHENTICATED = "error.auth.unauthenticated";
    private static final String FORBIDDEN = "error.auth.forbidden";
    private static final String EMOJI = new String(Character.toChars(0x1F52E));

    private ProfileFixtures profileFixtures;
    private ReadingFixtures readingFixtures;

    @BeforeEach
    void provideFixtures() {
        clock.freezeAt(NOON_DEC_14_VN);
        profileFixtures = new ProfileFixtures(jdbcClient);
        readingFixtures = new ReadingFixtures(jdbcClient, ensureActiveContent());
    }

    private ResultActions view(UUID userId) throws Exception {
        return mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)));
    }

    private MockHttpServletRequestBuilder patchRequest(UUID userId, String key, String body) {
        MockHttpServletRequestBuilder request = patch(PATH)
                .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        return key == null ? request : request.header(IdempotencyKey.HEADER_NAME, key);
    }

    private ResultActions update(UUID userId, String body) throws Exception {
        return mockMvc.perform(patchRequest(userId, UUID.randomUUID().toString(), body));
    }

    private static String bodyOf(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String storedDisplayName(UUID userId) {
        return jdbcClient.sql("SELECT display_name FROM app_user WHERE id = :id")
                .param("id", userId)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    private String storedReversalMode(UUID userId) {
        return scalar(String.class, "SELECT reversal_mode FROM app_user WHERE id = ?", userId);
    }

    private void assertNothingChanged(UUID userId) {
        assertThat(storedDisplayName(userId)).isNull();
        assertThat(storedReversalMode(userId)).isEqualTo("BLOCKED");
    }

    @Nested
    class ViewingTheProfile {

        @Test
        void answersUnauthorizedWithoutAToken() throws Exception {
            mockMvc.perform(get(PATH))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void returnsEveryFieldOfAnAccountWithPasswordLoginAndVerifiedEmail() throws Exception {
            UUID userId = createUser("OFF", 14, "ACTIVE");
            profileFixtures.passwordLogin(userId, "Ctrl_Full_Tester");
            profileFixtures.identity(userId, "EMAIL", "someone@example.test", true, "2026-11-01T00:00:00Z");
            profileFixtures.displayName(userId, "Placeholder name");
            jdbcClient.sql("UPDATE app_user SET created_at = CAST(:createdAt AS timestamptz) WHERE id = :id")
                    .param("createdAt", "2026-11-21T05:00:00Z")
                    .param("id", userId)
                    .update();

            String body = bodyOf(view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value(userId.toString()))
                    .andExpect(jsonPath("$.username").value("Ctrl_Full_Tester"))
                    .andExpect(jsonPath("$.displayName").value("Placeholder name"))
                    .andExpect(jsonPath("$.email").value("someone@example.test"))
                    .andExpect(jsonPath("$.reversalMode").value("OFF"))
                    .andExpect(jsonPath("$.questionRetentionDays").value(14))
                    .andExpect(jsonPath("$.readingCount").value(0))
                    .andExpect(jsonPath("$.createdAt").value("2026-11-21T05:00:00Z")));

            assertThat(body).doesNotContain("maskedEmail");
        }

        @Test
        void returnsNullUsernameAndDisplayNameForAGoogleOnlyAccount() throws Exception {
            UUID userId = createUser();
            profileFixtures.identity(userId, "GOOGLE", "google.user@example.test", true, "2026-11-01T00:00:00Z");

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.username").value(nullValue()))
                    .andExpect(jsonPath("$.displayName").value(nullValue()))
                    .andExpect(jsonPath("$.email").value("google.user@example.test"));
        }

        @Test
        void returnsNullEmailWhenNoIdentityIsVerified() throws Exception {
            UUID userId = createUser();
            profileFixtures.passwordLogin(userId, "ctrl_noemail_tester");
            profileFixtures.identity(userId, "EMAIL", "someone@example.test", false, "2026-11-01T00:00:00Z");

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value(nullValue()))
                    .andExpect(jsonPath("$.username").value("ctrl_noemail_tester"));
        }

        @Test
        void countsReadingsOfTheCallerInAnyStatusAndNoOthers() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();
            readingFixtures.daily(userA, TODAY, NOON_DEC_14_VN, IN_A_WEEK, 16, false);
            readingFixtures.spread(
                    userA, NOON_DEC_14_VN, IN_A_WEEK, "THREE_CARD", "LOVE", "ONE_MONTH", "COMPLETED", List.of(1, 2, 3));
            readingFixtures.spread(
                    userA, NOON_DEC_14_VN, IN_A_WEEK, "THREE_CARD", "LOVE", "ONE_MONTH", "FAILED", List.of(4, 5, 6));
            readingFixtures.spreadWithoutCards(userA, NOON_DEC_14_VN, IN_A_WEEK);
            readingFixtures.daily(userB, TODAY, NOON_DEC_14_VN, IN_A_WEEK, 1, false);

            view(userA).andExpect(status().isOk()).andExpect(jsonPath("$.readingCount").value(4));
            view(userB).andExpect(status().isOk()).andExpect(jsonPath("$.readingCount").value(1));
        }

        @ParameterizedTest
        @ValueSource(strings = {"LOCKED", "DELETED"})
        void answersForbiddenForAnAccountThatIsNotActive(String accountStatus) throws Exception {
            UUID userId = createUser("BLOCKED", 7, accountStatus);

            view(userId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }

        @Test
        void answersForbiddenForATokenOfAnUnknownUser() throws Exception {
            view(UUID.randomUUID()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }
    }

    @Nested
    class ChangingTheProfile {

        @Test
        void answersUnauthorizedWithoutAToken() throws Exception {
            mockMvc.perform(patch(PATH)
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"displayName\":\"x\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void changesOnlyTheDisplayNameAndTrimsIt() throws Exception {
            UUID userId = createUser("OFF", 7, "ACTIVE");

            update(userId, "{\"displayName\":\"  Placeholder name  \"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.displayName").value("Placeholder name"))
                    .andExpect(jsonPath("$.reversalMode").value("OFF"));

            assertThat(storedDisplayName(userId)).isEqualTo("Placeholder name");
            assertThat(storedReversalMode(userId)).isEqualTo("OFF");
        }

        @Test
        void changesOnlyTheReversalMode() throws Exception {
            UUID userId = createUser();
            profileFixtures.displayName(userId, "Kept name");

            update(userId, "{\"reversalMode\":\"OFF\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.displayName").value("Kept name"))
                    .andExpect(jsonPath("$.reversalMode").value("OFF"));

            assertThat(storedDisplayName(userId)).isEqualTo("Kept name");
            assertThat(storedReversalMode(userId)).isEqualTo("OFF");
        }

        @Test
        void changesBothFieldsAtOnceAndTreatsNullAsAbsent() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"New name\",\"reversalMode\":\"OFF\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.displayName").value("New name"))
                    .andExpect(jsonPath("$.reversalMode").value("OFF"));
            update(userId, "{\"displayName\":null,\"reversalMode\":\"BLOCKED\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.displayName").value("New name"))
                    .andExpect(jsonPath("$.reversalMode").value("BLOCKED"));
        }

        @Test
        void answersWithTheSameBodyAsTheGetEndpointIncludingTheReadingCount() throws Exception {
            UUID userId = createUser();
            profileFixtures.passwordLogin(userId, "ctrl_patch_tester");
            profileFixtures.identity(userId, "GOOGLE", "google.user@example.test", true, "2026-11-01T00:00:00Z");
            readingFixtures.daily(userId, TODAY, NOON_DEC_14_VN, IN_A_WEEK, 16, false);
            readingFixtures.daily(userId, TODAY.minusDays(1), NOON_DEC_14_VN.minus(Duration.ofDays(1)), IN_A_WEEK, 2, false);

            String patched = bodyOf(update(userId, "{\"displayName\":\"New name\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.readingCount").value(2)));

            assertThat(patched).isEqualTo(bodyOf(view(userId)));
        }

        @Test
        void stampsTheUpdateTimeWithTheFrozenClock() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"New name\"}").andExpect(status().isOk());

            Instant updatedAt = scalar(OffsetDateTime.class, "SELECT updated_at FROM app_user WHERE id = ?", userId)
                    .toInstant();
            assertThat(updatedAt).isEqualTo(NOON_DEC_14_VN);
        }

        @Test
        void leavesExistingReadingsUntouched() throws Exception {
            UUID userId = createUser();
            UUID readingId = readingFixtures.daily(userId, TODAY, NOON_DEC_14_VN, IN_A_WEEK, 16, false);

            update(userId, "{\"reversalMode\":\"OFF\"}").andExpect(status().isOk());

            assertThat(scalar(String.class, "SELECT reversal_mode FROM reading WHERE id = ?", readingId))
                    .isEqualTo("BLOCKED");
        }

        @Test
        void changesOnlyTheRowOfTheCaller() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();

            update(userA, "{\"displayName\":\"Name of A\",\"reversalMode\":\"OFF\"}").andExpect(status().isOk());

            assertNothingChanged(userB);
        }

        @Test
        void ignoresAUserIdSentInTheBody() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();

            update(userA, "{\"userId\":\"" + userB + "\",\"displayName\":\"Name of A\"}").andExpect(status().isOk());

            assertThat(storedDisplayName(userA)).isEqualTo("Name of A");
            assertNothingChanged(userB);
        }

        @Test
        void acceptsExactlyFortyUnicodeCodePointsOfEmoji() throws Exception {
            UUID userId = createUser();

            String body = bodyOf(update(userId, "{\"displayName\":\"" + EMOJI.repeat(40) + "\"}")
                    .andExpect(status().isOk()));

            assertThat((String) JsonPath.read(body, "$.displayName")).isEqualTo(EMOJI.repeat(40));
            assertThat(storedDisplayName(userId)).isEqualTo(EMOJI.repeat(40));
        }

        @Test
        void sendingTheSameRequestAgainWithTheSameKeyIsSafe() throws Exception {
            UUID userId = createUser();
            String key = UUID.randomUUID().toString();
            String body = "{\"displayName\":\"New name\",\"reversalMode\":\"OFF\"}";

            String first = bodyOf(mockMvc.perform(patchRequest(userId, key, body)).andExpect(status().isOk()));
            String second = bodyOf(mockMvc.perform(patchRequest(userId, key, body)).andExpect(status().isOk()));

            assertThat(second).isEqualTo(first);
            assertThat(storedDisplayName(userId)).isEqualTo("New name");
            assertThat(storedReversalMode(userId)).isEqualTo("OFF");
        }

        @Test
        void aStaleRetryOverwritesTheNewerValueBecauseTheKeyIsNotStored() throws Exception {
            UUID userId = createUser();
            String key = UUID.randomUUID().toString();

            mockMvc.perform(patchRequest(userId, key, "{\"displayName\":\"Old name\"}")).andExpect(status().isOk());
            mockMvc.perform(patchRequest(userId, UUID.randomUUID().toString(), "{\"displayName\":\"Newer name\"}"))
                    .andExpect(status().isOk());
            mockMvc.perform(patchRequest(userId, key, "{\"displayName\":\"Old name\"}")).andExpect(status().isOk());

            assertThat(storedDisplayName(userId)).isEqualTo("Old name");
        }

        @Test
        void twoConcurrentPatchesOfDifferentFieldsBothSurvive() throws Exception {
            for (int round = 0; round < 10; round++) {
                UUID userId = createUser();
                runTogether(
                        () -> update(userId, "{\"displayName\":\"New name\"}").andReturn().getResponse().getStatus(),
                        () -> update(userId, "{\"reversalMode\":\"OFF\"}").andReturn().getResponse().getStatus());

                assertThat(storedDisplayName(userId)).isEqualTo("New name");
                assertThat(storedReversalMode(userId)).isEqualTo("OFF");
            }
        }

        @Test
        void twoConcurrentPatchesOfTheSameFieldLeaveExactlyOneOfTheValues() throws Exception {
            UUID userId = createUser();

            List<Integer> statuses = runTogether(
                    () -> update(userId, "{\"displayName\":\"Name one\"}").andReturn().getResponse().getStatus(),
                    () -> update(userId, "{\"displayName\":\"Name two\"}").andReturn().getResponse().getStatus());

            assertThat(statuses).containsOnly(200);
            assertThat(storedDisplayName(userId)).isIn("Name one", "Name two");
        }

        @Test
        void answersForbiddenForAnAccountThatIsNotActiveAndChangesNothing() throws Exception {
            UUID userId = createUser("BLOCKED", 7, "LOCKED");

            update(userId, "{\"displayName\":\"New name\",\"reversalMode\":\"OFF\"}")
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(FORBIDDEN));

            assertNothingChanged(userId);
        }

        @Test
        void doesNotChangeTheRetentionDays() throws Exception {
            UUID userId = createUser("BLOCKED", 21, "ACTIVE");

            update(userId, "{\"displayName\":\"New name\",\"questionRetentionDays\":30}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.questionRetentionDays").value(21));

            assertThat(scalar(Integer.class, "SELECT question_retention_days FROM app_user WHERE id = ?", userId))
                    .isEqualTo(21);
        }
    }

    @Nested
    class RejectingBadRequests {

        @Test
        void rejectsAMissingIdempotencyKey() throws Exception {
            UUID userId = createUser();

            mockMvc.perform(patchRequest(userId, null, "{\"displayName\":\"New name\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_missing"));

            assertNothingChanged(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"not-a-uuid", "12345", "8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a1"})
        void rejectsAMalformedIdempotencyKey(String key) throws Exception {
            UUID userId = createUser();

            mockMvc.perform(patchRequest(userId, key, "{\"displayName\":\"New name\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.idempotency_key.is_invalid"));

            assertNothingChanged(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"displayName\":null}", "{\"reversalMode\":null}", "{\"displayName\":null,\"reversalMode\":null}"})
        void rejectsABodyWithoutAnyValue(String body) throws Exception {
            UUID userId = createUser();

            update(userId, body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors").doesNotExist());

            assertNothingChanged(userId);
        }

        @Test
        void rejectsABodyThatOnlyCarriesTheRetentionDaysBecauseTheFieldIsIgnored() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"questionRetentionDays\":30}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"));

            assertThat(scalar(Integer.class, "SELECT question_retention_days FROM app_user WHERE id = ?", userId))
                    .isEqualTo(7);
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"\"", "\"   \"", "\"\\n\\t\""})
        void rejectsADisplayNameThatIsEmptyAfterTrimming(String jsonValue) throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":" + jsonValue + "}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors.length()").value(1))
                    .andExpect(jsonPath("$.errors[0].field").value("displayName"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.length_out_of_range"));

            assertNothingChanged(userId);
        }

        @Test
        void rejectsADisplayNameOfFortyOneCharacters() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"" + "a".repeat(41) + "\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("displayName"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.length_out_of_range"));

            assertNothingChanged(userId);
        }

        @Test
        void rejectsADisplayNameOfFortyOneEmoji() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"" + EMOJI.repeat(41) + "\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("displayName"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.length_out_of_range"));

            assertNothingChanged(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"a\\nb", "a\\rb", "a\\tb", "a\\u0000b", "a\\u0007b", "a\\u2028b"})
        void rejectsControlCharactersAndLineBreaksInsideTheDisplayName(String jsonText) throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"" + jsonText + "\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors[0].field").value("displayName"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.invalid_format"));

            assertNothingChanged(userId);
        }

        @Test
        void doesNotEchoTheRejectedDisplayNameBack() throws Exception {
            UUID userId = createUser();
            String tooLong = "secretname".repeat(5);

            String body = bodyOf(update(userId, "{\"displayName\":\"" + tooLong + "\"}").andExpect(status().isBadRequest()));

            assertThat(body).doesNotContain(tooLong);
        }

        @Test
        void answersUnprocessableForTheOppositeReversalModeAndChangesNothing() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"New name\",\"reversalMode\":\"OPPOSITE\"}")
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("error.profile.reversal_mode_unsupported"));

            assertNothingChanged(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"MIRROR\"", "\"off\"", "true"})
        void answersMalformedForAnUnknownReversalMode(String jsonValue) throws Exception {
            UUID userId = createUser();

            update(userId, "{\"reversalMode\":" + jsonValue + "}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_request.malformed"));

            assertNothingChanged(userId);
        }

        @Test
        void answersMalformedForABodyThatIsNotJson() throws Exception {
            UUID userId = createUser();

            update(userId, "{not json")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_request.malformed"));
        }

        @Test
        void answersMalformedForAMissingBody() throws Exception {
            UUID userId = createUser();

            mockMvc.perform(patch(PATH)
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_request.malformed"));
        }

        @Test
        void answersUnsupportedMediaTypeForABodyThatIsNotJson() throws Exception {
            UUID userId = createUser();

            mockMvc.perform(patch(PATH)
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .contentType(MediaType.TEXT_PLAIN)
                            .content("displayName=x"))
                    .andExpect(status().isUnsupportedMediaType())
                    .andExpect(jsonPath("$.code").value("error.http.unsupported_media_type"));
        }
    }

    private void givenContact(UUID userId, String phone, String avatarCode, String birthDate) {
        jdbcClient.sql("""
                        UPDATE app_user
                        SET phone_e164 = :phone, avatar_code = :avatarCode, birth_date = CAST(:birthDate AS date)
                        WHERE id = :id
                        """)
                .param("phone", phone)
                .param("avatarCode", avatarCode)
                .param("birthDate", birthDate)
                .param("id", userId)
                .update();
    }

    private String storedPhone(UUID userId) {
        return storedColumn(String.class, "phone_e164", userId);
    }

    private String storedAvatarCode(UUID userId) {
        return storedColumn(String.class, "avatar_code", userId);
    }

    private LocalDate storedBirthDate(UUID userId) {
        return storedColumn(LocalDate.class, "birth_date", userId);
    }

    private <T> T storedColumn(Class<T> type, String column, UUID userId) {
        return jdbcClient.sql("SELECT " + column + " FROM app_user WHERE id = :id")
                .param("id", userId)
                .query(type)
                .optional()
                .orElse(null);
    }

    private void assertNoContactStored(UUID userId) {
        assertThat(storedPhone(userId)).isNull();
        assertThat(storedAvatarCode(userId)).isNull();
        assertThat(storedBirthDate(userId)).isNull();
    }

    @Nested
    class ViewingTheContactFields {

        @Test
        void returnsNullForTheFourNewFieldsOfAnAccountCreatedBeforeTheyExisted() throws Exception {
            UUID userId = createUser();

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value(nullValue()))
                    .andExpect(jsonPath("$.avatarCode").value(nullValue()))
                    .andExpect(jsonPath("$.birthDate").value(nullValue()))
                    .andExpect(jsonPath("$.zodiacSign").value(nullValue()))
                    .andExpect(jsonPath("$.reversalMode").value("BLOCKED"))
                    .andExpect(jsonPath("$.questionRetentionDays").value(7));
        }

        @Test
        void returnsTheStoredValuesAndTheDerivedZodiacSign() throws Exception {
            UUID userId = createUser();
            givenContact(userId, "+84900000401", "AVATAR_04", "1995-08-15");

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value("+84900000401"))
                    .andExpect(jsonPath("$.avatarCode").value("AVATAR_04"))
                    .andExpect(jsonPath("$.birthDate").value("1995-08-15"))
                    .andExpect(jsonPath("$.zodiacSign").value("LEO"));
        }

        @Test
        void returnsAnIsoDateAsAStringAndNotAsATimestampArray() throws Exception {
            UUID userId = createUser();
            givenContact(userId, null, null, "2000-02-29");

            String body = bodyOf(view(userId).andExpect(status().isOk()));

            assertThat((Object) JsonPath.read(body, "$.birthDate")).isInstanceOf(String.class).isEqualTo("2000-02-29");
            assertThat((String) JsonPath.read(body, "$.zodiacSign")).isEqualTo("PISCES");
        }

        @Test
        void returnsNullZodiacSignWhenOnlyThePhoneIsStored() throws Exception {
            UUID userId = createUser();
            givenContact(userId, "+84900000402", null, null);

            view(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value("+84900000402"))
                    .andExpect(jsonPath("$.birthDate").value(nullValue()))
                    .andExpect(jsonPath("$.zodiacSign").value(nullValue()));
        }

        @Test
        void doesNotShowTheContactFieldsOfAnotherUser() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();
            givenContact(userB, "+84900000403", "AVATAR_05", "1990-01-01");

            view(userA)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value(nullValue()))
                    .andExpect(jsonPath("$.avatarCode").value(nullValue()))
                    .andExpect(jsonPath("$.birthDate").value(nullValue()));
        }
    }

    @Nested
    class EditingTheContactFields {

        @Test
        void answersUnauthorizedWithoutATokenEvenForTheNewFields() throws Exception {
            mockMvc.perform(patch(PATH)
                            .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"phone\":\"0900000501\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void setsAVietnameseNationalPhoneAsE164() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"phone\":\"0912345678\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value("+84912345678"))
                    .andExpect(jsonPath("$.avatarCode").value(nullValue()))
                    .andExpect(jsonPath("$.birthDate").value(nullValue()));

            assertThat(storedPhone(userId)).isEqualTo("+84912345678");
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
                "+84 912.345-678|+84912345678",
                "(091) 234-5678|+84912345678",
                "+1 (415) 555-0100|+14155550100",
                "+44 20 7946 0958|+442079460958"
        })
        void normalizesSeparatorsAndAcceptsForeignNumbers(String sent, String stored) throws Exception {
            UUID userId = createUser();

            update(userId, "{\"phone\":\"" + sent + "\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value(stored));

            assertThat(storedPhone(userId)).isEqualTo(stored);
        }

        @Test
        void setsOnlyTheAvatarCode() throws Exception {
            UUID userId = createUser();
            profileFixtures.displayName(userId, "Kept name");

            update(userId, "{\"avatarCode\":\"AVATAR_12\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarCode").value("AVATAR_12"))
                    .andExpect(jsonPath("$.displayName").value("Kept name"))
                    .andExpect(jsonPath("$.phone").value(nullValue()));

            assertThat(storedAvatarCode(userId)).isEqualTo("AVATAR_12");
            assertThat(storedPhone(userId)).isNull();
        }

        @Test
        void setsOnlyTheBirthDateAndDerivesTheZodiacSign() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"birthDate\":\"1995-08-15\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.birthDate").value("1995-08-15"))
                    .andExpect(jsonPath("$.zodiacSign").value("LEO"));

            assertThat(storedBirthDate(userId)).isEqualTo(LocalDate.of(1995, 8, 15));
        }

        @ParameterizedTest
        @CsvSource({
                "1990-03-21, ARIES",
                "1990-03-20, PISCES",
                "2000-02-29, PISCES",
                "1999-12-31, CAPRICORN",
                "2001-01-01, CAPRICORN",
                "1985-01-20, AQUARIUS",
                "1900-01-01, CAPRICORN",
                "2026-12-14, SAGITTARIUS"
        })
        void derivesTheZodiacSignFromTheBirthDate(String birthDate, String zodiacSign) throws Exception {
            UUID userId = createUser();

            update(userId, "{\"birthDate\":\"" + birthDate + "\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.zodiacSign").value(zodiacSign));
        }

        @Test
        void setsEveryFieldAtOnceTogetherWithTheOldOnes() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"New name\",\"reversalMode\":\"OFF\",\"phone\":\"0912345679\","
                            + "\"avatarCode\":\"AVATAR_01\",\"birthDate\":\"1992-11-22\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.displayName").value("New name"))
                    .andExpect(jsonPath("$.reversalMode").value("OFF"))
                    .andExpect(jsonPath("$.phone").value("+84912345679"))
                    .andExpect(jsonPath("$.avatarCode").value("AVATAR_01"))
                    .andExpect(jsonPath("$.birthDate").value("1992-11-22"))
                    .andExpect(jsonPath("$.zodiacSign").value("SAGITTARIUS"));

            assertThat(storedDisplayName(userId)).isEqualTo("New name");
            assertThat(storedReversalMode(userId)).isEqualTo("OFF");
            assertThat(storedPhone(userId)).isEqualTo("+84912345679");
        }

        @Test
        void anEmptyStringClearsEachNewFieldAndTheZodiacSignGoesWithTheBirthDate() throws Exception {
            UUID userId = createUser();
            givenContact(userId, "+84900000502", "AVATAR_02", "1995-08-15");

            update(userId, "{\"phone\":\"\",\"avatarCode\":\"\",\"birthDate\":\"\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value(nullValue()))
                    .andExpect(jsonPath("$.avatarCode").value(nullValue()))
                    .andExpect(jsonPath("$.birthDate").value(nullValue()))
                    .andExpect(jsonPath("$.zodiacSign").value(nullValue()));

            assertNoContactStored(userId);
        }

        @Test
        void clearsOneFieldAndKeepsTheOthers() throws Exception {
            UUID userId = createUser();
            givenContact(userId, "+84900000503", "AVATAR_03", "1995-08-15");

            update(userId, "{\"avatarCode\":\"\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarCode").value(nullValue()))
                    .andExpect(jsonPath("$.phone").value("+84900000503"))
                    .andExpect(jsonPath("$.birthDate").value("1995-08-15"));

            assertThat(storedPhone(userId)).isEqualTo("+84900000503");
            assertThat(storedBirthDate(userId)).isEqualTo(LocalDate.of(1995, 8, 15));
        }

        @Test
        void clearingAFieldThatIsAlreadyEmptyIsAnAcceptedChange() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"phone\":\"\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value(nullValue()));
        }

        @Test
        void nullMeansUnchangedForTheNewFieldsAsForTheOldOnes() throws Exception {
            UUID userId = createUser();
            givenContact(userId, "+84900000504", "AVATAR_04", "1995-08-15");

            update(userId, "{\"displayName\":\"New name\",\"phone\":null,\"avatarCode\":null,\"birthDate\":null}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.phone").value("+84900000504"))
                    .andExpect(jsonPath("$.avatarCode").value("AVATAR_04"))
                    .andExpect(jsonPath("$.birthDate").value("1995-08-15"));

            assertThat(storedPhone(userId)).isEqualTo("+84900000504");
        }

        @Test
        void aBodyOfAnOldAppLeavesTheNewFieldsUntouched() throws Exception {
            UUID userId = createUser();
            givenContact(userId, "+84900000505", "AVATAR_05", "1995-08-15");

            update(userId, "{\"displayName\":\"Old app name\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.displayName").value("Old app name"));
            update(userId, "{\"reversalMode\":\"OFF\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reversalMode").value("OFF"));

            assertThat(storedPhone(userId)).isEqualTo("+84900000505");
            assertThat(storedAvatarCode(userId)).isEqualTo("AVATAR_05");
            assertThat(storedBirthDate(userId)).isEqualTo(LocalDate.of(1995, 8, 15));
        }

        @Test
        void aResponseToAnOldAppBodyStillHasEveryFieldTheAppKnows() throws Exception {
            UUID userId = createUser();

            String body = bodyOf(update(userId, "{\"displayName\":\"Old app name\"}").andExpect(status().isOk()));

            assertThat((Object) JsonPath.read(body, "$.userId")).isEqualTo(userId.toString());
            assertThat((String) JsonPath.read(body, "$.displayName")).isEqualTo("Old app name");
            assertThat((String) JsonPath.read(body, "$.reversalMode")).isEqualTo("BLOCKED");
            assertThat((Integer) JsonPath.read(body, "$.questionRetentionDays")).isEqualTo(7);
            assertThat((Integer) JsonPath.read(body, "$.readingCount")).isZero();
            assertThat((String) JsonPath.read(body, "$.createdAt")).isNotBlank();
        }

        @Test
        void answersWithTheSameBodyAsTheGetEndpointAfterEditingTheContactFields() throws Exception {
            UUID userId = createUser();

            String patched = bodyOf(update(userId, "{\"phone\":\"0912345680\",\"birthDate\":\"1995-08-15\"}")
                    .andExpect(status().isOk()));

            assertThat(patched).isEqualTo(bodyOf(view(userId)));
        }

        @Test
        void sendingTheSameContactRequestAgainWithTheSameKeyIsSafe() throws Exception {
            UUID userId = createUser();
            String key = UUID.randomUUID().toString();
            String body = "{\"phone\":\"0912345681\",\"avatarCode\":\"AVATAR_06\",\"birthDate\":\"1995-08-15\"}";

            String first = bodyOf(mockMvc.perform(patchRequest(userId, key, body)).andExpect(status().isOk()));
            String second = bodyOf(mockMvc.perform(patchRequest(userId, key, body)).andExpect(status().isOk()));

            assertThat(second).isEqualTo(first);
            assertThat(storedPhone(userId)).isEqualTo("+84912345681");
        }

        @Test
        void acceptsTheFirstAndTheLastAllowedBirthDate() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"birthDate\":\"1900-01-01\"}").andExpect(status().isOk());
            assertThat(storedBirthDate(userId)).isEqualTo(LocalDate.of(1900, 1, 1));

            update(userId, "{\"birthDate\":\"2026-12-14\"}").andExpect(status().isOk());
            assertThat(storedBirthDate(userId)).isEqualTo(TODAY);
        }

        @Test
        void measuresTodayInVietnamAroundMidnight() throws Exception {
            UUID userId = createUser();
            clock.freezeAt(Instant.parse("2026-12-14T17:30:00Z"));

            update(userId, "{\"birthDate\":\"2026-12-15\"}").andExpect(status().isOk());
            assertThat(storedBirthDate(userId)).isEqualTo(LocalDate.of(2026, 12, 15));

            update(userId, "{\"birthDate\":\"2026-12-16\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.out_of_range"));

            clock.freezeAt(Instant.parse("2026-12-14T16:59:59Z"));
            update(userId, "{\"birthDate\":\"2026-12-15\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.out_of_range"));
        }

        @Test
        void aDisplayNameEditAndAPhoneEditSentTogetherBothSurvive() throws Exception {
            for (int round = 0; round < 10; round++) {
                UUID userId = createUser();
                runTogether(
                        () -> update(userId, "{\"displayName\":\"New name\"}").andReturn().getResponse().getStatus(),
                        () -> update(userId, "{\"phone\":\"0912345682\"}").andReturn().getResponse().getStatus());

                assertThat(storedDisplayName(userId)).isEqualTo("New name");
                assertThat(storedPhone(userId)).isEqualTo("+84912345682");
            }
        }

        @Test
        void twoConcurrentPatchesOfDifferentContactFieldsBothSurvive() throws Exception {
            for (int round = 0; round < 10; round++) {
                UUID userId = createUser();
                givenContact(userId, "+84900000506", null, "1990-01-01");
                runTogether(
                        () -> update(userId, "{\"avatarCode\":\"AVATAR_07\"}").andReturn().getResponse().getStatus(),
                        () -> update(userId, "{\"birthDate\":\"\"}").andReturn().getResponse().getStatus());

                assertThat(storedAvatarCode(userId)).isEqualTo("AVATAR_07");
                assertThat(storedBirthDate(userId)).isNull();
                assertThat(storedPhone(userId)).isEqualTo("+84900000506");
            }
        }

        @Test
        void aClearAndASetOfTheSameFieldLeaveOneOfTheTwoValues() throws Exception {
            UUID userId = createUser();
            givenContact(userId, "+84900000507", null, null);

            List<Integer> statuses = runTogether(
                    () -> update(userId, "{\"phone\":\"\"}").andReturn().getResponse().getStatus(),
                    () -> update(userId, "{\"phone\":\"0912345683\"}").andReturn().getResponse().getStatus());

            assertThat(statuses).containsOnly(200);
            assertThat(storedPhone(userId)).isIn(null, "+84912345683");
        }

        @Test
        void answersForbiddenForAnAccountThatIsNotActiveAndWritesNoContactField() throws Exception {
            UUID userId = createUser("BLOCKED", 7, "LOCKED");

            update(userId, "{\"phone\":\"0912345684\",\"avatarCode\":\"AVATAR_01\",\"birthDate\":\"1995-08-15\"}")
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(FORBIDDEN));

            assertNoContactStored(userId);
        }

        @Test
        void ignoresTheZodiacSignSentInTheBody() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"zodiacSign\":\"ARIES\",\"displayName\":\"New name\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.zodiacSign").value(nullValue()));
        }

        @Test
        void aBodyThatOnlyCarriesTheZodiacSignHasNoFieldToChange() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"zodiacSign\":\"ARIES\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors").doesNotExist());
        }

        @Test
        void changesOnlyTheContactFieldsOfTheCaller() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();

            update(userA, "{\"phone\":\"0912345685\",\"avatarCode\":\"AVATAR_01\",\"birthDate\":\"1995-08-15\"}")
                    .andExpect(status().isOk());

            assertNoContactStored(userB);
        }

        @Test
        void ignoresAUserIdSentInTheBodyForTheNewFieldsToo() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();

            update(userA, "{\"userId\":\"" + userB + "\",\"phone\":\"0912345686\"}").andExpect(status().isOk());

            assertThat(storedPhone(userA)).isEqualTo("+84912345686");
            assertNoContactStored(userB);
        }
    }

    @Nested
    class RejectingBadContactFields {

        private void assertSingleViolation(ResultActions result, String field, String code) throws Exception {
            result.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors.length()").value(1))
                    .andExpect(jsonPath("$.errors[0].field").value(field))
                    .andExpect(jsonPath("$.errors[0].code").value(code));
        }

        @ParameterizedTest
        @ValueSource(strings = {"12345", "+0123456789", "+1234567", "+1234567890123456", "09123456789", "abc", "   ", "+84 9x2 345 678"})
        void rejectsAPhoneThatIsNotAVietnameseNationalNumberNorE164(String phone) throws Exception {
            UUID userId = createUser();

            assertSingleViolation(
                    update(userId, "{\"phone\":\"" + phone + "\"}"), "phone", "error.invalid_param.invalid_format");

            assertNoContactStored(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"AVATAR_99", "avatar_01", "Avatar_01", "AVATAR_1", "AVATAR_01 ", " AVATAR_01", "x"})
        void rejectsAnAvatarCodeThatIsNotInTheAllowedList(String avatarCode) throws Exception {
            UUID userId = createUser();

            assertSingleViolation(
                    update(userId, "{\"avatarCode\":\"" + avatarCode + "\"}"),
                    "avatarCode",
                    "error.invalid_param.is_invalid");

            assertNoContactStored(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"15/08/1995", "1995-8-5", "1995-02-30", "19950815", "1995-08-15T00:00:00", "abc", " 1995-08-15"})
        void rejectsABirthDateThatIsNotIsoDate(String birthDate) throws Exception {
            UUID userId = createUser();

            assertSingleViolation(
                    update(userId, "{\"birthDate\":\"" + birthDate + "\"}"),
                    "birthDate",
                    "error.invalid_param.invalid_format");

            assertNoContactStored(userId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"2026-12-15", "2027-01-01", "9999-12-31", "1899-12-31", "0001-01-01"})
        void rejectsABirthDateAfterTodayOrBefore1900(String birthDate) throws Exception {
            UUID userId = createUser();

            assertSingleViolation(
                    update(userId, "{\"birthDate\":\"" + birthDate + "\"}"),
                    "birthDate",
                    "error.invalid_param.out_of_range");

            assertNoContactStored(userId);
        }

        @Test
        void reportsEveryInvalidFieldAndWritesNothing() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"New name\",\"phone\":\"abc\",\"avatarCode\":\"AVATAR_99\","
                            + "\"birthDate\":\"2099-01-01\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors.length()").value(3))
                    .andExpect(jsonPath("$.errors[0].field").value("phone"))
                    .andExpect(jsonPath("$.errors[1].field").value("avatarCode"))
                    .andExpect(jsonPath("$.errors[2].field").value("birthDate"));

            assertNothingChanged(userId);
            assertNoContactStored(userId);
        }

        @Test
        void aValidFieldIsNotWrittenWhenAnotherFieldOfTheSameRequestIsInvalid() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"avatarCode\":\"AVATAR_01\",\"phone\":\"abc\"}").andExpect(status().isBadRequest());

            assertNoContactStored(userId);
        }

        @Test
        void anEmptyDisplayNameIsStillRejectedEvenWhenTheNewFieldsAreValid() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"displayName\":\"\",\"phone\":\"0912345687\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("displayName"))
                    .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.length_out_of_range"));

            assertNoContactStored(userId);
        }

        @Test
        void aBodyWhereEveryFieldIsNullHasNoFieldToChange() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"phone\":null,\"avatarCode\":null,\"birthDate\":null}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                    .andExpect(jsonPath("$.errors").doesNotExist());
        }

        @Test
        void answersBadRequestForAnInvalidFieldBeforeTheOppositeReversalMode() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"reversalMode\":\"OPPOSITE\",\"phone\":\"abc\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("phone"));
        }

        @Test
        void doesNotEchoTheRejectedValuesBack() throws Exception {
            UUID userId = createUser();

            String body = bodyOf(update(
                            userId,
                            "{\"phone\":\"0912-secret-phone\",\"avatarCode\":\"secret-avatar\","
                                    + "\"birthDate\":\"secret-birth\"}")
                    .andExpect(status().isBadRequest()));

            assertThat(body)
                    .doesNotContain("secret-phone")
                    .doesNotContain("secret-avatar")
                    .doesNotContain("secret-birth");
        }
    }

    @Nested
    class ListingTheAvatars {

        private static final String AVATARS_PATH = PATH + "/avatars";

        private ResultActions avatars(UUID userId) throws Exception {
            return mockMvc.perform(get(AVATARS_PATH).header(HttpHeaders.AUTHORIZATION, bearerFor(userId)));
        }

        @Test
        void answersUnauthorizedWithoutAToken() throws Exception {
            mockMvc.perform(get(AVATARS_PATH))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(NOT_AUTHENTICATED));
        }

        @Test
        void returnsTheConfiguredCodesInOrderAndNullWhenNothingIsSelected() throws Exception {
            UUID userId = createUser();

            avatars(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.avatarCodes.length()").value(12))
                    .andExpect(jsonPath("$.avatarCodes[0]").value("AVATAR_01"))
                    .andExpect(jsonPath("$.avatarCodes[1]").value("AVATAR_02"))
                    .andExpect(jsonPath("$.avatarCodes[11]").value("AVATAR_12"))
                    .andExpect(jsonPath("$.selectedCode").value(nullValue()));
        }

        @Test
        void returnsEveryCodeExactlyAsConfiguredAndNothingElse() throws Exception {
            UUID userId = createUser();

            String body = bodyOf(avatars(userId).andExpect(status().isOk()));

            List<String> expected = new ArrayList<>();
            for (int index = 1; index <= 12; index++) {
                expected.add(String.format("AVATAR_%02d", index));
            }
            List<String> actual = JsonPath.read(body, "$.avatarCodes");
            Map<String, Object> root = JsonPath.read(body, "$");
            assertThat(actual).containsExactlyElementsOf(expected);
            assertThat(root).containsOnlyKeys("avatarCodes", "selectedCode");
        }

        @Test
        void returnsTheSelectedCodeAfterAPatch() throws Exception {
            UUID userId = createUser();

            update(userId, "{\"avatarCode\":\"AVATAR_03\"}").andExpect(status().isOk());

            avatars(userId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.selectedCode").value("AVATAR_03"))
                    .andExpect(jsonPath("$.avatarCodes[2]").value("AVATAR_03"));
        }

        @Test
        void returnsNullAgainAfterTheAvatarIsCleared() throws Exception {
            UUID userId = createUser();
            update(userId, "{\"avatarCode\":\"AVATAR_04\"}").andExpect(status().isOk());

            update(userId, "{\"avatarCode\":\"\"}").andExpect(status().isOk());

            avatars(userId).andExpect(status().isOk()).andExpect(jsonPath("$.selectedCode").value(nullValue()));
        }

        @Test
        void doesNotShowTheAvatarOfAnotherUser() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();
            update(userB, "{\"avatarCode\":\"AVATAR_09\"}").andExpect(status().isOk());

            avatars(userA).andExpect(status().isOk()).andExpect(jsonPath("$.selectedCode").value(nullValue()));
            avatars(userB).andExpect(status().isOk()).andExpect(jsonPath("$.selectedCode").value("AVATAR_09"));
        }

        @Test
        void ignoresAUserIdSentAsAQueryParameter() throws Exception {
            UUID userA = createUser();
            UUID userB = createUser();
            update(userB, "{\"avatarCode\":\"AVATAR_08\"}").andExpect(status().isOk());

            mockMvc.perform(get(AVATARS_PATH)
                            .param("userId", userB.toString())
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userA)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.selectedCode").value(nullValue()));
        }

        @ParameterizedTest
        @ValueSource(strings = {"LOCKED", "DELETED"})
        void answersForbiddenForAnAccountThatIsNotActive(String accountStatus) throws Exception {
            UUID userId = createUser("BLOCKED", 7, accountStatus);

            avatars(userId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }

        @Test
        void answersForbiddenForATokenOfAnUnknownUser() throws Exception {
            avatars(UUID.randomUUID()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(FORBIDDEN));
        }

        @Test
        void everyReturnedCodeIsAcceptedByThePatch() throws Exception {
            UUID userId = createUser();
            List<String> codes = JsonPath.read(bodyOf(avatars(userId).andExpect(status().isOk())), "$.avatarCodes");

            for (String code : codes) {
                update(userId, "{\"avatarCode\":\"" + code + "\"}")
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.avatarCode").value(code));
            }
        }
    }

    @FunctionalInterface
    private interface StatusCall {
        int run() throws Exception;
    }

    private static List<Integer> runTogether(StatusCall first, StatusCall second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (StatusCall call : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    go.await();
                    return call.run();
                }));
            }
            ready.await();
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                try {
                    statuses.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException ex) {
                    throw new IllegalStateException(ex.getCause());
                }
            }
            return statuses;
        } finally {
            executor.shutdownNow();
        }
    }
}
