package com.emanuelepaiano.amelielib.cli;

/**
 * AG4: CLI error — the message is printed to stderr and the process exits with code 1.
 */
public class CliException extends RuntimeException {

    public CliException(String message) {
        super(message);
    }
}
