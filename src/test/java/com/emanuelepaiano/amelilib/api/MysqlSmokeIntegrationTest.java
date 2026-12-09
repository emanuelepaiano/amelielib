package com.emanuelepaiano.amelielib.api;

import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * OPS2 (TAG2.1): smoke suite against a real MySQL 8 container.
 * Skipped when Docker is not available (see {@link DockerAvailableCondition}).
 */
@Testcontainers
@ExtendWith(DockerAvailableCondition.class)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.auth.enabled=true",
        // OPS3 (TAG3.2): lo schema è creato da Flyway (baseline V1, cartella
        // mysql selezionata da FlywayEngineMigrationStrategy dall'URL del
        // container), Hibernate si limita a validare.
        "spring.jpa.hibernate.ddl-auto=validate"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MysqlSmokeIntegrationTest extends AbstractEngineSmokeTest {

    @Container
    // Pinned to 8.0: the floating `mysql:8` tag now resolves to MySQL 8.4,
    // which is newer than the Hibernate 6.4 / Flyway 9.22.3 combination this
    // stack is tested against. (OPS4: the earlier "Unsupported Database"
    // failure was the missing flyway-mysql module, now added to the pom.)
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        // useSSL=false + allowPublicKeyRetrieval=true: MySQL 8 default auth
        // (caching_sha2_password) over a non-TLS connection.
        // Start the container on demand: Spring's context creation
        // (SpringExtension.beforeAll) can run before Testcontainers'
        // beforeAll, so getJdbcUrl() must not be called before the container
        // is up. start() is idempotent, so this is safe even if the
        // Testcontainers extension also starts the container.
        registry.add("spring.datasource.url", () -> {
            if (!mysql.isRunning()) {
                mysql.start();
            }
            return mysql.getJdbcUrl() + "?useSSL=false&allowPublicKeyRetrieval=true";
        });
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }
}
