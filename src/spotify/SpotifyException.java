package spotify;

/** Thrown when Spotify returns an error or can't be reached. The message is safe to show the user. */
public class SpotifyException extends Exception {

    private final int status;
    private final String reason;

    public SpotifyException(int status, String message, String reason) {
        super(message);
        this.status = status;
        this.reason = reason;
    }

    public SpotifyException(String message) {
        this(0, message, null);
    }

    /** HTTP status code, or 0 if the request never got an answer. */
    public int getStatus() {
        return status;
    }

    /** Spotify's short error code when it gives one, like NO_ACTIVE_DEVICE or PREMIUM_REQUIRED. */
    public String getReason() {
        return reason;
    }
}
