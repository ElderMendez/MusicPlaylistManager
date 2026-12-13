package model;

/**
 * The rule behind a smart playlist, like "Genre is Rock" or "Shorter than 3:30".
 * A smart playlist holds exactly the library songs that match its rule,
 * and refills itself whenever the library changes.
 */
public class SmartRule {

    public enum Type {
        GENRE("Genre is"),
        ARTIST("Artist is"),
        TITLE_STARTS("Title starts with"),
        SHORTER("Shorter than"),
        LONGER("Longer than"),
        SPOTIFY("Linked to Spotify");

        public final String label;

        Type(String label) {
            this.label = label;
        }

        public boolean needsValue() {
            return this != SPOTIFY;
        }

        public boolean isTime() {
            return this == SHORTER || this == LONGER;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final Type type;
    private final String text;   // genre, artist, or title start
    private final int seconds;   // for SHORTER / LONGER

    private SmartRule(Type type, String text, int seconds) {
        this.type = type;
        this.text = text;
        this.seconds = seconds;
    }

    /** Builds a rule from what the user typed. Throws IllegalArgumentException with a friendly message. */
    public static SmartRule of(Type type, String value) {
        if (type == null) throw new IllegalArgumentException("Pick a rule.");
        String v = value == null ? "" : value.trim();
        if (type == Type.SPOTIFY) return new SmartRule(type, "", 0);
        if (v.isEmpty()) throw new IllegalArgumentException("Type a value for \"" + type.label + "\".");
        if (type.isTime()) {
            int secs;
            try {
                secs = Song.parseTime(v);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Type the length like 3:30.");
            }
            if (secs <= 0) throw new IllegalArgumentException("The length must be more than 0:00.");
            return new SmartRule(type, "", secs);
        }
        return new SmartRule(type, v, 0);
    }

    public Type getType() { return type; }
    public String getText() { return text; }
    public int getSeconds() { return seconds; }

    public boolean matches(Song s) {
        switch (type) {
            case GENRE: return s.getGenre().equalsIgnoreCase(text);
            case ARTIST: return s.getArtist().equalsIgnoreCase(text);
            case TITLE_STARTS: return s.getTitle().toLowerCase().startsWith(text.toLowerCase());
            case SHORTER: return s.getDurationSeconds() < seconds;
            case LONGER: return s.getDurationSeconds() > seconds;
            case SPOTIFY: return s.isOnSpotify();
            default: return false;
        }
    }

    /** The value part as text, for saving and for showing in a text box. */
    public String valueText() {
        if (type.isTime()) return Song.formatTime(seconds);
        return text;
    }

    /** Like: Genre is Rock */
    public String describe() {
        if (type == Type.TITLE_STARTS) return type.label + " \"" + text + "\"";
        return type.needsValue() ? type.label + " " + valueText() : type.label;
    }

    @Override
    public String toString() {
        return describe();
    }
}
