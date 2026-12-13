package model;

/** One song in the library. Songs are identified by their unique id. */
public class Song {

    private final int id;
    private final String title;
    private final String artist;
    private final String album;
    private final String genre;
    private final int durationSeconds;
    private String spotifyUri; // like spotify:track:..., or null if not linked to Spotify

    public Song(int id, String title, String artist, String album, String genre, int durationSeconds) {
        this(id, title, artist, album, genre, durationSeconds, null);
    }

    public Song(int id, String title, String artist, String album, String genre, int durationSeconds,
                String spotifyUri) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Title is required");
        if (artist == null || artist.isBlank()) throw new IllegalArgumentException("Artist is required");
        if (durationSeconds <= 0) throw new IllegalArgumentException("Duration must be positive");
        this.id = id;
        this.title = title.trim();
        this.artist = artist.trim();
        this.album = album == null ? "" : album.trim();
        this.genre = genre == null ? "" : genre.trim();
        this.durationSeconds = durationSeconds;
        this.spotifyUri = (spotifyUri == null || spotifyUri.isBlank()) ? null : spotifyUri.trim();
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getArtist() { return artist; }
    public String getAlbum() { return album; }
    public String getGenre() { return genre; }
    public int getDurationSeconds() { return durationSeconds; }
    public String getSpotifyUri() { return spotifyUri; }
    public boolean isOnSpotify() { return spotifyUri != null; }

    /** Only MusicLibrary should call this, so its Spotify index stays correct. */
    public void setSpotifyUri(String uri) {
        this.spotifyUri = (uri == null || uri.isBlank()) ? null : uri.trim();
    }

    /** Formats seconds as m:ss (or h:mm:ss for long totals). */
    public static String formatTime(int totalSeconds) {
        int h = totalSeconds / 3600;
        int m = (totalSeconds % 3600) / 60;
        int s = totalSeconds % 60;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, s);
        return String.format("%d:%02d", m, s);
    }

    /** Parses "m:ss" or a plain number of seconds. */
    public static int parseTime(String text) {
        text = text.trim();
        if (text.contains(":")) {
            String[] parts = text.split(":");
            if (parts.length != 2) throw new IllegalArgumentException("Use m:ss, like 3:45");
            int m = Integer.parseInt(parts[0].trim());
            int s = Integer.parseInt(parts[1].trim());
            if (m < 0 || s < 0 || s > 59) throw new IllegalArgumentException("Use m:ss, like 3:45");
            return m * 60 + s;
        }
        return Integer.parseInt(text);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Song)) return false;
        return id == ((Song) o).id;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(id);
    }

    @Override
    public String toString() {
        return String.format("[%d] %s - %s (%s)", id, title, artist, formatTime(durationSeconds));
    }
}
