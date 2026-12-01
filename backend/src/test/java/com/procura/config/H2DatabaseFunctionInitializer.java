package com.procura.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/**
 * H2DatabaseFunctionInitializer
 * Registers PostgreSQL compatibility functions in H2 for unit and integration testing.
 */
@Slf4j
@Configuration
@Profile("test")
@RequiredArgsConstructor
public class H2DatabaseFunctionInitializer {

    private final DataSource dataSource;

    @PostConstruct
    public void registerPostgreSqlFunctions() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {

            // Register CLOCK_TIMESTAMP() alias to CURRENT_TIMESTAMP in H2
            stmt.execute("CREATE ALIAS IF NOT EXISTS CLOCK_TIMESTAMP FOR \"java.time.Instant.now\"");

            // Register MAKE_INTERVAL alias in H2
            stmt.execute("""
                CREATE ALIAS IF NOT EXISTS MAKE_INTERVAL AS '
                    java.sql.Timestamp makeInterval(java.lang.Integer years, java.lang.Integer months, java.lang.Integer weeks, java.lang.Integer days, java.lang.Integer hours, java.lang.Integer mins, java.lang.Double secs) {
                        long totalSecs = (secs != null ? secs.longValue() : 0L);
                        return java.sql.Timestamp.from(java.time.Instant.now().plusSeconds(totalSecs));
                    }
                ';
            """);

            log.info("Successfully registered PostgreSQL compatibility aliases (clock_timestamp, make_interval) for H2.");
        } catch (Exception ex) {
            log.warn("Notice: H2 compatibility alias registration skipped or not applicable: {}", ex.getMessage());
        }
    }
}
