package app;

import ds.DoublyLinkedList;
import model.Playlist;
import model.SmartRule;
import model.Song;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Saves and loads the library and playlists as CSV files so data survives between runs.
 *
 *   library.csv   : id,title,artist,album,genre,duration[,spotify_uri]
 *   playlists.csv : playlist,songId   (rows appear in playlist order)
 *   smart_playlists.csv : name,rule,value   (smart playlists keep only their rule)
 */
public class Storage {

    private final Path libraryFile;
    private final Path playlistFile;
    private final Path smartFile;

    public Storage(Path dataDir) {
        this.libraryFile = dataDir.resolve("library.csv");
        this.playlistFile = dataDir.resolve("playlists.csv");
        this.smartFile = dataDir.resolve("smart_playlists.csv");
    }

    public Path getLibraryFile() { return libraryFile; }
    public Path getPlaylistFile() { return playlistFile; }

    /** Loads both files into the library. Returns a list of warnings for bad lines (never crashes on bad data). */
    public DoublyLinkedList<String> load(MusicLibrary lib) throws IOException {
        DoublyLinkedList<String> warnings = new DoublyLinkedList<>();

        if (Files.exists(libraryFile)) {
            try (BufferedReader in = Files.newBufferedReader(libraryFile, StandardCharsets.UTF_8)) {
                String line;
                int lineNo = 0;
                while ((line = in.readLine()) != null) {
                    lineNo++;
                    if (lineNo == 1 && line.toLowerCase().startsWith("id,")) continue; // header
                    if (line.isBlank()) continue;
                    try {
                        String[] f = parseCsvLine(line);
                        // 6 fields = older files, 7th field = optional Spotify link
                        if (f.length != 6 && f.length != 7) {
                            throw new IllegalArgumentException("expected 6 or 7 fields, found " + f.length);
                        }
                        String uri = f.length == 7 ? f[6].trim() : null;
                        if (uri != null && !uri.isEmpty() && !uri.startsWith("spotify:track:")) {
                            throw new IllegalArgumentException("bad Spotify link " + uri);
                        }
                        Song s = new Song(Integer.parseInt(f[0].trim()), f[1], f[2], f[3], f[4], Song.parseTime(f[5]), uri);
                        lib.addExistingSong(s);
                    } catch (RuntimeException e) {
                        warnings.addLast("library.csv line " + lineNo + " skipped: " + e.getMessage());
                    }
                }
            }
        }

        if (Files.exists(playlistFile)) {
            try (BufferedReader in = Files.newBufferedReader(playlistFile, StandardCharsets.UTF_8)) {
                String line;
                int lineNo = 0;
                while ((line = in.readLine()) != null) {
                    lineNo++;
                    if (lineNo == 1 && line.toLowerCase().startsWith("playlist,")) continue;
                    if (line.isBlank()) continue;
                    try {
                        String[] f = parseCsvLine(line);
                        if (f.length < 1 || f[0].isBlank()) throw new IllegalArgumentException("missing playlist name");
                        Playlist p = lib.getPlaylist(f[0]);
                        if (p == null) p = lib.createPlaylist(f[0]);
                        // A row with an empty song id just records an empty playlist
                        if (f.length >= 2 && !f[1].isBlank()) {
                            Song s = lib.getSong(Integer.parseInt(f[1].trim()));
                            if (s == null) throw new IllegalArgumentException("no song with id " + f[1].trim());
                            p.add(s);
                        }
                    } catch (RuntimeException e) {
                        warnings.addLast("playlists.csv line " + lineNo + " skipped: " + e.getMessage());
                    }
                }
            }
        }
        if (Files.exists(smartFile)) {
            try (BufferedReader in = Files.newBufferedReader(smartFile, StandardCharsets.UTF_8)) {
                String line;
                int lineNo = 0;
                while ((line = in.readLine()) != null) {
                    lineNo++;
                    if (lineNo == 1 && line.toLowerCase().startsWith("name,")) continue;
                    if (line.isBlank()) continue;
                    try {
                        String[] f = parseCsvLine(line);
                        if (f.length < 2) throw new IllegalArgumentException("expected name,rule,value");
                        SmartRule.Type type;
                        try {
                            type = SmartRule.Type.valueOf(f[1].trim());
                        } catch (IllegalArgumentException e) {
                            throw new IllegalArgumentException("unknown rule " + f[1].trim());
                        }
                        lib.createSmartPlaylist(f[0], SmartRule.of(type, f.length > 2 ? f[2] : ""));
                    } catch (RuntimeException e) {
                        warnings.addLast("smart_playlists.csv line " + lineNo + " skipped: " + e.getMessage());
                    }
                }
            }
        }
        return warnings;
    }

    public void save(MusicLibrary lib) throws IOException {
        Files.createDirectories(libraryFile.getParent());
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(libraryFile, StandardCharsets.UTF_8))) {
            out.println("id,title,artist,album,genre,duration,spotify_uri");
            DoublyLinkedList<Song> songs = lib.allSongsSorted();
            // Save in id order so the file is easy to read
            Song[] arr = songs.toArray(new Song[0]);
            java.util.Arrays.sort(arr, (a, b) -> Integer.compare(a.getId(), b.getId()));
            for (Song s : arr) {
                out.println(s.getId() + "," + csv(s.getTitle()) + "," + csv(s.getArtist()) + ","
                        + csv(s.getAlbum()) + "," + csv(s.getGenre()) + "," + Song.formatTime(s.getDurationSeconds())
                        + "," + (s.isOnSpotify() ? s.getSpotifyUri() : ""));
            }
        }
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(playlistFile, StandardCharsets.UTF_8))) {
            out.println("playlist,songId");
            for (Playlist p : lib.allPlaylists()) {
                if (p.isSmart()) continue; // saved by rule below, not by songs
                if (p.size() == 0) {
                    out.println(csv(p.getName()) + ",");
                }
                for (Song s : p.getSongs()) {
                    out.println(csv(p.getName()) + "," + s.getId());
                }
            }
        }
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(smartFile, StandardCharsets.UTF_8))) {
            out.println("name,rule,value");
            for (Playlist p : lib.allPlaylists()) {
                if (!p.isSmart()) continue;
                out.println(csv(p.getName()) + "," + p.getRule().getType().name() + "," + csv(p.getRule().valueText()));
            }
        }
    }

    // ----- tiny CSV helpers (handles commas and quotes inside fields) -----

    static String csv(String field) {
        if (field.contains(",") || field.contains("\"")) {
            return "\"" + field.replace("\"", "\"\"") + "\"";
        }
        return field;
    }

    static String[] parseCsvLine(String line) {
        DoublyLinkedList<String> fields = new DoublyLinkedList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cur.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                fields.addLast(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        if (inQuotes) throw new IllegalArgumentException("unclosed quote");
        fields.addLast(cur.toString());
        return fields.toArray(new String[0]);
    }
}
