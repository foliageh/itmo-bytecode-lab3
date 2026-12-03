package org.example.cli;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.example.analyzer.JarBytecodeAnalyzer;
import org.example.report.ConsoleReportPrinter;
import org.example.report.JsonReportWriter;
import org.example.testutil.TestJarBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliRunnerTest {

    @TempDir
    Path tempDir;

    @Test
    void writesValidJsonReportAndConsoleOutputForSampleJar() throws Exception {
        Path outputJson = tempDir.resolve("nested/out-report.json");
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();

        CliRunner runner = createRunner(stdout, stderr);
        int exitCode = runner.run(new String[]{
                "-i", "src/main/resources/sample.jar",
                "-o", outputJson.toString()
        });

        assertEquals(0, exitCode);
        assertEquals("", stderr.toString(StandardCharsets.UTF_8));
        assertTrue(Files.exists(outputJson));

        String consoleText = stdout.toString(StandardCharsets.UTF_8);
        assertTrue(consoleText.contains("JAR Bytecode Analysis Report: sample.jar"));
        assertTrue(consoleText.contains("Max inheritance depth       : 1"));
        assertTrue(consoleText.contains("Average inheritance depth   : 0.6250"));

        JsonObject json = JsonParser.parseString(Files.readString(outputJson, StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals("sample.jar", json.get("jarFile").getAsString());
        JsonObject summary = json.getAsJsonObject("summary");
        assertEquals(8, summary.get("analyzedClassCount").getAsInt());
        assertEquals(2, summary.get("interfaceCount").getAsInt());
        assertEquals(1, summary.get("maxInheritanceDepth").getAsInt());
        assertEquals(8, json.getAsJsonArray("classes").size());
    }

    @Test
    void printsHelpAndExitsZero() {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();

        int exitCode = createRunner(stdout, stderr).run(new String[]{"--help"});

        assertEquals(0, exitCode);
        assertTrue(stdout.toString(StandardCharsets.UTF_8).contains("Usage:"));
        assertEquals("", stderr.toString(StandardCharsets.UTF_8));
    }

    @Test
    void failsGracefullyOnMissingArgumentsAndUnknownOptions() {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();

        assertEquals(1, createRunner(stdout, stderr).run(new String[]{}));
        assertTrue(stderr.toString(StandardCharsets.UTF_8).contains("Missing required input JAR path"));

        stderr.reset();
        assertEquals(1, createRunner(stdout, stderr).run(new String[]{"--unknown"}));
        assertTrue(stderr.toString(StandardCharsets.UTF_8).contains("Unknown option"));
    }

    @Test
    void failsGracefullyOnMissingOrCorruptedJarAndInvalidClassFile() throws Exception {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();

        // Missing file
        int missingCode = createRunner(stdout, stderr).run(new String[]{
                tempDir.resolve("does-not-exist.jar").toString(),
                tempDir.resolve("out.json").toString()
        });
        assertEquals(1, missingCode);
        assertTrue(stderr.toString(StandardCharsets.UTF_8).contains("does not exist"));

        // Input is a directory
        stderr.reset();
        int dirCode = createRunner(stdout, stderr).run(new String[]{
                tempDir.toString(),
                tempDir.resolve("out.json").toString()
        });
        assertEquals(1, dirCode);
        assertTrue(stderr.toString(StandardCharsets.UTF_8).contains("directory"));

        // Not a valid ZIP/JAR file
        stderr.reset();
        Path fakeJar = tempDir.resolve("not-a-jar.jar");
        Files.writeString(fakeJar, "this is not a zip archive", StandardCharsets.UTF_8);
        int corruptJarCode = createRunner(stdout, stderr).run(new String[]{
                fakeJar.toString(),
                tempDir.resolve("out.json").toString()
        });
        assertEquals(1, corruptJarCode);
        assertTrue(stderr.toString(StandardCharsets.UTF_8).contains("corrupted JAR"));

        // Corrupted .class bytes inside valid JAR
        stderr.reset();
        Path badClassJar = new TestJarBuilder()
                .addEntry("broken/Bad.class", new byte[]{0x01, 0x02, 0x03, 0x04})
                .writeTo(tempDir.resolve("bad-class.jar"));
        int badClassCode = createRunner(stdout, stderr).run(new String[]{
                badClassJar.toString(),
                tempDir.resolve("out.json").toString()
        });
        assertEquals(1, badClassCode);
        assertTrue(stderr.toString(StandardCharsets.UTF_8).contains("broken/Bad.class"));
    }

    @Test
    void failsGracefullyWhenOutputPathIsDirectory() throws Exception {
        Path existingDir = Files.createDirectory(tempDir.resolve("output-dir"));
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();

        int exitCode = createRunner(stdout, stderr).run(new String[]{
                "src/main/resources/sample.jar",
                existingDir.toString()
        });

        assertEquals(1, exitCode);
        assertTrue(stderr.toString(StandardCharsets.UTF_8).contains("Failed to write JSON report"));
    }

    private static CliRunner createRunner(ByteArrayOutputStream stdout, ByteArrayOutputStream stderr) {
        return new CliRunner(
                new JarBytecodeAnalyzer(),
                new JsonReportWriter(),
                new ConsoleReportPrinter(),
                new PrintStream(stdout, true, StandardCharsets.UTF_8),
                new PrintStream(stderr, true, StandardCharsets.UTF_8)
        );
    }
}
