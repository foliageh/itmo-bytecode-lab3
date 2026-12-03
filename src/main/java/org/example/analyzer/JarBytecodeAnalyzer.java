package org.example.analyzer;

import org.example.model.AbcMetrics;
import org.example.model.AnalysisReport;
import org.example.model.ClassMetrics;
import org.example.model.ProjectMetrics;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.ZipException;

/**
 * Coordinates static bytecode analysis of all class files contained in a JAR archive.
 */
public class JarBytecodeAnalyzer {

    private final BytecodeClassParser classParser;
    private final InheritanceDepthCalculator inheritanceDepthCalculator;
    private final OverriddenMethodCalculator overriddenMethodCalculator;

    public JarBytecodeAnalyzer() {
        this(
                new BytecodeClassParser(),
                new InheritanceDepthCalculator(),
                new OverriddenMethodCalculator()
        );
    }

    public JarBytecodeAnalyzer(
            BytecodeClassParser classParser,
            InheritanceDepthCalculator inheritanceDepthCalculator,
            OverriddenMethodCalculator overriddenMethodCalculator
    ) {
        this.classParser = classParser;
        this.inheritanceDepthCalculator = inheritanceDepthCalculator;
        this.overriddenMethodCalculator = overriddenMethodCalculator;
    }

    public AnalysisReport analyze(Path jarPath) throws AnalysisException {
        validateInputPath(jarPath);

        Map<String, ParsedTypeInfo> typesByInternalName = readTypesFromJar(jarPath);
        Map<String, Integer> inheritanceDepths = inheritanceDepthCalculator.calculateDepths(typesByInternalName);

        List<ClassMetrics> classMetricsList = new ArrayList<>();
        int interfaceCount = 0;

        for (ParsedTypeInfo typeInfo : typesByInternalName.values()) {
            if (typeInfo.isInterface()) {
                interfaceCount++;
                continue;
            }

            int depth = inheritanceDepths.getOrDefault(typeInfo.internalName(), 0);
            int overriddenCount = overriddenMethodCalculator.countOverriddenMethods(typeInfo, typesByInternalName);

            classMetricsList.add(new ClassMetrics(
                    typeInfo.binaryClassName(),
                    typeInfo.superBinaryClassName(),
                    depth,
                    overriddenCount,
                    typeInfo.fieldCount(),
                    typeInfo.abcMetrics()
            ));
        }

        classMetricsList.sort(Comparator.comparing(ClassMetrics::className));
        ProjectMetrics summary = aggregateProjectMetrics(classMetricsList, interfaceCount);

        return new AnalysisReport(
                jarPath.getFileName().toString(),
                summary,
                List.copyOf(classMetricsList)
        );
    }

    private void validateInputPath(Path jarPath) throws AnalysisException {
        if (jarPath == null) {
            throw new AnalysisException("Input JAR path must not be null.");
        }
        if (!Files.exists(jarPath)) {
            throw new AnalysisException("Input JAR file does not exist: " + jarPath);
        }
        if (Files.isDirectory(jarPath)) {
            throw new AnalysisException("Input path is a directory, expected a JAR file: " + jarPath);
        }
        if (!Files.isReadable(jarPath)) {
            throw new AnalysisException("Input JAR file is not readable: " + jarPath);
        }
    }

    private Map<String, ParsedTypeInfo> readTypesFromJar(Path jarPath) throws AnalysisException {
        Map<String, ParsedTypeInfo> typesByInternalName = new LinkedHashMap<>();

        try (JarFile jarFile = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || isSkippedEntry(entry.getName())) {
                    continue;
                }

                byte[] classBytes;
                try (InputStream inputStream = jarFile.getInputStream(entry)) {
                    classBytes = inputStream.readAllBytes();
                } catch (IOException e) {
                    throw new AnalysisException("Failed to read JAR entry: " + entry.getName(), e);
                }

                Optional<ParsedTypeInfo> parsedType = classParser.parse(classBytes, entry.getName());
                parsedType.ifPresent(type -> typesByInternalName.putIfAbsent(type.internalName(), type));
            }
        } catch (ZipException e) {
            throw new AnalysisException("Invalid or corrupted JAR archive: " + jarPath, e);
        } catch (IOException e) {
            throw new AnalysisException("Failed to open JAR archive: " + jarPath, e);
        }

        return typesByInternalName;
    }

    private static boolean isSkippedEntry(String entryName) {
        if (!entryName.endsWith(".class")) {
            return true;
        }
        if (entryName.startsWith("META-INF/")) {
            return true;
        }
        String simpleFileName = entryName.substring(entryName.lastIndexOf('/') + 1);
        return "module-info.class".equals(simpleFileName) || "package-info.class".equals(simpleFileName);
    }

    private static ProjectMetrics aggregateProjectMetrics(List<ClassMetrics> classes, int interfaceCount) {
        int classCount = classes.size();
        if (classCount == 0) {
            return new ProjectMetrics(0, interfaceCount, 0, 0.0, AbcMetrics.ZERO, 0.0, 0.0);
        }

        int maxDepth = 0;
        long totalDepth = 0;
        long totalOverridden = 0;
        long totalFields = 0;
        long totalAssignments = 0;
        long totalBranches = 0;
        long totalConditions = 0;

        for (ClassMetrics classMetrics : classes) {
            maxDepth = Math.max(maxDepth, classMetrics.inheritanceDepth());
            totalDepth += classMetrics.inheritanceDepth();
            totalOverridden += classMetrics.overriddenMethodsCount();
            totalFields += classMetrics.fieldCount();

            AbcMetrics abc = classMetrics.abc();
            totalAssignments += abc.assignments();
            totalBranches += abc.branches();
            totalConditions += abc.conditions();
        }

        return new ProjectMetrics(
                classCount,
                interfaceCount,
                maxDepth,
                (double) totalDepth / classCount,
                AbcMetrics.of(totalAssignments, totalBranches, totalConditions),
                (double) totalOverridden / classCount,
                (double) totalFields / classCount
        );
    }
}
