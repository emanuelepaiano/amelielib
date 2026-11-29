package com.emanuelepaiano.amelielib.config;

import com.emanuelepaiano.amelielib.service.AgentEnabledProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * AG1 (TAG1.1): {@link AgentEnabledProvider} backed by the
 * {@code amelilib.agent.enabled} property (default {@code false}: the MCP
 * endpoint {@code /mcp} is off unless explicitly enabled).
 */
@Component
public class AgentEnabledPropertyProvider implements AgentEnabledProvider {

    private final boolean enabled;

    public AgentEnabledPropertyProvider(@Value("${amelilib.agent.enabled:false}") boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public boolean enabled() {
        return enabled;
    }
}
