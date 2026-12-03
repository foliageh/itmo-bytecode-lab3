package org.example.analyzer;

/**
 * Metadata about a method declared in a class or interface, used for override detection.
 */
public record MethodInfo(
        MethodSignature signature,
        boolean isStatic,
        boolean isPrivate,
        boolean isProtected,
        boolean isPublic,
        boolean isFinal,
        boolean isSynthetic,
        boolean isBridge
) {

    public boolean isConstructorOrStaticInitializer() {
        String methodName = signature.name();
        return "<init>".equals(methodName) || "<clinit>".equals(methodName);
    }

    /**
     * Returns true if this method is eligible to be counted as an overriding or implementing method.
     * Constructors, static initializers, static, private, synthetic, and bridge methods are excluded.
     */
    public boolean isOverrideCandidate() {
        return !isConstructorOrStaticInitializer()
                && !isStatic
                && !isPrivate
                && !isSynthetic
                && !isBridge;
    }

    /**
     * Returns true if this ancestor method can be overridden or implemented by a subclass.
     *
     * @param samePackageChain true when every class between the subclass and this ancestor
     *                         belongs to the same package (required for package-private overrides)
     */
    public boolean isOverridableFrom(boolean samePackageChain) {
        if (!isOverrideCandidate() || isFinal) {
            return false;
        }
        return isPublic || isProtected || samePackageChain;
    }
}
