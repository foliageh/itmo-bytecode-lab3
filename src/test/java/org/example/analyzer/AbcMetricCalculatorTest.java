package org.example.analyzer;

import org.example.model.AbcMetrics;
import org.example.model.AnalysisReport;
import org.example.model.ClassMetrics;
import org.example.testutil.TestJarBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.classfile.ClassFile;
import java.lang.classfile.Label;
import java.lang.classfile.instruction.SwitchCase;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.DirectMethodHandleDesc;
import java.lang.constant.DynamicCallSiteDesc;
import java.lang.constant.MethodHandleDesc;
import java.lang.constant.MethodTypeDesc;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AbcMetricCalculatorTest {

    private static final double EPS = 1e-9;

    @TempDir
    Path tempDir;

    @Test
    void countsAllStoreVariantsAndExcludesIinc() throws Exception {
        byte[] classBytes = ClassFile.of().build(ClassDesc.of("test.StoreOnly"), cb -> cb
                .withMethodBody("stores", ConstantDescs.MTD_void, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, code -> {
                    // 5 normal/shorthand stores: ISTORE, LSTORE, FSTORE, DSTORE, ASTORE
                    code.iconst_1().istore(0);
                    code.lconst_1().lstore(1);
                    code.fconst_1().fstore(3);
                    code.dconst_1().dstore(4);
                    code.aconst_null().astore(6);
                    // Wide store (slot >= 256 emits ISTORE_W)
                    code.iconst_2().istore(300);
                    // IINC must NOT be counted as assignment
                    code.iinc(0, 1);
                    code.iinc(300, 1000); // wide IINC_W
                    code.return_();
                })
        );

        Path jar = new TestJarBuilder().addClassBytes("test/StoreOnly", classBytes).writeTo(tempDir.resolve("stores.jar"));
        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);

        assertEquals(1, report.classes().size());
        AbcMetrics abc = report.classes().getFirst().abc();
        assertEquals(6, abc.assignments());
        assertEquals(0, abc.branches());
        assertEquals(0, abc.conditions());
        assertEquals(6.0, abc.score(), EPS);
    }

    @Test
    void countsAllFiveInvokeInstructionsIncludingInvokeDynamic() throws Exception {
        ClassDesc runnableDesc = ClassDesc.of("java.lang.Runnable");
        ClassDesc stringDesc = ClassDesc.of("java.lang.String");
        ClassDesc objectDesc = ClassDesc.of("java.lang.Object");
        DirectMethodHandleDesc bootstrapHandle = MethodHandleDesc.ofMethod(
                DirectMethodHandleDesc.Kind.STATIC,
                ClassDesc.of("java.lang.invoke.LambdaMetafactory"),
                "metafactory",
                MethodTypeDesc.ofDescriptor(
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                                + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                                + "Ljava/lang/invoke/CallSite;"
                )
        );
        DynamicCallSiteDesc callSite = DynamicCallSiteDesc.of(
                bootstrapHandle,
                "run",
                MethodTypeDesc.of(runnableDesc)
        );

        byte[] classBytes = ClassFile.of().build(ClassDesc.of("test.InvokeAll"), cb -> cb
                .withMethodBody("calls", MethodTypeDesc.of(ConstantDescs.CD_void, runnableDesc), ClassFile.ACC_PUBLIC, code -> {
                    // 1. INVOKESPECIAL (new Object().<init>)
                    code.new_(objectDesc).dup().invokespecial(objectDesc, "<init>", ConstantDescs.MTD_void);
                    // 2. INVOKEVIRTUAL (Object.toString)
                    code.invokevirtual(objectDesc, "toString", MethodTypeDesc.of(stringDesc));
                    // 3. INVOKESTATIC (String.valueOf)
                    code.invokestatic(stringDesc, "valueOf", MethodTypeDesc.of(stringDesc, objectDesc));
                    code.pop();
                    // 4. INVOKEINTERFACE (Runnable.run)
                    code.aload(1).invokeinterface(runnableDesc, "run", ConstantDescs.MTD_void);
                    // 5. INVOKEDYNAMIC
                    code.invokedynamic(callSite).pop();
                    code.return_();
                })
        );

        Path jar = new TestJarBuilder().addClassBytes("test/InvokeAll", classBytes).writeTo(tempDir.resolve("invokes.jar"));
        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);

        AbcMetrics abc = report.classes().getFirst().abc();
        assertEquals(0, abc.assignments());
        assertEquals(5, abc.branches());
        assertEquals(0, abc.conditions());
        assertEquals(5.0, abc.score(), EPS);
    }

    @Test
    void countsConditionalBranchesAndSwitchesAsOneEachAndExcludesGoto() throws Exception {
        ClassDesc objectDesc = ClassDesc.of("java.lang.Object");
        MethodTypeDesc methodDesc = MethodTypeDesc.of(ConstantDescs.CD_void, ConstantDescs.CD_int, objectDesc);

        byte[] classBytes = ClassFile.of().build(ClassDesc.of("test.ConditionsOnly"), cb -> cb
                .withMethodBody("check", methodDesc, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, code -> {
                    Label afterIfEq = code.newLabel();
                    Label afterIfNull = code.newLabel();
                    Label afterIfNonNull = code.newLabel();
                    Label afterGoto = code.newLabel();
                    Label tableCase0 = code.newLabel();
                    Label tableCase1 = code.newLabel();
                    Label tableDefault = code.newLabel();
                    Label lookupCase10 = code.newLabel();
                    Label lookupCase100 = code.newLabel();
                    Label lookupDefault = code.newLabel();

                    // 1. IFEQ
                    code.iload(0).ifeq(afterIfEq);
                    code.labelBinding(afterIfEq);

                    // 2. IFNULL
                    code.aload(1).ifnull(afterIfNull);
                    code.labelBinding(afterIfNull);

                    // 3. IFNONNULL
                    code.aload(1).ifnonnull(afterIfNonNull);
                    code.labelBinding(afterIfNonNull);

                    // Unconditional GOTO must NOT be counted
                    code.goto_(afterGoto);
                    code.labelBinding(afterGoto);

                    // 4. TABLESWITCH (counts as 1 despite multiple cases)
                    code.iload(0).tableswitch(0, 1, tableDefault, List.of(
                            SwitchCase.of(0, tableCase0),
                            SwitchCase.of(1, tableCase1)
                    ));
                    code.labelBinding(tableCase0).goto_(tableDefault);
                    code.labelBinding(tableCase1).goto_(tableDefault);
                    code.labelBinding(tableDefault);

                    // 5. LOOKUPSWITCH (counts as 1 despite multiple cases)
                    code.iload(0).lookupswitch(lookupDefault, List.of(
                            SwitchCase.of(10, lookupCase10),
                            SwitchCase.of(100, lookupCase100)
                    ));
                    code.labelBinding(lookupCase10).goto_(lookupDefault);
                    code.labelBinding(lookupCase100).goto_(lookupDefault);
                    code.labelBinding(lookupDefault);

                    code.return_();
                })
        );

        Path jar = new TestJarBuilder().addClassBytes("test/ConditionsOnly", classBytes).writeTo(tempDir.resolve("conds.jar"));
        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);

        AbcMetrics abc = report.classes().getFirst().abc();
        assertEquals(0, abc.assignments());
        assertEquals(0, abc.branches());
        assertEquals(5, abc.conditions());
        assertEquals(5.0, abc.score(), EPS);
    }

    @Test
    void includesConstructorsAndStaticInitializersAndAggregatesProjectAbc() throws Exception {
        ClassDesc objectDesc = ClassDesc.of("java.lang.Object");

        byte[] classA = ClassFile.of().build(ClassDesc.of("test.ClassA"), cb -> cb
                .withFlags(ClassFile.ACC_PUBLIC | ClassFile.ACC_ABSTRACT)
                // Constructor: 1 INVOKESPECIAL + 1 ISTORE
                .withMethodBody("<init>", ConstantDescs.MTD_void, ClassFile.ACC_PUBLIC, code -> {
                    code.aload(0).invokespecial(objectDesc, "<init>", ConstantDescs.MTD_void);
                    code.iconst_1().istore(1);
                    code.return_();
                })
                // Static initializer: 1 ISTORE + 1 IFEQ
                .withMethodBody("<clinit>", ConstantDescs.MTD_void, ClassFile.ACC_STATIC, code -> {
                    Label end = code.newLabel();
                    code.iconst_0().istore(0);
                    code.iload(0).ifeq(end);
                    code.labelBinding(end);
                    code.return_();
                })
                // Abstract method (no bytecode) -> ignored cleanly
                .withMethod("noBody", ConstantDescs.MTD_void, ClassFile.ACC_PUBLIC | ClassFile.ACC_ABSTRACT, mb -> {})
        );

        byte[] classB = ClassFile.of().build(ClassDesc.of("test.ClassB"), cb -> cb
                .withMethodBody("work", ConstantDescs.MTD_void, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, code -> {
                    // 1 ISTORE, 3 INVOKESTATIC, 2 IFEQ
                    Label l1 = code.newLabel();
                    Label l2 = code.newLabel();
                    code.iconst_1().istore(0);
                    code.invokestatic(ClassDesc.of("java.lang.System"), "gc", ConstantDescs.MTD_void);
                    code.invokestatic(ClassDesc.of("java.lang.System"), "gc", ConstantDescs.MTD_void);
                    code.invokestatic(ClassDesc.of("java.lang.System"), "gc", ConstantDescs.MTD_void);
                    code.iload(0).ifeq(l1);
                    code.labelBinding(l1);
                    code.iload(0).ifeq(l2);
                    code.labelBinding(l2);
                    code.return_();
                })
        );

        Path jar = new TestJarBuilder()
                .addClassBytes("test/ClassA", classA)
                .addClassBytes("test/ClassB", classB)
                .writeTo(tempDir.resolve("project-abc.jar"));

        AnalysisReport report = new JarBytecodeAnalyzer().analyze(jar);

        ClassMetrics metricsA = report.classes().stream()
                .filter(c -> c.className().equals("test.ClassA")).findFirst().orElseThrow();
        ClassMetrics metricsB = report.classes().stream()
                .filter(c -> c.className().equals("test.ClassB")).findFirst().orElseThrow();

        // ClassA: A=2, B=1, C=1 -> sqrt(6)
        assertEquals(2, metricsA.abc().assignments());
        assertEquals(1, metricsA.abc().branches());
        assertEquals(1, metricsA.abc().conditions());
        assertEquals(Math.sqrt(6.0), metricsA.abc().score(), EPS);

        // ClassB: A=1, B=3, C=2 -> sqrt(14)
        assertEquals(1, metricsB.abc().assignments());
        assertEquals(3, metricsB.abc().branches());
        assertEquals(2, metricsB.abc().conditions());
        assertEquals(Math.sqrt(14.0), metricsB.abc().score(), EPS);

        // Project: A=3, B=4, C=3 -> sqrt(9 + 16 + 9) = sqrt(34)
        AbcMetrics projectAbc = report.summary().abc();
        assertEquals(3, projectAbc.assignments());
        assertEquals(4, projectAbc.branches());
        assertEquals(3, projectAbc.conditions());
        assertEquals(Math.sqrt(34.0), projectAbc.score(), EPS);
    }
}
