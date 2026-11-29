package com.emanuelepaiano.amelielib.cli;

import com.emanuelepaiano.amelielib.model.LoanStatus;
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
 * AG4: {@code amelilib loans} — loan management (mirrors {@code /api/loans}).
 */
@Command(name = "loans", description = "Loan management")
public class LoansCommand {

    @ParentCommand
    AmelielibCli root;

    public AmelielibCli root() {
        return root;
    }

    @Command(name = "list", description = "List loans (paginated, filters)")
    public static class ListLoansCommand implements Callable<Integer> {
        @ParentCommand
        LoansCommand parent;

        @Option(names = "--status")
        LoanStatus status;
        @Option(names = "--overdue", description = "true/false")
        Boolean overdue;
        @Option(names = "--q", description = "Search (book title or member name)")
        String q;
        @Option(names = "--page")
        int page = 0;
        @Option(names = "--size")
        int size = 10;

        @Override
        public Integer call() {
            Map<String, String> query = new LinkedHashMap<>();
            query.put("status", status == null ? null : status.name());
            query.put("overdue", overdue == null ? null : String.valueOf(overdue));
            query.put("q", q);
            query.put("page", String.valueOf(page));
            query.put("size", String.valueOf(size));
            parent.root().printPage(parent.root().client().get("/api/loans", query));
            return 0;
        }
    }

    @Command(name = "get", description = "Get a loan by id")
    public static class GetLoanCommand implements Callable<Integer> {
        @ParentCommand
        LoansCommand parent;

        @Parameters(index = "0", description = "Loan id")
        long id;

        @Override
        public Integer call() {
            Output.json(parent.root().client().get("/api/loans/" + id, null));
            return 0;
        }
    }

    @Command(name = "checkout", description = "Check out a book to a member")
    public static class CheckoutCommand implements Callable<Integer> {
        @ParentCommand
        LoansCommand parent;

        @Option(names = "--book-id", required = true)
        Long bookId;
        @Option(names = "--member-id", required = true)
        Long memberId;
        @Option(names = "--checkout-date", description = "ISO-8601 date (yyyy-MM-dd, default today)")
        LocalDate checkoutDate;
        @Option(names = "--due-date", description = "ISO-8601 date (yyyy-MM-dd, default checkout + configured loan days)")
        LocalDate dueDate;

        @Override
        public Integer call() {
            ObjectNode body = new ObjectMapper().createObjectNode();
            body.put("bookId", bookId);
            body.put("memberId", memberId);
            if (checkoutDate != null) {
                body.putPOJO("checkoutDate", checkoutDate);
            }
            if (dueDate != null) {
                body.putPOJO("dueDate", dueDate);
            }
            Output.json(parent.root().client().post("/api/loans", body));
            return 0;
        }
    }

    @Command(name = "return", description = "Return a loan (book becomes available)")
    public static class ReturnCommand implements Callable<Integer> {
        @ParentCommand
        LoansCommand parent;

        @Parameters(index = "0", description = "Loan id")
        long id;

        @Override
        public Integer call() {
            Output.json(parent.root().client().post("/api/loans/" + id + "/return", null));
            return 0;
        }
    }

    @Command(name = "extend", description = "Extend an active (non-overdue) loan to a new due date")
    public static class ExtendCommand implements Callable<Integer> {
        @ParentCommand
        LoansCommand parent;

        @Parameters(index = "0", description = "Loan id")
        long id;
        @Option(names = "--due-date", required = true, description = "New due date (ISO-8601, later than the current one)")
        LocalDate dueDate;

        @Override
        public Integer call() {
            ObjectNode body = new ObjectMapper().createObjectNode();
            body.putPOJO("dueDate", dueDate);
            Output.json(parent.root().client().post("/api/loans/" + id + "/extend", body));
            return 0;
        }
    }
}
