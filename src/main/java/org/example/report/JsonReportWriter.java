package org.example.report;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.example.model.AnalysisReport;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Serializes an {@link AnalysisReport} to pretty-printed UTF-8 JSON.
 */
public class JsonReportWriter {

    private final Gson gson;

    public JsonReportWriter() {
        this.gson = new GsonBuilder()
                .setPrettyPrinting()
                .disableHtmlEscaping()
                .create();
    }

    public String toJson(AnalysisReport report) {
        return gson.toJson(report);
    }

    public void write(AnalysisReport report, Path outputPath) throws IOException {
        if (outputPath == null) {
            throw new IOException("Output JSON path must not be null.");
        }
        if (Files.exists(outputPath) && Files.isDirectory(outputPath)) {
            throw new IOException("Output path is a directory, expected a file path: " + outputPath);
        }

        Path parentDirectory = outputPath.toAbsolutePath().getParent();
        if (parentDirectory != null && !Files.exists(parentDirectory)) {
            Files.createDirectories(parentDirectory);
        }

        try (Writer writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            gson.toJson(report, writer);
            writer.write(System.lineSeparator());
        }
    }
}
