package com.emanuelepaiano.amelielib.mcp;

import com.emanuelepaiano.amelielib.exception.BusinessException;
import com.emanuelepaiano.amelielib.exception.ResourceNotFoundException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.spec.McpSchema;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * AG1: shared helpers for the MCP tool handlers — argument extraction from
 * the JSON-RPC {@code arguments} map and JSON serialization of results.
 * Domain exceptions become error tool results ({@code isError=true}) so the
 * agent receives the service message without a transport-level failure.
 */
final class McpToolSupport {

    private final ObjectMapper objectMapper;

    McpToolSupport(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Runs a service call and serializes the result as a successful tool result. */
    McpSchema.CallToolResult call(Supplier<Object> action) {
        try {
            return ok(action.get());
        } catch (BusinessException | ResourceNotFoundException e) {
            return error(e.getMessage());
        } catch (IllegalArgumentException e) {
            return error("Argomento non valido: " + e.getMessage());
        }
    }

    /** Serializes a DTO to a successful tool result (JSON text content). */
    McpSchema.CallToolResult ok(Object value) {
        try {
            return McpSchema.CallToolResult.builder()
                    .addTextContent(objectMapper.writeValueAsString(value))
                    .isError(false)
                    .build();
        } catch (JsonProcessingException e) {
            return error("Errore interno: serializzazione del risultato non riuscita (" + e.getMessage() + ")");
        }
    }

    /** Builds an error tool result ({@code isError=true}) with the given message. */
    static McpSchema.CallToolResult error(String message) {
        return McpSchema.CallToolResult.builder()
                .addTextContent(message)
                .isError(true)
                .build();
    }

    // ---- argument extraction --------------------------------------------------

    String str(Map<String, Object> args, String key) {
        Object v = args.get(key);
        return v == null ? null : v.toString();
    }

    Long lng(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(v.toString().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " deve essere un intero");
        }
    }

    Integer intVal(Map<String, Object> args, String key) {
        Long v = lng(args, key);
        return v == null ? null : (int) v.longValue();
    }

    Boolean bool(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        return Boolean.parseBoolean(v.toString().trim());
    }

    List<String> strList(Map<String, Object> args, String key) {
        Object v = args.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        throw new IllegalArgumentException(key + " deve essere una lista di stringhe");
    }

    LocalDate date(Map<String, Object> args, String key) {
        String v = str(args, key);
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(v.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(key + " deve essere una data ISO-8601 (yyyy-MM-dd)");
        }
    }

    <E extends Enum<E>> E enumVal(Class<E> type, Map<String, Object> args, String key) {
        String v = str(args, key);
        if (v == null || v.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, v.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            List<String> allowed = Arrays.stream(type.getEnumConstants()).map(Enum::name).toList();
            throw new IllegalArgumentException(key + " deve essere uno di: " + String.join(", ", allowed));
        }
    }
}
