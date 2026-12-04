package com.smartbus.error;

/** Error returned to the client as {"detail": "message"} with the given HTTP status. */
public class ApiException extends RuntimeException {
    private final int status;
    private final Long retryAfterSeconds;

    public ApiException(int status, String message) { this(status, message, null); }

    public ApiException(int status, String message, Long retryAfterSeconds) {
        super(message);
        this.status = status;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int getStatus() { return status; }
    public Long getRetryAfterSeconds() { return retryAfterSeconds; }

    public static ApiException badRequest(String m) { return new ApiException(400, m); }
    public static ApiException unauthorized(String m) { return new ApiException(401, m); }
    public static ApiException forbidden(String m) { return new ApiException(403, m); }
    public static ApiException notFound(String m) { return new ApiException(404, m); }
    public static ApiException conflict(String m) { return new ApiException(409, m); }
    public static ApiException invalid(String m) { return new ApiException(422, m); }
    public static ApiException tooMany(String m, long retryAfter) { return new ApiException(429, m, retryAfter); }
}
