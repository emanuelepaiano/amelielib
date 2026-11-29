package com.emanuelepaiano.amelielib.service;

/**
 * AG1: enablement state of the agent module (the MCP endpoint {@code /mcp}).
 * TAG1.1: backed by the {@code amelilib.agent.enabled} property (default off).
 * AG2: will be backed by the runtime toggle in Settings → Advanced.
 */
@FunctionalInterface
public interface AgentEnabledProvider {

    /** @return {@code true} when the agent module (MCP endpoint) is enabled. */
    boolean enabled();
}
