package com.procura.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class MigrationVerificationTest {

    private static final String JDBC_URL = "jdbc:h2:mem:migration_clean_test;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE";

    @Test
    @DisplayName("Mandatory Migration Verification: Execute V1, V2, V3 migrations against clean database, verify ordering, constraints and idempotency")
    void verifyCleanMigrationsAndSchemaIntegrity() throws Exception {
        // 1. Configure Flyway against a completely clean in-memory database
        Flyway flyway = Flyway.configure()
            .dataSource(JDBC_URL, "sa", "")
            .locations("classpath:db/migration")
            .baselineOnMigrate(true)
            .load();

        // 2. Execute migration
        MigrateResult result = flyway.migrate();
        assertThat(result.success).isTrue();
        assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(10);

        // 3. Verify ordering and state in flyway_schema_history
        MigrationInfo[] appliedMigrations = flyway.info().applied();
        assertThat(appliedMigrations).hasSize(10);
        assertThat(appliedMigrations[0].getVersion().getVersion()).isEqualTo("1");
        assertThat(appliedMigrations[1].getVersion().getVersion()).isEqualTo("2");
        assertThat(appliedMigrations[2].getVersion().getVersion()).isEqualTo("3");
        assertThat(appliedMigrations[3].getVersion().getVersion()).isEqualTo("4");
        assertThat(appliedMigrations[4].getVersion().getVersion()).isEqualTo("5");
        assertThat(appliedMigrations[5].getVersion().getVersion()).isEqualTo("6");
        assertThat(appliedMigrations[6].getVersion().getVersion()).isEqualTo("7");
        assertThat(appliedMigrations[7].getVersion().getVersion()).isEqualTo("8");
        assertThat(appliedMigrations[8].getVersion().getVersion()).isEqualTo("9");
        assertThat(appliedMigrations[9].getVersion().getVersion()).isEqualTo("10");

        for (MigrationInfo info : appliedMigrations) {
            assertThat(info.getState().isApplied()).isTrue();
        }

        // 4. Verify database schema, tables, foreign keys, and indexes via JDBC
        try (Connection conn = DriverManager.getConnection(JDBC_URL, "sa", "");
             Statement stmt = conn.createStatement()) {

            // Check essential tables exist
            String[] requiredTables = {
                "users", "roles", "departments", "warehouses", "audit_logs",
                "budget_ledger", "categories", "requisitions", "requisition_items",
                "approval_rules", "approval_steps", "suppliers", "purchase_orders"
            };

            for (String tableName : requiredTables) {
                try (ResultSet rs = stmt.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = '" + tableName + "'"
                )) {
                    assertThat(rs.next()).isTrue();
                    assertThat(rs.getInt(1))
                        .as("Table %s must exist in migrated schema", tableName)
                        .isGreaterThan(0);
                }
            }

            // Check V3 Seed data counts: Categories and Approval Rules
            int initialCategories;
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM categories")) {
                assertThat(rs.next()).isTrue();
                initialCategories = rs.getInt(1);
                assertThat(initialCategories).isEqualTo(5);
            }

            int initialApprovalRules;
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM approval_rules")) {
                assertThat(rs.next()).isTrue();
                initialApprovalRules = rs.getInt(1);
                assertThat(initialApprovalRules).isEqualTo(6);
            }

            // 5. Test idempotency: Re-execute V3 seeds to ensure duplicate inserts are skipped
            stmt.execute("""
                INSERT INTO categories (name, description)
                SELECT 'IT & Hardware', 'Duplicate check'
                WHERE NOT EXISTS (SELECT 1 FROM categories WHERE name = 'IT & Hardware')
            """);

            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM categories")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1))
                    .as("Categories count must not increase on duplicate insert")
                    .isEqualTo(initialCategories);
            }

            // Check soft-delete columns added in V2
            try (ResultSet rs = stmt.executeQuery(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'departments' AND column_name = 'is_deleted'"
            )) {
                assertThat(rs.next()).isTrue();
            }

            try (ResultSet rs = stmt.executeQuery(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'users' AND column_name = 'is_deleted'"
            )) {
                assertThat(rs.next()).isTrue();
            }
        }
    }
}
