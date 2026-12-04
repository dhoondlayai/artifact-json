package io.github.dhoondlayai.artifact.json.exception;

/**
 * <h2>JsonPatchException â€” JSON Patch / Pointer Failure</h2>
 *
 * <p>Thrown when an RFC 6902 JSON Patch or RFC 6901 JSON Pointer cannot be
 * applied, for example due to a missing target, an invalid array index, or a
 * failed {@code test} operation.</p>
 *
 * @author artifact-json
 * @version 2.1
 */
public class JsonPatchException extends JsonException {

    private final String path;

    /** Constructs with a message only. */
    public JsonPatchException(String message) {
        super(message);
        this.path = null;
    }

    /** Constructs with the offending JSON Pointer path and a reason. */
    public JsonPatchException(String path, String reason) {
        super(String.format("JSON Patch failed at '%s': %s", path, reason));
        this.path = path;
    }

    /** The JSON Pointer path that caused the failure, or {@code null}. */
    public String getPath() {
        return path;
    }
}
