package org.example.model;

/**
 * Collected bytecode metrics for a single analyzed class.
 */
public record ClassMetrics(
        String className,
        String superClassName,
        int inheritanceDepth,
        int overriddenMethodsCount,
        int fieldCount,
        AbcMetrics abc
) {
}
