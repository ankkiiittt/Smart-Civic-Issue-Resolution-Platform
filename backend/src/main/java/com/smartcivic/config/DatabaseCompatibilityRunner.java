package com.smartcivic.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ensures existing PostgreSQL schemas created before the Keycloak migration
 * accept the USER role and nullable password_hash values.
 */
@Component
@Order(0)
public class DatabaseCompatibilityRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseCompatibilityRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public DatabaseCompatibilityRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL");
            jdbcTemplate.execute("ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check");
            jdbcTemplate.execute("ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('USER', 'CITIZEN', 'OFFICER', 'ADMIN'))");
            log.info("Verified users table constraints for Keycloak OIDC compatibility.");
        } catch (Exception ex) {
            log.debug("Skipped users table compatibility migration: {}", ex.getMessage());
        }
    }
}
