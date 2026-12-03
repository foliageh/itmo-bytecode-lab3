package org.example.analyzer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Computes inheritance depths for non-interface classes within the analyzed JAR.
 *
 * <p>A class whose direct superclass is absent from the JAR (for example {@code java.lang.Object},
 * {@code java.lang.Enum}, {@code java.lang.Record}, or an external library class) is treated
 * as a root with depth {@code 0}.
 */
public class InheritanceDepthCalculator {

    public Map<String, Integer> calculateDepths(Map<String, ParsedTypeInfo> classesByInternalName) {
        Map<String, Integer> computedDepths = new HashMap<>();
        Set<String> visiting = new HashSet<>();

        for (ParsedTypeInfo typeInfo : classesByInternalName.values()) {
            if (!typeInfo.isInterface()) {
                resolveDepth(typeInfo.internalName(), classesByInternalName, computedDepths, visiting);
            }
        }

        return computedDepths;
    }

    private int resolveDepth(
            String internalName,
            Map<String, ParsedTypeInfo> typesByInternalName,
            Map<String, Integer> computedDepths,
            Set<String> visiting
    ) {
        Integer cached = computedDepths.get(internalName);
        if (cached != null) {
            return cached;
        }

        ParsedTypeInfo currentType = typesByInternalName.get(internalName);
        if (currentType == null || currentType.isInterface()) {
            return 0;
        }

        String superInternalName = currentType.superInternalName();
        ParsedTypeInfo superType = superInternalName == null ? null : typesByInternalName.get(superInternalName);

        int depth;
        if (superType == null || superType.isInterface() || !visiting.add(internalName)) {
            depth = 0;
        } else {
            try {
                if (visiting.contains(superInternalName)) {
                    depth = 0;
                } else {
                    depth = 1 + resolveDepth(superInternalName, typesByInternalName, computedDepths, visiting);
                }
            } finally {
                visiting.remove(internalName);
            }
        }

        computedDepths.put(internalName, depth);
        return depth;
    }
}
