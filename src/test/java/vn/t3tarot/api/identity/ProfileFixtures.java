package vn.t3tarot.api.identity;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class ProfileFixtures {

    private final JdbcClient jdbcClient;

    public ProfileFixtures(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void passwordLogin(UUID userId, String username) {
        jdbcClient.sql("""
                        INSERT INTO password_credential (user_id, username, username_normalized, password_hash)
                        VALUES (:userId, :username, lower(:username), 'placeholder-hash')
                        """)
                .param("userId", userId)
                .param("username", username)
                .update();
    }

    public void identity(UUID userId, String provider, String email, boolean isVerified, String createdAt) {
        jdbcClient.sql("""
                        INSERT INTO user_identity (id, user_id, provider, provider_subject, email_normalized,
                                                   verified_at, created_at)
                        VALUES (:id, :userId, :provider, :subject, :email,
                                CASE WHEN :verified THEN now() END, CAST(:createdAt AS timestamptz))
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", userId)
                .param("provider", provider)
                .param("subject", provider + "-" + UUID.randomUUID())
                .param("email", email)
                .param("verified", isVerified)
                .param("createdAt", createdAt)
                .update();
    }

    public void displayName(UUID userId, String displayName) {
        jdbcClient.sql("UPDATE app_user SET display_name = :displayName WHERE id = :userId")
                .param("displayName", displayName)
                .param("userId", userId)
                .update();
    }
}
