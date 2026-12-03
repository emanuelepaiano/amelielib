package com.emanuelepaiano.amelielib.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.ArrayList;
import java.util.Collections;

/**
 * AG4: CLI output — pretty JSON (default, machine-readable) or a table for
 * list endpoints (Spring Page: {@code content} + pagination metadata).
 */
public final class Output {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .enable(SerializationFeature.INDENT_OUTPUT);

    private Output() {
    }

    /** Prints a value as pretty JSON on stdout. */
    public static void json(Object value) {
        try {
            System.out.println(MAPPER.writeValueAsString(value));
        } catch (Exception e) {
            throw new CliException("Cannot serialize output: " + e.getMessage());
        }
    }

    /** Prints a Spring Page as an aligned table (columns from the first row). */
    public static void table(JsonNode page) {
        JsonNode rows = page.get("content");
        if (rows == null || !rows.isArray() || rows.isEmpty()) {
            System.out.println("(no results)");
            return;
        }
        ArrayList<String> columns = new ArrayList<>();
        rows.get(0).fieldNames().forEachRemaining(columns::add);
        int[] widths = new int[columns.size()];
        for (int i = 0; i < columns.size(); i++) {
            widths[i] = columns.get(i).length();
        }
        ArrayList<String[]> lines = new ArrayList<>();
        for (JsonNode row : rows) {
            String[] cells = new String[columns.size()];
            for (int i = 0; i < columns.size(); i++) {
                JsonNode cell = row.get(columns.get(i));
                String text = cell == null || cell.isNull() ? ""
                        : cell.isTextual() ? cell.asText() : cell.toString();
                cells[i] = text;
                widths[i] = Math.max(widths[i], text.length());
            }
            lines.add(cells);
        }
        StringBuilder sb = new StringBuilder();
        String[] header = columns.toArray(new String[0]);
        sb.append(formatLine(header, widths)).append('\n');
        sb.append(formatLine(Collections.nCopies(columns.size(), "-").toArray(new String[0]), widths)).append('\n');
        for (String[] cells : lines) {
            sb.append(formatLine(cells, widths)).append('\n');
        }
        sb.append(footer(page));
        System.out.println(sb);
    }

    private static String footer(JsonNode page) {
        long total = page.path("totalElements").asLong(-1);
        long number = page.path("number").asLong(0);
        long size = page.path("size").asLong(0);
        long totalPages = Math.max(1, page.path("totalPages").asLong(1));
        return "total " + total + " — page " + (number + 1) + " of " + totalPages + " (size " + size + ")";
    }

    private static String formatLine(String[] cells, int[] widths) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append("  ");
            }
            sb.append(String.format("%-" + widths[i] + "s", cells[i]));
        }
        return sb.toString().stripTrailing();
    }
}
