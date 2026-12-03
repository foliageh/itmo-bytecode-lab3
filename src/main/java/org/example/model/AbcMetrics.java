package org.example.model;

/**
 * ABC complexity metric components and resulting magnitude:
 * {@code score = sqrt(assignments^2 + branches^2 + conditions^2)}.
 */
public record AbcMetrics(
        long assignments,
        long branches,
        long conditions,
        double score
) {
    public static final AbcMetrics ZERO = new AbcMetrics(0L, 0L, 0L, 0.0);

    public static AbcMetrics of(long assignments, long branches, long conditions) {
        double a = assignments;
        double b = branches;
        double c = conditions;
        double score = Math.sqrt(a * a + b * b + c * c);
        return new AbcMetrics(assignments, branches, conditions, score);
    }

    public AbcMetrics plus(AbcMetrics other) {
        return AbcMetrics.of(
                this.assignments + other.assignments,
                this.branches + other.branches,
                this.conditions + other.conditions
        );
    }
}
