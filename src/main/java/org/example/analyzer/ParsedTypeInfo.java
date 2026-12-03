package org.example.analyzer;

import org.example.model.AbcMetrics;

import java.util.List;

/**
 * Intermediate representation of a parsed JVM class or interface extracted from bytecode.
 */
public record ParsedTypeInfo(
        String internalName,
        String superInternalName,
        List<String> interfaceInternalNames,
        boolean isInterface,
        int fieldCount,
        List<MethodInfo> declaredMethods,
        AbcMetrics abcMetrics
) {

    public String binaryClassName() {
        return toBinaryName(internalName);
    }

    public String superBinaryClassName() {
        return superInternalName == null ? null : toBinaryName(superInternalName);
    }

    public String packageInternalName() {
        int lastSlashIndex = internalName.lastIndexOf('/');
        return lastSlashIndex < 0 ? "" : internalName.substring(0, lastSlashIndex);
    }

    public static String toBinaryName(String internalName) {
        return internalName.replace('/', '.');
    }
}
