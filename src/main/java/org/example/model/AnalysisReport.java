package org.example.model;

import java.util.List;

/**
 * Complete static bytecode analysis report for a JAR file.
 */
public record AnalysisReport(
        String jarFile,
        ProjectMetrics summary,
        List<ClassMetrics> classes
) {
}
