package spotify;

/** A track as Spotify describes it (only the fields this program needs). */
public class SpotifyTrack {

    public final String uri;      // like spotify:track:4uLU6hMCjMI75M1A2tKUQC
    public final String name;
    public final String artist;   // all artists joined with ", "
    public final String album;
    public final int durationSeconds;

    public SpotifyTrack(String uri, String name, String artist, String album, int durationSeconds) {
        this.uri = uri;
        this.name = name;
        this.artist = artist;
        this.album = album;
        this.durationSeconds = durationSeconds;
    }

    @Override
    public String toString() {
        return name + " - " + artist + " (" + model.Song.formatTime(durationSeconds) + ")";
    }
}
