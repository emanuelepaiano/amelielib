package com.emanuelepaiano.amelielib.config;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.SpringApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AM3 (TAM3.2): il post-processor legge il file di impostazioni all'avvio
 * e sovrascrive i valori di datasource dei profili Spring, restando sotto
 * le variabili d'ambiente (priorità: env &gt; file &gt; profili).
 */
class DbSettingsEnvironmentPostProcessorTest {

    @TempDir
    Path tempDir;

    private ConfigurableEnvironment environment;
    private Path settingsFile;

    @BeforeEach
    void setUp() {
        environment = new StandardEnvironment();
        settingsFile = tempDir.resolve("amelilib-settings.json");
        Map<String, Object> testProps = new LinkedHashMap<>();
        testProps.put("amelilib.settings-file", settingsFile.toString());
        environment.getPropertySources().addFirst(new MapPropertySource("test", testProps));
    }

    private void writeSettings(String json) throws Exception {
        Files.writeString(settingsFile, json);
    }

    private void run() {
        new DbSettingsEnvironmentPostProcessor()
                .postProcessEnvironment(environment, new SpringApplication());
    }

    // File assente → nessuna sovrascrizione
    @Test
    void conFileAssente_nessunaProprietaAggiunta() {
        run();
        assertThat(environment.getPropertySources())
                .noneSatisfy(source -> assertThat(source.getName())
                        .isEqualTo(DbSettingsEnvironmentPostProcessor.SOURCE_NAME));
        assertThat(environment.getProperty("spring.datasource.url")).isNull();
    }

    // Configurazione completa postgres → url, driver, username e password
    @Test
    void conConfigurazionePostgresCompleta_applicaIlDatasource() throws Exception {
        writeSettings("""
                {
                  "dbType": "postgres",
                  "host": "db.lab",
                  "port": 5433,
                  "name": "lib",
                  "username": "u1",
                  "password": "pw1",
                  "jdbcUrl": null
                }
                """);

        run();

        assertThat(environment.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://db.lab:5433/lib");
        assertThat(environment.getProperty("spring.datasource.driver-class-name"))
                .isEqualTo("org.postgresql.Driver");
        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("u1");
        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("pw1");
    }

    // jdbcUrl esplicito prevale sulla derivazione host/port/name
    @Test
    void conJdbcUrlEsplicito_usaQuello() throws Exception {
        writeSettings("""
                {
                  "dbType": "mysql",
                  "host": "h",
                  "port": 3307,
                  "name": "d",
                  "username": "u",
                  "password": "p",
                  "jdbcUrl": "jdbc:mysql://altro:3306/d"
                }
                """);

        run();

        assertThat(environment.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:mysql://altro:3306/d");
        assertThat(environment.getProperty("spring.datasource.driver-class-name"))
                .isEqualTo("com.mysql.cj.jdbc.Driver");
    }

    // dbType file-based senza jdbcUrl → URL di default + driver
    @Test
    void conDbTypeH2Sola_applicaUrlDiDefault() throws Exception {
        writeSettings("{\"dbType\": \"h2\"}");

        run();

        assertThat(environment.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:h2:file:./data/librarydb");
        assertThat(environment.getProperty("spring.datasource.driver-class-name"))
                .isEqualTo("org.h2.Driver");
    }

    // Configurazione incompleta (postgres senza jdbcUrl né host) → ignorata
    @Test
    void conConfigurazioneIncompleta_ignorata() throws Exception {
        writeSettings("{\"dbType\": \"postgres\"}");

        run();

        assertThat(environment.getPropertySources())
                .noneSatisfy(source -> assertThat(source.getName())
                        .isEqualTo(DbSettingsEnvironmentPostProcessor.SOURCE_NAME));
    }

    // dbType non valido → ignorata
    @Test
    void conDbTypeNonValido_ignorata() throws Exception {
        writeSettings("{\"dbType\": \"oracle\"}");

        run();

        assertThat(environment.getPropertySources())
                .noneSatisfy(source -> assertThat(source.getName())
                        .isEqualTo(DbSettingsEnvironmentPostProcessor.SOURCE_NAME));
    }

    // File corrotto → ignorata (mai un boot rotto per un file di config)
    @Test
    void conFileCorrotto_ignorata() throws Exception {
        writeSettings("{ non-già-json ");

        run();

        assertThat(environment.getPropertySources())
                .noneSatisfy(source -> assertThat(source.getName())
                        .isEqualTo(DbSettingsEnvironmentPostProcessor.SOURCE_NAME));
    }

    // Disabilitato (suite di test ermetica) → nessuna sovrascrizione
    @Test
    void disabilitato_nessunaProprietaAggiunta() throws Exception {
        writeSettings("{\"dbType\": \"sqlite\"}");
        Map<String, Object> off = new LinkedHashMap<>();
        off.put("amelilib.dbsettings.enabled", "false");
        environment.getPropertySources().addFirst(new MapPropertySource("test-disabled", off));

        run();

        assertThat(environment.getPropertySources())
                .noneSatisfy(source -> assertThat(source.getName())
                        .isEqualTo(DbSettingsEnvironmentPostProcessor.SOURCE_NAME));
    }

    // Priorità: il property source va subito dopo systemEnvironment, quindi
    // le variabili d'ambiente (SPRING_DATASOURCE_URL, …) lo sovrascrivono.
    @Test
    void priorita_dopoSystemEnvironment() throws Exception {
        writeSettings("{\"dbType\": \"sqlite\"}");

        run();

        var sources = environment.getPropertySources();
        int indexEnv = -1;
        int indexFile = -1;
        int index = 0;
        for (var ps : sources) {
            if ("systemEnvironment".equals(ps.getName())) {
                indexEnv = index;
            } else if (DbSettingsEnvironmentPostProcessor.SOURCE_NAME.equals(ps.getName())) {
                indexFile = index;
            }
            index++;
        }
        assertThat(indexEnv).isNotNegative();
        assertThat(indexFile).isEqualTo(indexEnv + 1);
        assertThat(environment.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:sqlite:./data/amelilib.sqlite");
        // Il dialetto SQLite non è nel core di Hibernate 6.4: esplicito
        assertThat(environment.getProperty("spring.jpa.properties.hibernate.dialect"))
                .isEqualTo("org.hibernate.community.dialect.SQLiteDialect");
    }
}
