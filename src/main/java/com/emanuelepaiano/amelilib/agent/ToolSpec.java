package com.emanuelepaiano.amelielib.agent;

import java.util.Map;

/**
 * AG3 (TAG3.1): definizione tool nel formato OpenAI
 * ({@code {"type": "function", "function": {...}}}); {@code parameters} è lo
 * JSON Schema del tool MCP (già OpenAI-compatibile, AG1).
 */
public record ToolSpec(String name, String description, Map<String, Object> parameters) {
}
