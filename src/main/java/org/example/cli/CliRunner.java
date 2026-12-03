package org.example.cli;

import org.example.analyzer.AnalysisException;
import org.example.analyzer.JarBytecodeAnalyzer;
import org.example.model.AnalysisReport;
import org.example.report.ConsoleReportPrinter;
import org.example.report.JsonReportWriter;

import java.io.IOException;
import java.io.PrintStream;

/**
 * Orchestrates CLI argument parsing, JAR bytecode analysis, JSON persistence, and console output.
 */
public class CliRunner {

    private final JarBytecodeAnalyzer analyzer;
    private final JsonReportWriter jsonReportWriter;
    private final ConsoleReportPrinter consoleReportPrinter;
    private final PrintStream out;
    private final PrintStream err;

    public CliRunner() {
        this(
                new JarBytecodeAnalyzer(),
                new JsonReportWriter(),
                new ConsoleReportPrinter(),
                System.out,
                System.err
        );
    }

    public CliRunner(
            JarBytecodeAnalyzer analyzer,
            JsonReportWriter jsonReportWriter,
            ConsoleReportPrinter consoleReportPrinter,
            PrintStream out,
            PrintStream err
    ) {
        this.analyzer = analyzer;
        this.jsonReportWriter = jsonReportWriter;
        this.consoleReportPrinter = consoleReportPrinter;
        this.out = out;
        this.err = err;
    }

    public int run(String[] args) {
        CliArguments cliArguments;
        try {
            cliArguments = CliArguments.parse(args);
        } catch (CliArgumentException e) {
            err.println("Error: " + e.getMessage());
            err.println();
            err.print(CliArguments.usageText());
            return 1;
        }

        if (cliArguments.helpRequested()) {
            out.print(CliArguments.usageText());
            return 0;
        }

        AnalysisReport report;
        try {
            report = analyzer.analyze(cliArguments.inputJar());
        } catch (AnalysisException e) {
            err.println("Analysis error: " + e.getMessage());
            return 1;
        }

        try {
            jsonReportWriter.write(report, cliArguments.outputJson());
        } catch (IOException e) {
            err.println("Failed to write JSON report to " + cliArguments.outputJson() + ": " + e.getMessage());
            return 1;
        }

        consoleReportPrinter.print(report, cliArguments.outputJson(), cliArguments.showAllClasses(), out);
        return 0;
    }
}
