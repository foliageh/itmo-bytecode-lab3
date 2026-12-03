package org.example.testutil;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

/**
 * Helper utility for creating temporary JAR archives in unit and integration tests
 * from either raw class bytes or dynamically compiled Java sources.
 */
public final class TestJarBuilder {

    private final Map<String, byte[]> entries = new LinkedHashMap<>();

    public TestJarBuilder addEntry(String entryName, byte[] content) {
        entries.put(entryName, content);
        return this;
    }

    public TestJarBuilder addClassBytes(String internalClassName, byte[] classBytes) {
        return addEntry(internalClassName + ".class", classBytes);
    }

    public Path writeTo(Path jarPath) throws IOException {
        try (JarOutputStream jarOut = new JarOutputStream(Files.newOutputStream(jarPath))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                jarOut.putNextEntry(new JarEntry(entry.getKey()));
                jarOut.write(entry.getValue());
                jarOut.closeEntry();
            }
        }
        return jarPath;
    }

    /**
     * Compiles the given Java sources (map of relative path like {@code "p/A.java"} to source text)
     * using the system {@link JavaCompiler} and packages all resulting {@code .class} files into a JAR.
     */
    public static Path compileSourcesToJar(Path tempDir, String jarName, Map<String, String> sources)
            throws IOException {
        Path sourceRoot = Files.createTempDirectory(tempDir, "src-");
        Path classesRoot = Files.createTempDirectory(tempDir, "classes-");

        List<Path> sourceFiles = new ArrayList<>();
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            Path filePath = sourceRoot.resolve(entry.getKey());
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }
            Files.writeString(filePath, entry.getValue(), StandardCharsets.UTF_8);
            sourceFiles.add(filePath);
        }

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("System JavaCompiler is unavailable (JDK required).");
        }

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> compilationUnits =
                    fileManager.getJavaFileObjectsFromPaths(sourceFiles);
            List<String> options = List.of("-d", classesRoot.toString(), "-Xlint:none");
            Boolean success = compiler.getTask(null, fileManager, diagnostics, options, null, compilationUnits).call();
            if (!Boolean.TRUE.equals(success)) {
                StringBuilder errors = new StringBuilder("Failed to compile test sources:\n");
                for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
                    errors.append(diagnostic).append('\n');
                }
                throw new IllegalStateException(errors.toString());
            }
        }

        TestJarBuilder builder = new TestJarBuilder();
        try (Stream<Path> walk = Files.walk(classesRoot)) {
            for (Path classFile : walk.filter(Files::isRegularFile).toList()) {
                String entryName = classesRoot.relativize(classFile).toString().replace('\\', '/');
                builder.addEntry(entryName, Files.readAllBytes(classFile));
            }
        }

        return builder.writeTo(tempDir.resolve(jarName));
    }
}
