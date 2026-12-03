package org.example.report;

import org.example.model.AbcMetrics;
import org.example.model.AnalysisReport;
import org.example.model.ClassMetrics;
import org.example.model.ProjectMetrics;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Formats and prints a human-readable analysis report to a console {@link PrintStream}.
 */
public class ConsoleReportPrinter {

    private static final int INLINE_ALL_CLASSES_THRESHOLD = 25;
    private static final int TOP_CLASSES_PREVIEW_LIMIT = 10;

    public void print(AnalysisReport report, Path outputJsonPath, boolean showAllClasses, PrintStream out) {
        ProjectMetrics summary = report.summary();
        AbcMetrics projectAbc = summary.abc();

        out.println("============================================================");
        out.printf(Locale.ROOT, "JAR Bytecode Analysis Report: %s%n", report.jarFile());
        out.println("============================================================");
        out.printf(Locale.ROOT, "Analyzed classes            : %d%n", summary.analyzedClassCount());
        out.printf(Locale.ROOT, "Indexed interfaces          : %d%n", summary.interfaceCount());
        out.println("------------------------------------------------------------");
        out.printf(Locale.ROOT, "Max inheritance depth       : %d%n", summary.maxInheritanceDepth());
        out.printf(Locale.ROOT, "Average inheritance depth   : %.4f%n", summary.averageInheritanceDepth());
        out.printf(Locale.ROOT, "Average overridden methods  : %.4f%n", summary.averageOverriddenMethods());
        out.printf(Locale.ROOT, "Average fields per class    : %.4f%n", summary.averageFieldsPerClass());
        out.printf(Locale.ROOT, "Project ABC                 : %.4f (A=%d, B=%d, C=%d)%n",
                projectAbc.score(),
                projectAbc.assignments(),
                projectAbc.branches(),
                projectAbc.conditions());
        out.println("------------------------------------------------------------");

        List<ClassMetrics> classes = report.classes();
        if (classes.isEmpty()) {
            out.println("No classes found in the JAR archive.");
        } else if (showAllClasses || classes.size() <= INLINE_ALL_CLASSES_THRESHOLD) {
            out.printf(Locale.ROOT, "Per-class metrics (%d classes):%n", classes.size());
            printClassTable(classes, out);
        } else {
            List<ClassMetrics> topByAbc = classes.stream()
                    .sorted(Comparator.comparingDouble((ClassMetrics c) -> c.abc().score()).reversed()
                            .thenComparing(ClassMetrics::className))
                    .limit(TOP_CLASSES_PREVIEW_LIMIT)
                    .toList();
            out.printf(Locale.ROOT,
                    "Top %d classes by ABC score (out of %d; use --all-classes to print all):%n",
                    topByAbc.size(),
                    classes.size());
            printClassTable(topByAbc, out);
        }

        out.println("------------------------------------------------------------");
        out.printf(Locale.ROOT, "JSON report saved to: %s%n", outputJsonPath.toAbsolutePath().normalize());
    }

    private void printClassTable(List<ClassMetrics> classes, PrintStream out) {
        int nameWidth = classes.stream()
                .mapToInt(c -> c.className().length())
                .max()
                .orElse(10);
        nameWidth = Math.max(nameWidth, "Class".length());

        String headerFormat = "%-" + nameWidth + "s | %5s | %9s | %6s | %6s | %6s | %6s | %10s%n";
        String rowFormat = "%-" + nameWidth + "s | %5d | %9d | %6d | %6d | %6d | %6d | %10.4f%n";

        out.printf(Locale.ROOT, headerFormat,
                "Class", "Depth", "Overrides", "Fields", "A", "B", "C", "ABC");
        for (ClassMetrics metrics : classes) {
            AbcMetrics abc = metrics.abc();
            out.printf(Locale.ROOT, rowFormat,
                    metrics.className(),
                    metrics.inheritanceDepth(),
                    metrics.overriddenMethodsCount(),
                    metrics.fieldCount(),
                    abc.assignments(),
                    abc.branches(),
                    abc.conditions(),
                    abc.score());
        }
    }
}
