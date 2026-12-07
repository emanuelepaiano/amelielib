package com.emanuelepaiano.amelielib.api;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.testcontainers.DockerClientFactory;

/**
 * OPS2 (TAG2.1): JUnit execution condition that skips the engine smoke tests
 * when no Docker daemon is reachable, so that {@code mvn verify} stays green
 * on machines without Docker (the suite still runs in CI, where Docker is
 * available).
 */
public class DockerAvailableCondition implements ExecutionCondition {

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(
            org.junit.jupiter.api.extension.ExtensionContext context) {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            return ConditionEvaluationResult.enabled("Docker is available");
        }
        return ConditionEvaluationResult.disabled(
                "Docker is not available; engine smoke tests skipped");
    }
}
