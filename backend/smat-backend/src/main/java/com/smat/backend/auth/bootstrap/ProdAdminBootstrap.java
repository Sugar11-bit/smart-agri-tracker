package com.smat.backend.auth.bootstrap;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@Profile("prod")
@ConditionalOnProperty(name = "smat.bootstrap.enabled", havingValue = "true")
public class ProdAdminBootstrap {
    @Bean
    public ApplicationRunner createFirstAdmin(
            JdbcTemplate jdbc,
            PasswordEncoder encoder,
            TransactionTemplate transactions,
            @Value("${smat.bootstrap.username}") String username,
            @Value("${smat.bootstrap.password}") String password,
            @Value("${SMAT_BOOTSTRAP_ORGANIZATION_CODE:}") String organizationCode,
            @Value("${SMAT_BOOTSTRAP_ORGANIZATION_NAME:}") String organizationName,
            @Value("${SMAT_BOOTSTRAP_RESET_ADMIN_PASSWORD:false}") boolean resetAdminPassword) {
        return args -> transactions.executeWithoutResult(status -> {
            String user = username.trim();
            if (user.isEmpty() || user.length() > 60 || password.length() < 12
                    || password.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Invalid initial Admin settings");
            }

            Integer organizationCount = jdbc.queryForObject("SELECT COUNT(*) FROM organizations", Integer.class);
            Integer userCount = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
            if (organizationCount == null || userCount == null) {
                throw new IllegalStateException("Cannot inspect initial Admin state");
            }
            if (organizationCount != 0 || userCount != 0) {
                if (!resetAdminPassword) return;
                Integer matches = jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM users u
                        JOIN organization_memberships m ON m.user_id = u.id
                        JOIN organizations o ON o.id = m.organization_id
                        WHERE u.username = ? AND u.is_active = TRUE
                          AND m.role = 'ADMIN' AND m.is_active = TRUE
                          AND o.status = 'ACTIVE'
                        """, Integer.class, user);
                if (matches == null || matches != 1) {
                    throw new IllegalStateException("Active Admin reset target not found or not unique");
                }
                jdbc.update("UPDATE users SET password_hash = ? WHERE username = ? AND is_active = TRUE",
                        encoder.encode(password), user);
                return;
            }

            String code = organizationCode.trim();
            String name = organizationName.trim();
            if (code.isEmpty() || code.length() > 40 || name.isEmpty() || name.length() > 150) {
                throw new IllegalStateException("Invalid initial organization settings");
            }

            Long organizationId = jdbc.queryForObject("""
                    INSERT INTO organizations(org_code, org_name) VALUES (?, ?) RETURNING id
                    """, Long.class, code, name);
            Long userId = jdbc.queryForObject("""
                    INSERT INTO users(username, password_hash, full_name, is_active)
                    VALUES (?, ?, ?, TRUE) RETURNING id
                    """, Long.class, user, encoder.encode(password), "Initial Administrator");
            jdbc.update("""
                    INSERT INTO organization_memberships(organization_id, user_id, role, is_active)
                    VALUES (?, ?, 'ADMIN', TRUE)
                    """, organizationId, userId);
        });
    }
}
