package faang.school.postservice.exception;

/** The file storage did not answer, or refused a request. */
public class StorageException extends RuntimeException {
    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
