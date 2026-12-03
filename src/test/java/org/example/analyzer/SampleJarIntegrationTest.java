package org.example.analyzer;

import org.example.model.AbcMetrics;
import org.example.model.AnalysisReport;
import org.example.model.ClassMetrics;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleJarIntegrationTest {

    private static final double EPS = 1e-9;

    @Test
    void analyzesSampleJarWithExactExpectedMetrics() throws Exception {
        Path sampleJar = Path.of("src/main/resources/sample.jar");
        AnalysisReport report = new JarBytecodeAnalyzer().analyze(sampleJar);

        assertEquals("sample.jar", report.jarFile());
        assertEquals(8, report.summary().analyzedClassCount());
        assertEquals(2, report.summary().interfaceCount());

        assertEquals(1, report.summary().maxInheritanceDepth());
        assertEquals(0.625, report.summary().averageInheritanceDepth(), EPS);
        assertEquals(0.75, report.summary().averageOverriddenMethods(), EPS);
        assertEquals(0.875, report.summary().averageFieldsPerClass(), EPS);

        AbcMetrics projectAbc = report.summary().abc();
        assertEquals(6, projectAbc.assignments());
        assertEquals(35, projectAbc.branches());
        assertEquals(7, projectAbc.conditions());
        assertEquals(Math.sqrt(6 * 6 + 35 * 35 + 7 * 7), projectAbc.score(), EPS);

        Map<String, ClassMetrics> byName = report.classes().stream()
                .collect(Collectors.toMap(ClassMetrics::className, c -> c));

        ClassMetrics akt = byName.get("AKt");
        assertEquals(0, akt.inheritanceDepth());
        assertEquals(0, akt.overriddenMethodsCount());
        assertEquals(0, akt.fieldCount());
        assertEquals(6, akt.abc().assignments());
        assertEquals(20, akt.abc().branches());
        assertEquals(7, akt.abc().conditions());

        ClassMetrics point = byName.get("Point");
        assertEquals(1, point.inheritanceDepth());
        assertEquals(1, point.overriddenMethodsCount());
        assertEquals(1, point.fieldCount());
        assertEquals(1, point.abc().branches());
    }

    @Test
    void analyzesFescarJarSuccessfully() throws Exception {
        Path fescarJar = Path.of("src/main/resources/fescar.jar");
        AnalysisReport report = new JarBytecodeAnalyzer().analyze(fescarJar);

        assertEquals("fescar.jar", report.jarFile());
        assertEquals(275, report.summary().analyzedClassCount());
        assertEquals(55, report.summary().interfaceCount());
        assertTrue(report.summary().maxInheritanceDepth() >= 1);
        assertTrue(report.summary().abc().score() > 0.0);
        assertEquals(275, report.classes().size());
    }
}
