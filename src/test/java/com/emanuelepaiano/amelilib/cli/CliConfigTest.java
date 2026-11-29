package com.emanuelepaiano.amelielib.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AG4 TAG4.1: configuration resolution — option > env > config file > default.
 */
class CliConfigTest {

    @TempDir
    Path tmp;

    @Test
    void defaultsWhenNothingConfigured() {
        var cfg = CliConfig.resolve(null, null, key -> null, tmp.resolve("missing.json"));
        assertThat(cfg.baseUrl()).isEqualTo(CliConfig.DEFAULT_BASE_URL);
        assertThat(cfg.token()).isNull();
    }

    @Test
    void fileValuesUsedWhenNoEnvOrOptions() {
        Path file = tmp.resolve("config.json");
        CliConfigFile.write(file, "http://file:9999", "file-token");
        var cfg = CliConfig.resolve(null, null, key -> null, file);
        assertThat(cfg.baseUrl()).isEqualTo("http://file:9999");
        assertThat(cfg.token()).isEqualTo("file-token");
    }

    @Test
    void envOverridesFileAndDefaults() {
        Path file = tmp.resolve("config.json");
        CliConfigFile.write(file, "http://file:9999", "file-token");
        var cfg = CliConfig.resolve(null, null, key -> switch (key) {
            case CliConfig.ENV_URL -> "http://env:8081";
            default -> null;
        }, file);
        assertThat(cfg.baseUrl()).isEqualTo("http://env:8081");
        assertThat(cfg.token()).isEqualTo("file-token");
    }

    @Test
    void optionsOverrideEverything() {
        Path file = tmp.resolve("config.json");
        CliConfigFile.write(file, "http://file:9999", "file-token");
        var cfg = CliConfig.resolve("http://opt:1234", "opt-token", key -> "env-token", file);
        assertThat(cfg.baseUrl()).isEqualTo("http://opt:1234");
        assertThat(cfg.token()).isEqualTo("opt-token");
    }

    @Test
    void configFileRoundTrip() {
        Path file = tmp.resolve("nested/dir/config.json");
        assertThat(CliConfigFile.read(file)).isNull();
        CliConfigFile.write(file, "http://localhost:8080", "tok-1");
        var stored = CliConfigFile.read(file);
        assertThat(stored).isNotNull();
        assertThat(stored.baseUrl()).isEqualTo("http://localhost:8080");
        assertThat(stored.token()).isEqualTo("tok-1");
    }
}
