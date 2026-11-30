package com.emanuelepaiano.amelielib.cli;

import picocli.CommandLine.Command;
import picocli.CommandLine.ParentCommand;

import java.util.concurrent.Callable;

/**
 * AG4: {@code amelilib whoami} — shows the authenticated user
 * ({@code GET /api/auth/me}: username, role, avatar).
 */
@Command(name = "whoami",
        description = "Show the authenticated user (GET /api/auth/me)")
public class WhoAmICommand implements Callable<Integer> {

    @ParentCommand
    AmelielibCli root;

    @Override
    public Integer call() {
        root.requireToken();
        Output.json(root.client().get("/api/auth/me", null));
        return 0;
    }
}
