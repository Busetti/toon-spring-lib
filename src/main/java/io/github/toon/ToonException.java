package io.github.toon;

public class ToonException extends RuntimeException {
    public ToonException(String message) {
        super(message);
    }

    public ToonException(String message, Throwable cause) {
        super(message, cause);
    }
}
