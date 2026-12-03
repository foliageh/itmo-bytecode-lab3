package org.example.analyzer;

import org.example.model.AnalysisReport;
import org.example.model.ClassMetrics;
import org.example.testutil.TestJarBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OverriddenMethodsTest {

    private static final double EPS = 1e-9;

    @TempDir
    Path tempDir;

    @Test
    void countsOverridesAndInterfaceImplementationsWhileExcludingOverloadsStaticPrivateAndBridge() throws Exception {
        Path jar = TestJarBuilder.compileSourcesToJar(tempDir, "overrides.jar", Map.of(
                "pkg1/GrandInterface.java", """
                        package pkg1;
                        public interface GrandInterface {
                            void fromGrandInterface();
                        }
                        """,
                "pkg1/DirectInterface.java", """
                        package pkg1;
                        public interface DirectInterface extends GrandInterface {
                            void fromDirectInterface();
                            default void defaultMethod() {}
                            static void staticInterfaceMethod() {}
                        }
                        """,
                "pkg1/Base.java", """
                        package pkg1;
                        public abstract class Base implements DirectInterface {
                            public Base() {}
                            public Object covariant() { return null; }
                            protected void protectedMethod() {}
                            void packagePrivateMethod() {}
                            private void privateMethod() {}
                            public static void staticMethod() {}
                            public void overloaded(int a) {}
                            @Override
                            public String toString() { return "Base"; } // external Object -> NOT counted
                        }
                        """,
                "pkg1/SamePkgChild.java", """
                        package pkg1;
                        public class SamePkgChild extends Base {
                            public SamePkgChild() {}
                            @Override
                            public String covariant() { return "covariant"; } // 1 (bridge excluded!)
                            @Override
                            protected void protectedMethod() {} // 2
                            @Override
                            void packagePrivateMethod() {} // 3 (same package)
                            @Override
                            public void fromDirectInterface() {} // 4 (interface via Base)
                            @Override
                            public void fromGrandInterface() {} // 5 (transitive superinterface)
                            @Override
                            public void defaultMethod() {} // 6 (default method override)

                            // Must NOT be counted:
                            private void privateMethod() {}
                            public static void staticMethod() {}
                            public static void staticInterfaceMethod() {}
                            public void overloaded(String s) {} // overload, not override
                            @Override
                            public int hashCode() { return 42; } // external Object
                        }
                        """,
                "pkg2/OtherPkgChild.java", """
                        package pkg2;
                        import pkg1.Base;
                        public class OtherPkgChild extends Base {
                            @Override
                            protected void protectedMethod() {} // 1
                            @Override
                            public void fromDirectInterface() {} // 2
                            @Override
                            public void fromGrandInterface() {} // 3

                            // Must NOT be counted (package-private in pkg1 is not accessible from pkg2):
                            void packagePrivateMethod() {}
                        }
                        """,
                "pkg1/SandwichGrandChild.java", """
                        package pkg1;
                        import pkg2.OtherPkgChild;
                        public class SandwichGrandChild extends OtherPkgChild {
                            // OtherPkgChild is in pkg2 so Base's package-private method is not inherited through it
                            void packagePrivateMethod() {}
                            @Override
                            protected void protectedMethod() {} // 1
                        }
                        """
        ));

        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);
        Map<String, Integer> overrides = report.classes().stream()
                .collect(Collectors.toMap(ClassMetrics::className, ClassMetrics::overriddenMethodsCount));

        assertEquals(4, report.summary().analyzedClassCount());
        assertEquals(2, report.summary().interfaceCount());

        assertEquals(0, overrides.get("pkg1.Base"));
        assertEquals(6, overrides.get("pkg1.SamePkgChild"));
        assertEquals(3, overrides.get("pkg2.OtherPkgChild"));
        assertEquals(1, overrides.get("pkg1.SandwichGrandChild"));

        // Average = (0 + 6 + 3 + 1) / 4 = 2.5
        assertEquals(2.5, report.summary().averageOverriddenMethods(), EPS);
    }

    @Test
    void countsMethodOverridingBothSuperclassAndInterfaceOnlyOnce() throws Exception {
        Path jar = TestJarBuilder.compileSourcesToJar(tempDir, "diamond.jar", Map.of(
                "d/I1.java", "package d; public interface I1 { void run(); }",
                "d/I2.java", "package d; public interface I2 { void run(); }",
                "d/Parent.java", "package d; public class Parent { public void run() {} }",
                "d/Child.java", "package d; public class Child extends Parent implements I1, I2 { @Override public void run() {} }"
        ));

        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);
        Map<String, Integer> overrides = report.classes().stream()
                .collect(Collectors.toMap(ClassMetrics::className, ClassMetrics::overriddenMethodsCount));

        assertEquals(0, overrides.get("d.Parent"));
        assertEquals(1, overrides.get("d.Child"));
        assertEquals(0.5, report.summary().averageOverriddenMethods(), EPS);
    }
}
