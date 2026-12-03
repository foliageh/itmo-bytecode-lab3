package org.example.analyzer;

import org.example.model.AbcMetrics;

import java.lang.classfile.AccessFlags;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.reflect.AccessFlag;
import java.util.List;
import java.util.Optional;

/**
 * Parses raw {@code .class} file bytes into {@link ParsedTypeInfo} using {@link java.lang.classfile.ClassFile}.
 */
public class BytecodeClassParser {

    private final ClassFile classFile;
    private final AbcMetricCalculator abcMetricCalculator;

    public BytecodeClassParser() {
        this(new AbcMetricCalculator());
    }

    public BytecodeClassParser(AbcMetricCalculator abcMetricCalculator) {
        this.classFile = ClassFile.of(
                ClassFile.DebugElementsOption.DROP_DEBUG,
                ClassFile.LineNumbersOption.DROP_LINE_NUMBERS
        );
        this.abcMetricCalculator = abcMetricCalculator;
    }

    /**
     * Parses a class file. Returns {@link Optional#empty()} for ignored descriptors
     * ({@code module-info} and {@code package-info}).
     */
    public Optional<ParsedTypeInfo> parse(byte[] classBytes, String sourceName) throws AnalysisException {
        ClassModel classModel;
        try {
            classModel = classFile.parse(classBytes);
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            throw new AnalysisException("Failed to parse class bytecode in entry: " + sourceName, e);
        }

        String internalName = classModel.thisClass().asInternalName();
        if (isIgnoredType(classModel, internalName)) {
            return Optional.empty();
        }

        boolean isInterface = classModel.flags().has(AccessFlag.INTERFACE);
        String superInternalName = classModel.superclass()
                .map(ClassEntry::asInternalName)
                .orElse(null);

        List<String> interfaceInternalNames = classModel.interfaces().stream()
                .map(ClassEntry::asInternalName)
                .toList();

        int fieldCount = classModel.fields().size();

        List<MethodInfo> declaredMethods = classModel.methods().stream()
                .map(BytecodeClassParser::toMethodInfo)
                .toList();

        AbcMetrics abcMetrics = isInterface
                ? AbcMetrics.ZERO
                : abcMetricCalculator.calculateForClass(classModel);

        return Optional.of(new ParsedTypeInfo(
                internalName,
                superInternalName,
                interfaceInternalNames,
                isInterface,
                fieldCount,
                declaredMethods,
                abcMetrics
        ));
    }

    private static boolean isIgnoredType(ClassModel classModel, String internalName) {
        if (classModel.isModuleInfo()) {
            return true;
        }
        return "module-info".equals(internalName)
                || internalName.endsWith("/module-info")
                || "package-info".equals(internalName)
                || internalName.endsWith("/package-info");
    }

    private static MethodInfo toMethodInfo(MethodModel method) {
        AccessFlags flags = method.flags();
        MethodSignature signature = MethodSignature.from(
                method.methodName().stringValue(),
                method.methodType().stringValue()
        );
        return new MethodInfo(
                signature,
                flags.has(AccessFlag.STATIC),
                flags.has(AccessFlag.PRIVATE),
                flags.has(AccessFlag.PROTECTED),
                flags.has(AccessFlag.PUBLIC),
                flags.has(AccessFlag.FINAL),
                flags.has(AccessFlag.SYNTHETIC),
                flags.has(AccessFlag.BRIDGE)
        );
    }
}
