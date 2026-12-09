package com.emanuelepaiano.amelielib.config;

import com.emanuelepaiano.amelielib.service.DbSettingsService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AM3 (TAM3.2): all'avvio legge {@code data/amelilib-settings.json}
 * (path dalla proprietà {@code amelilib.settings-file}, default
 * {@code data/amelilib-settings.json}) e, se contiene una configurazione
 * completa, sovrascrive i valori di datasource dei profili Spring
 * (spring.datasource.url/driver-class-name/username/password).
 *
 * Priorità delle fonti: variabili d'ambiente &gt; file &gt; profili.
 * Il property source viene aggiunto subito dopo {@code systemEnvironment},
 * quindi env come {@code SPRING_DATASOURCE_URL} restano sempre sovrascrivibili
 * (es. per Docker). Disattivabile con {@code amelilib.dbsettings.enabled=false}
 * (usato dalla suite di test ermetica).
 *
 * OPS3 (TAG3.2): se l'engine effettivo è sqlite, imposta anche
 * {@code spring.jpa.hibernate.ddl-auto=none} — la validazione Hibernate
 * non può passare su SQLite (il driver riporta Types.INTEGER per ogni
 * colonna intera); lo schema resta comunque gestito da Flyway.
 *
 * Registrato in {@code META-INF/spring.factories}.
 */
public class DbSettingsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    /** Nome del property source aggiunto all'ambiente. */
    public static final String SOURCE_NAME = "amelilibSettings";

    private static final Logger log = LoggerFactory.getLogger(DbSettingsEnvironmentPostProcessor.class);

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!"true".equals(environment.getProperty("amelilib.dbsettings.enabled", "true"))) {
            return;
        }
        Map<String, Object> properties = new LinkedHashMap<>(loadProperties(environment));
        // OPS3 (TAG3.2): sqlite-jdbc riporta Types.INTEGER per ogni colonna
        // intera (indipendentemente dal tipo dichiarato), quindi la
        // validazione dello schema di Hibernate non può mai passare su
        // SQLite (le colonne identity devono essere `integer primary key`
        // per funzionare). Lo schema è gestito da Flyway: la validazione è
        // disattivata per l'engine sqlite (priorità env &gt; file &gt; profilo).
        String effectiveUrl = properties.get("spring.datasource.url") != null
                ? (String) properties.get("spring.datasource.url")
                : environment.getProperty("spring.datasource.url");
        if (effectiveUrl != null && effectiveUrl.startsWith("jdbc:sqlite")) {
            properties.put("spring.jpa.hibernate.ddl-auto", "none");
        }
        if (properties.isEmpty()) {
            return;
        }
        PropertySource<?> source = new MapPropertySource(SOURCE_NAME, properties);
        if (environment.getPropertySources().contains("systemEnvironment")) {
            environment.getPropertySources().addAfter("systemEnvironment", source);
        } else {
            environment.getPropertySources().addFirst(source);
        }
    }

    private Map<String, Object> loadProperties(ConfigurableEnvironment environment) {
        String path = environment.getProperty("amelilib.settings-file", "data/amelilib-settings.json");
        File file = new File(path);
        if (!file.isFile()) {
            return Map.of();
        }
        Map<String, Object> properties = new LinkedHashMap<>();
        try {
            JsonNode node = new ObjectMapper().readTree(file);
            String dbType = blankToNull(node.path("dbType").asText(null));
            if (dbType == null || !DbSettingsService.DB_TYPES.contains(dbType)) {
                log.warn("{}: dbType assente o non valido — configurazione ignorata", path);
                return Map.of();
            }
            String jdbcUrl = blankToNull(node.path("jdbcUrl").asText(null));
            String host = blankToNull(node.path("host").asText(null));
            String name = blankToNull(node.path("name").asText(null));
            Integer port = node.path("port").asInt(-1) > 0 ? node.path("port").asInt() : null;
            // Configurazione completa: jdbcUrl esplicito, host+name (per i
            // server), oppure dbType file-based (h2/sqlite) con URL di default.
            boolean complete = "h2".equals(dbType) || "sqlite".equals(dbType)
                    || jdbcUrl != null || (host != null && name != null);
            if (!complete) {
                log.warn("{}: configurazione incompleta per {} — ignorata", path, dbType);
                return Map.of();
            }
            properties.put("spring.datasource.url",
                    jdbcUrl != null ? jdbcUrl : DbSettingsService.buildUrl(dbType, host, port, name));
            properties.put("spring.datasource.driver-class-name", DbSettingsService.driverFor(dbType));
            // Il dialetto SQLite non è nel core di Hibernate 6.4: esplicito,
            // dal complemento hibernate-community-dialects
            if ("sqlite".equals(dbType)) {
                properties.put("spring.jpa.properties.hibernate.dialect",
                        "org.hibernate.community.dialect.SQLiteDialect");
            }
            if ("postgres".equals(dbType) || "mysql".equals(dbType)) {
                String username = blankToNull(node.path("username").asText(null));
                String password = blankToNull(node.path("password").asText(null));
                if (username != null) {
                    properties.put("spring.datasource.username", username);
                }
                if (password != null) {
                    properties.put("spring.datasource.password", password);
                }
            }
        } catch (Exception e) {
            // Un file di configurazione non deve mai far fallire il boot.
            log.warn("{}: file non leggibile — configurazione ignorata: {}", path, e.getMessage());
            return Map.of();
        }
        return properties;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
