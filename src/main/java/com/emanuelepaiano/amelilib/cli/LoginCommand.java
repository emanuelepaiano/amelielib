package com.emanuelepaiano.amelielib.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import picocli.CommandLine.Command;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Parameters;

import java.util.concurrent.Callable;

/**
 * AG4: {@code amelilib login <username> <password>} — authenticates against
 * {@code POST /api/auth/login} and stores the token (and the effective base
 * URL) in the config file {@code ~/.amelilib/config.json}.
 */
@Command(name = "login",
        description = "Authenticate and store the token in the config file")
public class LoginCommand implements Callable<Integer> {

    @ParentCommand
    AmelielibCli root;

    @Parameters(index = "0", description = "Username")
    String username;

    @Parameters(index = "1", description = "Password")
    String password;

    @Override
    public Integer call() {
        ObjectNode body = new ObjectMapper().createObjectNode();
        body.put("username", username);
        body.put("password", password);
        var response = root.client().post("/api/auth/login", body);
        String token = response.path("token").asText(null);
        if (token == null || token.isBlank()) {
            throw new CliException("Login response has no token");
        }
        CliConfig.Resolved cfg = root.config();
        CliConfigFile.write(CliConfig.defaultConfigPath(), cfg.baseUrl(), token);
        Output.json(response);
        return 0;
    }
}
