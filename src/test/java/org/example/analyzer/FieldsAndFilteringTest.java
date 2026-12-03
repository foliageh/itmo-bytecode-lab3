package org.example.analyzer;

import org.example.model.AnalysisReport;
import org.example.model.ClassMetrics;
import org.example.testutil.TestJarBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.classfile.ClassFile;
import java.lang.classfile.attribute.ModuleAttribute;
import java.lang.constant.ClassDesc;
import java.lang.constant.ModuleDesc;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FieldsAndFilteringTest {

    private static final double EPS = 1e-9;

    @TempDir
    Path tempDir;

    @Test
    void countsStaticInstanceAndCompilerGeneratedFieldsAndIgnoresInterfacesAnnotationsModuleAndPackageInfo()
            throws Exception {
        Path compiledJar = TestJarBuilder.compileSourcesToJar(tempDir, "compiled.jar", Map.of(
                "pkg/package-info.java", """
                        @Deprecated
                        package pkg;
                        """,
                "pkg/MyAnnotation.java", """
                        package pkg;
                        public @interface MyAnnotation {
                            int VALUE = 1;
                            String name() default "";
                        }
                        """,
                "pkg/MyInterface.java", """
                        package pkg;
                        public interface MyInterface {
                            int CONSTANT = 42;
                        }
                        """,
                "pkg/Outer.java", """
                        package pkg;
                        public class Outer {
                            private static final int STATIC_FIELD = 1;
                            private int instanceField;

                            public class Inner {
                                // Referencing outer instanceField forces javac to emit synthetic field this$0
                                private int x;
                                int readOuter() { return instanceField + x; }
                            }
                        }
                        """,
                "pkg/PairRecord.java", """
                        package pkg;
                        public record PairRecord(int left, String right) {}
                        """,
                "pkg/ColorEnum.java", """
                        package pkg;
                        public enum ColorEnum {
                            RED, GREEN;
                            // 2 enum constant fields + compiler-generated synthetic $VALUES => 3 fields
                        }
                        """
        ));

        // Repackage compiled jar adding a module-info.class and a META-INF/versions entry
        TestJarBuilder enriched = new TestJarBuilder();
        try (var jar = new java.util.jar.JarFile(compiledJar.toFile())) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (!entry.isDirectory()) {
                    enriched.addEntry(entry.getName(), jar.getInputStream(entry).readAllBytes());
                }
            }
        }

        byte[] moduleInfoBytes = ClassFile.of().buildModule(
                ModuleAttribute.of(ModuleDesc.of("demo.module"), mb -> {})
        );
        enriched.addEntry("module-info.class", moduleInfoBytes);

        byte[] mrDuplicate = ClassFile.of().build(ClassDesc.of("pkg.MultiReleaseOnly"), cb -> {});
        enriched.addEntry("META-INF/versions/21/pkg/MultiReleaseOnly.class", mrDuplicate);

        Path finalJar = enriched.writeTo(tempDir.resolve("filtered.jar"));
        AnalysisReport report = new JarBytecodeAnalyzer().analyze(finalJar);

        Map<String, Integer> fieldCounts = report.classes().stream()
                .collect(Collectors.toMap(ClassMetrics::className, ClassMetrics::fieldCount));

        // Analyzed classes: Outer(2), Outer$Inner(2), PairRecord(2), ColorEnum(3) => 4 classes
        // Interfaces (including @interface): MyInterface, MyAnnotation => 2 interfaces
        // Ignored: package-info, module-info, META-INF/versions/...
        assertEquals(4, report.summary().analyzedClassCount());
        assertEquals(2, report.summary().interfaceCount());

        assertFalse(fieldCounts.containsKey("pkg.package-info"));
        assertFalse(fieldCounts.containsKey("module-info"));
        assertFalse(fieldCounts.containsKey("pkg.MyInterface"));
        assertFalse(fieldCounts.containsKey("pkg.MyAnnotation"));
        assertFalse(fieldCounts.containsKey("pkg.MultiReleaseOnly"));

        assertEquals(2, fieldCounts.get("pkg.Outer"));
        assertEquals(2, fieldCounts.get("pkg.Outer$Inner"));
        assertEquals(2, fieldCounts.get("pkg.PairRecord"));
        assertEquals(3, fieldCounts.get("pkg.ColorEnum"));

        // Average fields = (2 + 2 + 2 + 3) / 4 = 2.25
        assertEquals(2.25, report.summary().averageFieldsPerClass(), EPS);
    }
}
