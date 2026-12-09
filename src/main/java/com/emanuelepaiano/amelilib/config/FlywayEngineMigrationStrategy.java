package com.emanuelepaiano.amelielib.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/**
 * OPS3 (TAG3.2): selects the Flyway migration folder for the active database
 * engine.
 *
 * <p>Flyway has no built-in vendor-specific location selection, and the four
 * engines (H2 / SQLite / PostgreSQL / MySQL) need genuinely different DDL
 * (identity columns, native enums, FK syntax). The schema therefore lives in
 * four folders — {@code db/migration/{h2,sqlite,postgresql,mysql}} — and this
 * strategy points Flyway at the one matching the resolved
 * {@code spring.datasource.url}.
 *
 * <p>The URL is read from the {@link Environment} at migration time, so it
 * reflects the final effective value (env &gt; settings file &gt; profile),
 * regardless of which source provided it. A fresh {@link Flyway} instance is
 * built against that location because the Spring-managed instance is already
 * configured with the default location and {@code Flyway.configure()} is a
 * static factory that cannot reconfigure an existing instance.
 *
 * <p>{@code baseline-on-migrate} + {@code baseline-version=1} make the run
 * safe for both cases: an empty database executes {@code V1__baseline.sql},
 * while an existing (pre-Flyway) database is baselined at version 1 and the
 * baseline is skipped — no data loss.
 *
 * <p>This bean is a {@code @Component}, so it is active in the full application
 * context and in {@code @SpringBootTest} tests, but not in {@code @DataJpaTest}
 * slices (which do not load components). Slices rely on
 * {@code spring.flyway.locations=db/migration/h2} in the test properties.
 */
@Component
public class FlywayEngineMigrationStrategy implements FlywayMigrationStrategy {

    private final DataSource dataSource;
    private final Environment environment;

    public FlywayEngineMigrationStrategy(DataSource dataSource, Environment environment) {
        this.dataSource = dataSource;
        this.environment = environment;
    }

    @Override
    public void migrate(Flyway flyway) {
        String engine = resolveEngine(environment.getProperty("spring.datasource.url", ""));
        Flyway engineFlyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("db/migration/" + engine)
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load();
        engineFlyway.migrate();
    }

    /** Maps the JDBC URL scheme to the migration folder name. */
    private String resolveEngine(String url) {
        if (url.startsWith("jdbc:postgresql")) {
            return "postgresql";
        }
        if (url.startsWith("jdbc:mysql")) {
            return "mysql";
        }
        if (url.startsWith("jdbc:sqlite")) {
            return "sqlite";
        }
        return "h2";
    }
}
