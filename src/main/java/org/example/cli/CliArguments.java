package org.example.cli;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * Parsed command-line arguments for the bytecode analyzer CLI.
 */
public record CliArguments(
        Path inputJar,
        Path outputJson,
        boolean showAllClasses,
        boolean helpRequested
) {

    public static CliArguments parse(String[] args) throws CliArgumentException {
        Path inputJar = null;
        Path outputJson = null;
        boolean showAllClasses = false;
        boolean helpRequested = false;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "-h", "--help" -> helpRequested = true;
                case "-a", "--all-classes" -> showAllClasses = true;
                case "-i", "--input" -> {
                    if (inputJar != null) {
                        throw new CliArgumentException("Input JAR path was specified more than once.");
                    }
                    inputJar = toPath(requireOptionValue(args, ++i, arg), "input JAR");
                }
                case "-o", "--output" -> {
                    if (outputJson != null) {
                        throw new CliArgumentException("Output JSON path was specified more than once.");
                    }
                    outputJson = toPath(requireOptionValue(args, ++i, arg), "output JSON");
                }
                default -> {
                    if (arg.startsWith("-")) {
                        throw new CliArgumentException("Unknown option: " + arg);
                    }
                    if (inputJar == null) {
                        inputJar = toPath(arg, "input JAR");
                    } else if (outputJson == null) {
                        outputJson = toPath(arg, "output JSON");
                    } else {
                        throw new CliArgumentException("Unexpected positional argument: " + arg);
                    }
                }
            }
        }

        if (helpRequested) {
            return new CliArguments(inputJar, outputJson, showAllClasses, true);
        }

        if (inputJar == null) {
            throw new CliArgumentException("Missing required input JAR path.");
        }

        if (outputJson == null) {
            outputJson = defaultOutputPath(inputJar);
        }

        return new CliArguments(inputJar, outputJson, showAllClasses, false);
    }

    public static String usageText() {
        return """
                Usage:
                  bytecode-analyzer <input.jar> [output.json] [--all-classes]
                  bytecode-analyzer -i <input.jar> [-o <output.json>] [--all-classes]

                Options:
                  -i, --input <path>    Path to the JAR file to analyze (required)
                  -o, --output <path>   Path to write the JSON report (default: <jar-name>-report.json)
                  -a, --all-classes     Print metrics for every class to the console
                  -h, --help            Show this help message
                """;
    }

    private static String requireOptionValue(String[] args, int valueIndex, String optionName)
            throws CliArgumentException {
        if (valueIndex >= args.length || args[valueIndex].isBlank()) {
            throw new CliArgumentException("Missing value for option: " + optionName);
        }
        return args[valueIndex];
    }

    private static Path toPath(String rawPath, String label) throws CliArgumentException {
        try {
            return Path.of(rawPath);
        } catch (InvalidPathException e) {
            throw new CliArgumentException("Invalid " + label + " path: " + rawPath);
        }
    }

    private static Path defaultOutputPath(Path inputJar) {
        String fileName = inputJar.getFileName().toString();
        String baseName = fileName.endsWith(".jar")
                ? fileName.substring(0, fileName.length() - ".jar".length())
                : fileName;
        return Path.of(baseName + "-report.json");
    }
}
