package com.emanuelepaiano.amelielib.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Parameters;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * AG4: {@code amelilib locations} — location management (mirrors {@code /api/locations}).
 */
@Command(name = "locations", description = "Location management")
public class LocationsCommand {

    @ParentCommand
    AmelielibCli root;

    public AmelielibCli root() {
        return root;
    }

    @Command(name = "list", description = "List locations (paginated, q filter)")
    public static class ListLocationsCommand implements Callable<Integer> {
        @ParentCommand
        LocationsCommand parent;

        @Option(names = "--q", description = "Filter (name or corridor, case-insensitive substring)")
        String q;
        @Option(names = "--page")
        int page = 0;
        @Option(names = "--size")
        int size = 10;

        @Override
        public Integer call() {
            Map<String, String> query = new LinkedHashMap<>();
            query.put("q", q);
            query.put("page", String.valueOf(page));
            query.put("size", String.valueOf(size));
            parent.root().printPage(parent.root().client().get("/api/locations", query));
            return 0;
        }
    }

    @Command(name = "get", description = "Get a location by id")
    public static class GetLocationCommand implements Callable<Integer> {
        @ParentCommand
        LocationsCommand parent;

        @Parameters(index = "0", description = "Location id")
        long id;

        @Override
        public Integer call() {
            Output.json(parent.root().client().get("/api/locations/" + id, null));
            return 0;
        }
    }

    @Command(name = "add", description = "Add a location")
    public static class AddLocationCommand implements Callable<Integer> {
        @ParentCommand
        LocationsCommand parent;

        @Option(names = "--name", required = true)
        String name;
        @Option(names = "--corridor")
        String corridor;

        @Override
        public Integer call() {
            ObjectNode body = new ObjectMapper().createObjectNode();
            body.put("name", name);
            if (corridor != null) {
                body.put("corridor", corridor);
            }
            Output.json(parent.root().client().post("/api/locations", body));
            return 0;
        }
    }

    @Command(name = "update", description = "Update a location (empty --corridor clears it)")
    public static class UpdateLocationCommand implements Callable<Integer> {
        @ParentCommand
        LocationsCommand parent;

        @Parameters(index = "0", description = "Location id")
        long id;
        @Option(names = "--name")
        String name;
        @Option(names = "--corridor", description = "New corridor; empty string clears it")
        String corridor;

        @Override
        public Integer call() {
            AmelielibCli root = parent.root();
            JsonNode current = root.client().get("/api/locations/" + id, null);
            ObjectNode body = (ObjectNode) current.deepCopy();
            if (name != null) {
                body.put("name", name);
            }
            if (corridor != null) {
                if (corridor.isEmpty()) {
                    body.putNull("corridor");
                } else {
                    body.put("corridor", corridor);
                }
            }
            Output.json(root.client().put("/api/locations/" + id, body));
            return 0;
        }
    }

    @Command(name = "delete", description = "Delete a location (400 if books are placed there)")
    public static class DeleteLocationCommand implements Callable<Integer> {
        @ParentCommand
        LocationsCommand parent;

        @Parameters(index = "0", description = "Location id")
        long id;

        @Override
        public Integer call() {
            parent.root().client().delete("/api/locations/" + id);
            System.out.println("Location " + id + " deleted");
            return 0;
        }
    }
}
