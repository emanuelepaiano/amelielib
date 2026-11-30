package com.emanuelepaiano.amelielib.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;
import picocli.CommandLine.Parameters;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * AG4: {@code amelilib members} — member management (mirrors {@code /api/members}).
 */
@Command(name = "members", description = "Member management")
public class MembersCommand {

    @ParentCommand
    AmelielibCli root;

    public AmelielibCli root() {
        return root;
    }

    @Command(name = "list", description = "List members (paginated, filters)")
    public static class ListMembersCommand implements Callable<Integer> {
        @ParentCommand
        MembersCommand parent;

        @Option(names = "--first-name")
        String firstName;
        @Option(names = "--last-name")
        String lastName;
        @Option(names = "--active", description = "true/false")
        Boolean active;
        @Option(names = "--page")
        int page = 0;
        @Option(names = "--size")
        int size = 10;

        @Override
        public Integer call() {
            Map<String, String> query = new LinkedHashMap<>();
            query.put("firstName", firstName);
            query.put("lastName", lastName);
            query.put("active", active == null ? null : String.valueOf(active));
            query.put("page", String.valueOf(page));
            query.put("size", String.valueOf(size));
            parent.root().printPage(parent.root().client().get("/api/members", query));
            return 0;
        }
    }

    @Command(name = "get", description = "Get a member by id")
    public static class GetMemberCommand implements Callable<Integer> {
        @ParentCommand
        MembersCommand parent;

        @Parameters(index = "0", description = "Member id")
        long id;

        @Override
        public Integer call() {
            Output.json(parent.root().client().get("/api/members/" + id, null));
            return 0;
        }
    }

    @Command(name = "add", description = "Add a member")
    public static class AddMemberCommand implements Callable<Integer> {
        @ParentCommand
        MembersCommand parent;

        @Option(names = "--first-name", required = true)
        String firstName;
        @Option(names = "--last-name", required = true)
        String lastName;
        @Option(names = "--email", required = true)
        String email;
        @Option(names = "--phone")
        String phone;
        @Option(names = "--street")
        String street;
        @Option(names = "--zip-code")
        String zipCode;
        @Option(names = "--city")
        String city;
        @Option(names = "--province")
        String province;
        @Option(names = "--registration-date", description = "ISO-8601 date (yyyy-MM-dd, default today)")
        LocalDate registrationDate;
        @Option(names = "--active", description = "true/false (default true)")
        Boolean active;

        @Override
        public Integer call() {
            ObjectNode body = new ObjectMapper().createObjectNode();
            body.put("firstName", firstName);
            body.put("lastName", lastName);
            body.put("email", email);
            if (phone != null) {
                body.put("phone", phone);
            }
            if (street != null) {
                body.put("street", street);
            }
            if (zipCode != null) {
                body.put("zipCode", zipCode);
            }
            if (city != null) {
                body.put("city", city);
            }
            if (province != null) {
                body.put("province", province);
            }
            if (registrationDate != null) {
                body.putPOJO("registrationDate", registrationDate);
            }
            if (active != null) {
                body.put("active", active);
            }
            Output.json(parent.root().client().post("/api/members", body));
            return 0;
        }
    }

    @Command(name = "update", description = "Update a member (only the given fields)")
    public static class UpdateMemberCommand implements Callable<Integer> {
        @ParentCommand
        MembersCommand parent;

        @Parameters(index = "0", description = "Member id")
        long id;
        @Option(names = "--first-name")
        String firstName;
        @Option(names = "--last-name")
        String lastName;
        @Option(names = "--email")
        String email;
        @Option(names = "--phone")
        String phone;
        @Option(names = "--street")
        String street;
        @Option(names = "--zip-code")
        String zipCode;
        @Option(names = "--city")
        String city;
        @Option(names = "--province")
        String province;
        @Option(names = "--registration-date", description = "ISO-8601 date (yyyy-MM-dd)")
        LocalDate registrationDate;
        @Option(names = "--active", description = "true/false (absent: unchanged)")
        Boolean active;

        @Override
        public Integer call() {
            AmelielibCli root = parent.root();
            JsonNode current = root.client().get("/api/members/" + id, null);
            ObjectNode body = (ObjectNode) current.deepCopy();
            if (firstName != null) {
                body.put("firstName", firstName);
            }
            if (lastName != null) {
                body.put("lastName", lastName);
            }
            if (email != null) {
                body.put("email", email);
            }
            if (phone != null) {
                body.put("phone", phone);
            }
            if (street != null) {
                body.put("street", street);
            }
            if (zipCode != null) {
                body.put("zipCode", zipCode);
            }
            if (city != null) {
                body.put("city", city);
            }
            if (province != null) {
                body.put("province", province);
            }
            if (registrationDate != null) {
                body.putPOJO("registrationDate", registrationDate);
            }
            if (active != null) {
                body.put("active", active);
            }
            Output.json(root.client().put("/api/members/" + id, body));
            return 0;
        }
    }

    @Command(name = "delete", description = "Delete a member (400 if it has associated loans)")
    public static class DeleteMemberCommand implements Callable<Integer> {
        @ParentCommand
        MembersCommand parent;

        @Parameters(index = "0", description = "Member id")
        long id;

        @Override
        public Integer call() {
            parent.root().client().delete("/api/members/" + id);
            System.out.println("Member " + id + " deleted");
            return 0;
        }
    }
}
