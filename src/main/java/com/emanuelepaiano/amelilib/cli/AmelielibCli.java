package com.emanuelepaiano.amelielib.cli;

import com.emanuelepaiano.amelielib.model.BookStatus;
import com.emanuelepaiano.amelielib.model.LoanStatus;
import picocli.CommandLine;
import com.fasterxml.jackson.databind.JsonNode;
import picocli.CommandLine.Command;
import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.Option;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.Callable;

/**
 * AG4: Amelielib CLI — a thin wrapper over the REST API for humans and
 * shell automation.
 *
 * <p>Configuration (highest priority first): {@code --url}/{@code --token}
 * options, environment variables {@code AMELIB_URL}/{@code AMELIB_TOKEN},
 * config file {@code ~/.amelilib/config.json} (written by {@code login}),
 * default {@code http://localhost:8080}.
 *
 * <p>Output: pretty JSON by default; {@code --table} renders list endpoints
 * as an aligned table.
 */
@Command(name = "amelilib",
        mixinStandardHelpOptions = true,
        version = "amelilib-cli 2.1.0",
        description = "Amelielib CLI — books, members, loans and locations via the REST API")
public class AmelielibCli implements Callable<Integer> {

    @Option(names = {"-u", "--url"},
            description = "Base URL (default: $AMELIB_URL, config file, or http://localhost:8080)")
    String url;

    @Option(names = {"-t", "--token"},
            description = "Bearer token (default: $AMELIB_TOKEN, config file)")
    String token;

    @Option(names = {"--table"},
            description = "Table output for list commands (default: JSON)")
    boolean table;

    @Override
    public Integer call() {
        System.err.println("No command specified — try 'amelilib --help'.");
        return 1;
    }

    /**
     * Creates the root command line with the full subcommand hierarchy.
     *
     * <p>Subcommands are registered programmatically (picocli does not auto-detect
     * them from fields). Type converters are registered last so they apply to
     * every subcommand.
     */
    public static CommandLine createCommandLine() {
        CommandLine commandLine = new CommandLine(new AmelielibCli());

        CommandLine books = new CommandLine(new BooksCommand());
        books.addSubcommand(new BooksCommand.ListBooksCommand());
        books.addSubcommand(new BooksCommand.GetBookCommand());
        books.addSubcommand(new BooksCommand.AddBookCommand());
        books.addSubcommand(new BooksCommand.UpdateBookCommand());
        books.addSubcommand(new BooksCommand.DeleteBookCommand());
        commandLine.addSubcommand(books);

        CommandLine members = new CommandLine(new MembersCommand());
        members.addSubcommand(new MembersCommand.ListMembersCommand());
        members.addSubcommand(new MembersCommand.GetMemberCommand());
        members.addSubcommand(new MembersCommand.AddMemberCommand());
        members.addSubcommand(new MembersCommand.UpdateMemberCommand());
        members.addSubcommand(new MembersCommand.DeleteMemberCommand());
        commandLine.addSubcommand(members);

        CommandLine loans = new CommandLine(new LoansCommand());
        loans.addSubcommand(new LoansCommand.ListLoansCommand());
        loans.addSubcommand(new LoansCommand.GetLoanCommand());
        loans.addSubcommand(new LoansCommand.CheckoutCommand());
        loans.addSubcommand(new LoansCommand.ReturnCommand());
        loans.addSubcommand(new LoansCommand.ExtendCommand());
        commandLine.addSubcommand(loans);

        CommandLine locations = new CommandLine(new LocationsCommand());
        locations.addSubcommand(new LocationsCommand.ListLocationsCommand());
        locations.addSubcommand(new LocationsCommand.GetLocationCommand());
        locations.addSubcommand(new LocationsCommand.AddLocationCommand());
        locations.addSubcommand(new LocationsCommand.UpdateLocationCommand());
        locations.addSubcommand(new LocationsCommand.DeleteLocationCommand());
        commandLine.addSubcommand(locations);

        commandLine.addSubcommand(new LoginCommand());
        commandLine.addSubcommand(new WhoAmICommand());

        commandLine.registerConverter(LocalDate.class, new LocalDateConverter());
        commandLine.registerConverter(BookStatus.class, enumConverter(BookStatus.class));
        commandLine.registerConverter(LoanStatus.class, enumConverter(LoanStatus.class));
        return commandLine;
    }

    /** Case-insensitive enum converter (e.g. {@code available} → {@link BookStatus#AVAILABLE}). */
    public static <E extends Enum<E>> ITypeConverter<E> enumConverter(Class<E> type) {
        return value -> {
            try {
                return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new CommandLine.ParameterException(null,
                        "Invalid value '" + value + "' for " + type.getSimpleName()
                                + " (expected: " + Arrays.toString(type.getEnumConstants()) + ")");
            }
        };
    }

    public static void main(String[] args) {
        CommandLine cli = createCommandLine();
        cli.setExecutionExceptionHandler((ex, commandLine, parseResult) -> {
            if (ex instanceof CliException ce) {
                System.err.println("Error: " + ce.getMessage());
                return 1;
            }
            commandLine.getErr().println("Error: " + ex.getMessage());
            return 1;
        });
        System.exit(cli.execute(args));
    }

    /** Resolves the effective configuration (option > env > config file > default). */
    public CliConfig.Resolved config() {
        return CliConfig.resolve(url, token, System::getenv, CliConfig.defaultConfigPath());
    }

    /** Builds an HTTP client from the effective configuration. */
    public ApiClient client() {
        CliConfig.Resolved cfg = config();
        return new ApiClient(cfg.baseUrl(), cfg.token());
    }

    /** Returns the effective token or fails with a hint to run {@code login}. */
    public String requireToken() {
        String effective = config().token();
        if (effective == null || effective.isBlank()) {
            throw new CliException("No token available — run 'amelilib login <user> <password>' "
                    + "or set AMELIB_TOKEN / --token");
        }
        return effective;
    }

    public boolean table() {
        return table;
    }

    /** Prints a Spring Page as a table (with {@code --table}) or as JSON. */
    public void printPage(JsonNode page) {
        if (table) {
            Output.table(page);
        } else {
            Output.json(page);
        }
    }

    /** Converts ISO-8601 date strings (yyyy-MM-dd) to {@link LocalDate}. */
    public static class LocalDateConverter implements ITypeConverter<LocalDate> {
        @Override
        public LocalDate convert(String value) {
            try {
                return LocalDate.parse(value);
            } catch (DateTimeParseException e) {
                throw new CommandLine.ParameterException(null,
                        "Invalid date '" + value + "' (expected ISO-8601, e.g. 2026-11-29)");
            }
        }
    }
}
