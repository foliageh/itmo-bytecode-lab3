package org.example.analyzer;

/**
 * Thrown when an input JAR or its contained class files cannot be read or parsed.
 */
public class AnalysisException extends Exception {

    public AnalysisException(String message) {
        super(message);
    }

    public AnalysisException(String message, Throwable cause) {
        super(message, cause);
    }
}
