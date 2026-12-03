package org.example.cli;

/**
 * Thrown when command-line arguments are missing, unknown, or malformed.
 */
public class CliArgumentException extends Exception {

    public CliArgumentException(String message) {
        super(message);
    }
}
