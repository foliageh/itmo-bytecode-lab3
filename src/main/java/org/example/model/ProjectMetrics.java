package org.example.model;

/**
 * Aggregated bytecode metrics across all analyzed classes of a JAR archive.
 */
public record ProjectMetrics(
        int analyzedClassCount,
        int interfaceCount,
        int maxInheritanceDepth,
        double averageInheritanceDepth,
        AbcMetrics abc,
        double averageOverriddenMethods,
        double averageFieldsPerClass
) {
}
