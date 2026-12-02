package dev.biome.gdx;

/** An expected, machine-readable protocol error. */
public final class ToolException extends RuntimeException {
    public final String code;
    public ToolException(String code, String message) {
        super(message);
        this.code = code;
    }
    public String code() { return code; }
}
