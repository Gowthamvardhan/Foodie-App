package com.foodie.admin.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ensures existing MySQL rider_private_details columns are upgraded from BLOB/TINYBLOB to LONGBLOB
 * so uploaded vehicle photos and driving licence documents (up to 5 MB) save cleanly.
 */
@Component
public class RiderSchemaUpgradeRunner implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    public RiderSchemaUpgradeRunner(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        try {
            jdbc.execute("ALTER TABLE rider_private_details MODIFY COLUMN vehicle_photo LONGBLOB NOT NULL");
            jdbc.execute("ALTER TABLE rider_private_details MODIFY COLUMN license_document LONGBLOB NOT NULL");
        } catch (Exception ignored) {
            // Table may not exist yet or is already LONGBLOB
        }
    }
}
