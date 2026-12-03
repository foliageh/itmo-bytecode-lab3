package org.example.analyzer;

/**
 * Override-equivalent JVM method signature consisting of the method name
 * and its parameter descriptor (without the return type, per JLS 8.4.2).
 */
public record MethodSignature(String name, String parameterDescriptor) {

    public static MethodSignature from(String name, String fullMethodDescriptor) {
        int closingParenIndex = fullMethodDescriptor.indexOf(')');
        if (closingParenIndex < 0) {
            throw new IllegalArgumentException("Invalid JVM method descriptor: " + fullMethodDescriptor);
        }
        String parameterDescriptor = fullMethodDescriptor.substring(0, closingParenIndex + 1);
        return new MethodSignature(name, parameterDescriptor);
    }
}
