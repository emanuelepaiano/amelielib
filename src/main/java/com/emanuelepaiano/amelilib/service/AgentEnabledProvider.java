package com.emanuelepaiano.amelielib.service;

/**
 * AG1/AG2: enablement state of the agent module (the MCP endpoint
 * {@code /mcp}). TAG2.1: backed by the runtime toggle in Settings →
 * Advanced ({@code agentEnabled} in {@code data/amelilib-advanced.json}),
 * with priority env {@code AMELIB_AGENT_ENABLED} &gt; file &gt; property
 * {@code amelilib.agent.enabled} (default off).
 */
@FunctionalInterface
public interface AgentEnabledProvider {

    /** @return {@code true} when the agent module (MCP endpoint) is enabled. */
    boolean enabled();
}
