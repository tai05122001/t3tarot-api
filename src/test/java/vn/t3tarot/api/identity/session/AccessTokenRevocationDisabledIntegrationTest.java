package vn.t3tarot.api.identity.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import vn.t3tarot.api.identity.IdentityIntegrationTest;

@TestPropertySource(properties = "t3tarot.security.access-token-revocation.enabled=false")
class AccessTokenRevocationDisabledIntegrationTest extends IdentityIntegrationTest {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void keepsOldAccessTokenUsableAfterLogoutAndWritesNothingToRedis() throws Exception {
        Tokens tokens = registerVerifiedAndLogin();
        int keysBefore = redisTemplate.keys("rv:sid:*").size();

        mockMvc.perform(postJson("/auth/logout", json("refreshToken", tokens.refreshToken())))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(tokens.accessToken())))
                .andExpect(status().isOk());
        assertThat(redisTemplate.keys("rv:sid:*")).hasSize(keysBefore);
    }

    @Test
    void keepsOldAccessTokenUsableAfterLogoutAll() throws Exception {
        Tokens tokens = registerVerifiedAndLogin();

        mockMvc.perform(post("/auth/logout-all").header("Authorization", bearer(tokens.accessToken())))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(tokens.accessToken())))
                .andExpect(status().isOk());
    }
}
