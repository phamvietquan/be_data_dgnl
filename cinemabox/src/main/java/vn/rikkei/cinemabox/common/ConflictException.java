package vn.rikkei.cinemabox.common;

public class ConflictException extends RuntimeException {

    private final String error;

    public ConflictException(String message) {
        super(message);
        this.error = "CONFLICT";
    }

    public ConflictException(String error, String message) {
        super(message);
        this.error = error;
    }

    public String getError() {
        return error;
    }
}
