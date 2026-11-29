package com.emanuelepaiano.amelielib.cli;

import java.nio.file.Path;
import java.util.function.Function;

/**
 * AG4: CLI configuration resolution — base URL and Bearer token.
 *
 * <p>Priority (highest first):
 * <ol>
 *   <li>command-line option ({@code --url} / {@code --token})</li>
 *   <li>environment variable ({@code AMELIB_URL} / {@code AMELIB_TOKEN})</li>
 *   <li>config file ({@code ~/.amelilib/config.json}, written by {@code amelilib login})</li>
 *   <li>default ({@code http://localhost:8080}, no token)</li>
 * </ol>
 */
public final class CliConfig {

    public static final String DEFAULT_BASE_URL = "http://localhost:8080";
    public static final String ENV_URL = "AMELIB_URL";
    public static final String ENV_TOKEN = "AMELIB_TOKEN";

    private CliConfig() {
    }

    /** Path of the config file: {@code ~/.amelilib/config.json}. */
    public static Path defaultConfigPath() {
        return Path.of(System.getProperty("user.home"), ".amelilib", "config.json");
    }

    /** Resolved configuration; {@code token} may be {@code null} (only login needs no token). */
    public record Resolved(String baseUrl, String token) {
    }

    /**
     * Resolves the effective configuration.
     *
     * @param optionUrl   value of {@code --url}, or {@code null}
     * @param optionToken value of {@code --token}, or {@code null}
     * @param env         environment lookup (injectable for tests)
     * @param configPath  path of the config file (injectable for tests)
     */
    public static Resolved resolve(String optionUrl, String optionToken,
                                   Function<String, String> env, Path configPath) {
        CliConfigFile.Stored stored = CliConfigFile.read(configPath);
        String baseUrl = firstPresent(optionUrl, env.apply(ENV_URL),
                stored == null ? null : stored.baseUrl(), DEFAULT_BASE_URL);
        String token = firstPresent(optionToken, env.apply(ENV_TOKEN),
                stored == null ? null : stored.token());
        return new Resolved(baseUrl, token);
    }

    private static String firstPresent(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
