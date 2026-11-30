package com.emanuelepaiano.amelielib.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Set;

/**
 * AG4: CLI configuration persistence in {@code ~/.amelilib/config.json}
 * ({@code baseUrl} + {@code token}). Written by {@code amelilib login};
 * the file is kept owner-only readable when the filesystem supports POSIX
 * permissions (the token is a credential).
 */
public final class CliConfigFile {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private CliConfigFile() {
    }

    /** Stored configuration; fields may be {@code null} when absent. */
    public record Stored(String baseUrl, String token) {
    }

    /** Reads the config file; returns {@code null} when it does not exist. */
    public static Stored read(Path path) {
        if (!Files.exists(path)) {
            return null;
        }
        try {
            var node = MAPPER.readTree(Files.readString(path));
            return new Stored(node.path("baseUrl").asText(null), node.path("token").asText(null));
        } catch (IOException e) {
            throw new CliException("Cannot read config file " + path + ": " + e.getMessage());
        }
    }

    /** Writes the config file, creating the parent directory when needed. */
    public static void write(Path path, String baseUrl, String token) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            var node = MAPPER.createObjectNode();
            if (baseUrl != null && !baseUrl.isBlank()) {
                node.put("baseUrl", baseUrl);
            }
            if (token != null && !token.isBlank()) {
                node.put("token", token);
            }
            Files.writeString(path, MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(node));
            try {
                Files.setPosixFilePermissions(path,
                        Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
            } catch (UnsupportedOperationException | IOException ignored) {
                // non-POSIX filesystem: keep the default permissions
            }
        } catch (IOException e) {
            throw new CliException("Cannot write config file " + path + ": " + e.getMessage());
        }
    }
}
