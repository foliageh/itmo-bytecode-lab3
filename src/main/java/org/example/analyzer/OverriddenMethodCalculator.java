package org.example.analyzer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Counts how many methods declared in a class override a superclass method
 * or implement an interface method among ancestors present in the analyzed JAR.
 */
public class OverriddenMethodCalculator {

    public int countOverriddenMethods(
            ParsedTypeInfo targetClass,
            Map<String, ParsedTypeInfo> typesByInternalName
    ) {
        Set<MethodSignature> ancestorOverridableMethods =
                collectAncestorOverridableSignatures(targetClass, typesByInternalName);

        if (ancestorOverridableMethods.isEmpty()) {
            return 0;
        }

        int overriddenCount = 0;
        for (MethodInfo method : targetClass.declaredMethods()) {
            if (method.isOverrideCandidate() && ancestorOverridableMethods.contains(method.signature())) {
                overriddenCount++;
            }
        }
        return overriddenCount;
    }

    private Set<MethodSignature> collectAncestorOverridableSignatures(
            ParsedTypeInfo targetClass,
            Map<String, ParsedTypeInfo> typesByInternalName
    ) {
        Set<MethodSignature> overridableSignatures = new HashSet<>();
        Deque<String> interfaceQueue = new ArrayDeque<>(targetClass.interfaceInternalNames());

        String targetPackage = targetClass.packageInternalName();
        boolean samePackageChain = true;
        Set<String> visitedSuperclasses = new HashSet<>();
        visitedSuperclasses.add(targetClass.internalName());

        String currentSuperName = targetClass.superInternalName();
        while (currentSuperName != null && visitedSuperclasses.add(currentSuperName)) {
            ParsedTypeInfo superType = typesByInternalName.get(currentSuperName);
            if (superType == null) {
                break;
            }

            if (!targetPackage.equals(superType.packageInternalName())) {
                samePackageChain = false;
            }

            for (MethodInfo superMethod : superType.declaredMethods()) {
                if (superMethod.isOverridableFrom(samePackageChain)) {
                    overridableSignatures.add(superMethod.signature());
                }
            }

            interfaceQueue.addAll(superType.interfaceInternalNames());
            currentSuperName = superType.superInternalName();
        }

        Set<String> visitedInterfaces = new HashSet<>();
        while (!interfaceQueue.isEmpty()) {
            String interfaceName = interfaceQueue.poll();
            if (!visitedInterfaces.add(interfaceName)) {
                continue;
            }

            ParsedTypeInfo interfaceType = typesByInternalName.get(interfaceName);
            if (interfaceType == null) {
                continue;
            }

            for (MethodInfo interfaceMethod : interfaceType.declaredMethods()) {
                if (interfaceMethod.isOverridableFrom(true)) {
                    overridableSignatures.add(interfaceMethod.signature());
                }
            }

            interfaceQueue.addAll(interfaceType.interfaceInternalNames());
        }

        return overridableSignatures;
    }
}
