package org.example;

import org.example.cli.CliRunner;

/**
 * Application entry point for the JVM bytecode JAR analyzer.
 */
public final class Main {

    public static void main(String[] args) {
        int exitCode = new CliRunner().run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }
}
