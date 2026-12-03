package org.example.analyzer;

import org.example.model.AnalysisReport;
import org.example.model.ClassMetrics;
import org.example.testutil.TestJarBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.classfile.ClassFile;
import java.lang.constant.ClassDesc;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InheritanceDepthTest {

    private static final double EPS = 1e-9;

    @TempDir
    Path tempDir;

    @Test
    void calculatesDepthsForHierarchyAbstractEnumRecordAndExcludesInterfaces() throws Exception {
        Path jar = TestJarBuilder.compileSourcesToJar(tempDir, "hierarchy.jar", Map.of(
                "demo/MyInterface.java", """
                        package demo;
                        public interface MyInterface { void ping(); }
                        """,
                "demo/SubInterface.java", """
                        package demo;
                        public interface SubInterface extends MyInterface { void pong(); }
                        """,
                "demo/RootAbstract.java", """
                        package demo;
                        public abstract class RootAbstract implements SubInterface {}
                        """,
                "demo/MidClass.java", """
                        package demo;
                        public class MidClass extends RootAbstract {
                            public void ping() {}
                            public void pong() {}
                        }
                        """,
                "demo/LeafClass.java", """
                        package demo;
                        public class LeafClass extends MidClass {}
                        """,
                "demo/ExternalChild.java", """
                        package demo;
                        public class ExternalChild extends java.util.ArrayList<String> {}
                        """,
                "demo/PointRecord.java", """
                        package demo;
                        public record PointRecord(int x, int y) {}
                        """,
                "demo/StatusEnum.java", """
                        package demo;
                        public enum StatusEnum {
                            OK,
                            CUSTOM {
                                @Override
                                public String toString() { return "custom"; }
                            };
                        }
                        """
        ));

        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);
        Map<String, Integer> depths = report.classes().stream()
                .collect(Collectors.toMap(ClassMetrics::className, ClassMetrics::inheritanceDepth));

        // 7 classes: RootAbstract(0), MidClass(1), LeafClass(2), ExternalChild(0), PointRecord(0),
        // StatusEnum(0), StatusEnum$1(1)
        assertEquals(7, report.summary().analyzedClassCount());
        assertEquals(2, report.summary().interfaceCount());

        assertEquals(0, depths.get("demo.RootAbstract"));
        assertEquals(1, depths.get("demo.MidClass"));
        assertEquals(2, depths.get("demo.LeafClass"));
        assertEquals(0, depths.get("demo.ExternalChild"));
        assertEquals(0, depths.get("demo.PointRecord"));
        assertEquals(0, depths.get("demo.StatusEnum"));
        assertEquals(1, depths.get("demo.StatusEnum$1"));

        // Max = 2, Sum = 0 + 1 + 2 + 0 + 0 + 0 + 1 = 4, Avg = 4 / 7
        assertEquals(2, report.summary().maxInheritanceDepth());
        assertEquals(4.0 / 7.0, report.summary().averageInheritanceDepth(), EPS);
    }

    @Test
    void handlesCyclicSuperclassSafelyWithoutStackOverflow() throws Exception {
        byte[] classA = ClassFile.of().build(ClassDesc.of("cycle.A"), cb -> cb
                .withSuperclass(ClassDesc.of("cycle.B")));
        byte[] classB = ClassFile.of().build(ClassDesc.of("cycle.B"), cb -> cb
                .withSuperclass(ClassDesc.of("cycle.A")));

        Path jar = new TestJarBuilder()
                .addClassBytes("cycle/A", classA)
                .addClassBytes("cycle/B", classB)
                .writeTo(tempDir.resolve("cycle.jar"));

        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);
        assertEquals(2, report.summary().analyzedClassCount());
    }

    @Test
    void handlesEmptyJarWithoutNaN() throws Exception {
        Path emptyJar = new TestJarBuilder().writeTo(tempDir.resolve("empty.jar"));
        AnalysisReport report = new JarBytecodeAnalyzer().analyze(emptyJar);

        assertEquals(0, report.summary().analyzedClassCount());
        assertEquals(0, report.summary().interfaceCount());
        assertEquals(0, report.summary().maxInheritanceDepth());
        assertEquals(0.0, report.summary().averageInheritanceDepth(), EPS);
        assertEquals(0.0, report.summary().averageOverriddenMethods(), EPS);
        assertEquals(0.0, report.summary().averageFieldsPerClass(), EPS);
        assertEquals(0.0, report.summary().abc().score(), EPS);
    }
}
