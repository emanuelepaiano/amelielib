package com.emanuelepaiano.amelielib.agent;

import com.emanuelepaiano.amelielib.mcp.LibraryMcpTools;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * AG3 (TAG3.1): espone i tool MCP (AG1) all'assistente — zero duplicazione:
 * riusa le definizioni e gli handler di {@link LibraryMcpTools#specifications()}.
 * Gli handler MCP ignorano l'exchange, quindi l'esecuzione senza sessione
 * MCP ({@code apply(null, ...)}) è equivalente a quella del server.
 */
@Component
public class LibraryToolRegistry {

    private final LibraryMcpTools tools;

    public LibraryToolRegistry(LibraryMcpTools tools) {
        this.tools = tools;
    }

    /** Definizioni tool nel formato OpenAI (parametro {@code tools} del provider). */
    public List<ToolSpec> specs() {
        return tools.specifications().stream()
                .map(spec -> new ToolSpec(
                        spec.tool().name(),
                        spec.tool().description(),
                        spec.tool().inputSchema()))
                .toList();
    }

    /**
     * Esegue un tool per nome (stessi handler del server MCP AG1).
     * Restituisce il risultato come testo (JSON o messaggio d'errore);
     * tool sconosciuto → testo d'errore che il modello può auto-correggere.
     */
    public String execute(String name, Map<String, Object> args) {
        Optional<McpServerFeatures.SyncToolSpecification> spec = tools.specifications().stream()
                .filter(s -> s.tool().name().equals(name))
                .findFirst();
        if (spec.isEmpty()) {
            return "Errore: tool sconosciuto: " + name;
        }
        McpSchema.CallToolResult result = spec.get().callHandler()
                .apply(null, new McpSchema.CallToolRequest(name, args == null ? Map.of() : args));
        StringBuilder sb = new StringBuilder();
        for (McpSchema.Content c : result.content()) {
            if (c instanceof McpSchema.TextContent text) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(text.text());
            }
        }
        String text = sb.toString();
        return Boolean.TRUE.equals(result.isError()) ? "Errore: " + text : text;
    }
}
