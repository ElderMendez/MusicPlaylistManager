package app;

import ds.DoublyLinkedList;
import ds.LinkedStack;
import model.Playlist;
import model.Song;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;

/**
 * Console menu for the Music Playlist Manager.
 * Run:  java -cp out app.Main [dataFolder]
 */
public class Main {

    private final MusicLibrary lib = new MusicLibrary();
    private final Player player = new Player();
    private final Storage storage;
    private final BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    private final Random rng = new Random();
    private boolean unsavedChanges = false;

    public Main(Path dataDir) {
        this.storage = new Storage(dataDir);
    }

    public static void main(String[] args) {
        Path dataDir = Paths.get(args.length > 0 ? args[0] : "data");
        new Main(dataDir).run();
    }

    // ============================== main loop ==============================

    private void run() {
        banner();
        try {
            DoublyLinkedList<String> warnings = storage.load(lib);
            System.out.println("Loaded " + lib.songCount() + " songs and " + lib.playlistCount()
                    + " playlists from " + storage.getLibraryFile().getParent());
            for (String w : warnings) System.out.println("  warning: " + w);
        } catch (IOException e) {
            System.out.println("Could not read saved data (" + e.getMessage() + "). Starting empty.");
        }

        while (true) {
            System.out.println();
            System.out.println("=========== MAIN MENU ===========");
            System.out.println(nowPlayingLine());
            System.out.println(" 1) Library");
            System.out.println(" 2) Playlists");
            System.out.println(" 3) Player");
            System.out.println(" 4) Stats");
            System.out.println(" 5) Save");
            System.out.println(" 0) Save and exit");
            String choice = prompt("Choose");
            if (choice == null) { saveAndExit(); return; }
            switch (choice) {
                case "1": libraryMenu(); break;
                case "2": playlistsMenu(); break;
                case "3": playerMenu(); break;
                case "4": stats(); break;
                case "5": save(); break;
                case "0": saveAndExit(); return;
                default: System.out.println("Please pick one of the numbers shown.");
            }
        }
    }

    private void banner() {
        System.out.println("+---------------------------------+");
        System.out.println("|     MUSIC PLAYLIST MANAGER      |");
        System.out.println("+---------------------------------+");
    }

    // ============================== library ==============================

    private void libraryMenu() {
        while (true) {
            System.out.println();
            System.out.println("------------ LIBRARY (" + lib.songCount() + " songs) ------------");
            System.out.println(" 1) List all songs A-Z");
            System.out.println(" 2) Search by title");
            System.out.println(" 3) Songs by artist");
            System.out.println(" 4) List artists");
            System.out.println(" 5) Add a song");
            System.out.println(" 6) Delete a song");
            System.out.println(" 7) Play a song now");
            System.out.println(" 8) Add a song to Up Next");
            System.out.println(" 0) Back");
            String c = prompt("Choose");
            if (c == null || c.equals("0")) return;
            switch (c) {
                case "1": printSongs(lib.allSongsSorted(), "No songs yet. Add some with option 5."); break;
                case "2": {
                    String q = prompt("Title starts with");
                    if (q == null) return;
                    printSongs(lib.searchTitle(q), "No titles start with \"" + q + "\".");
                    break;
                }
                case "3": {
                    String a = prompt("Artist name");
                    if (a == null) return;
                    printSongs(lib.getSongsByArtist(a), "No songs by \"" + a + "\".");
                    break;
                }
                case "4": listArtists(); break;
                case "5": addSong(); break;
                case "6": deleteSong(); break;
                case "7": {
                    Song s = askSong("Song id to play");
                    if (s != null) System.out.println("Now playing: " + player.playSong(s));
                    break;
                }
                case "8": {
                    Song s = askSong("Song id to queue");
                    if (s != null) {
                        player.enqueue(s);
                        System.out.println("Added to Up Next: " + s);
                    }
                    break;
                }
                default: System.out.println("Please pick one of the numbers shown.");
            }
        }
    }

    private void listArtists() {
        DoublyLinkedList<String> artists = lib.artists();
        if (artists.isEmpty()) {
            System.out.println("No artists yet.");
            return;
        }
        String[] arr = artists.toArray(new String[0]);
        java.util.Arrays.sort(arr, String.CASE_INSENSITIVE_ORDER);
        for (String a : arr) {
            System.out.println("  " + a + " (" + lib.getSongsByArtist(a).size() + ")");
        }
    }

    private void addSong() {
        String title = promptRequired("Title");
        if (title == null) return;
        String artist = promptRequired("Artist");
        if (artist == null) return;
        String album = prompt("Album (optional)");
        if (album == null) return;
        String genre = prompt("Genre (optional)");
        if (genre == null) return;
        Integer secs = null;
        while (secs == null) {
            String d = prompt("Length (m:ss)");
            if (d == null) return;
            try {
                int v = Song.parseTime(d);
                if (v <= 0) throw new IllegalArgumentException("must be more than 0");
                secs = v;
            } catch (RuntimeException e) {
                System.out.println("Please type the length like 3:45.");
            }
        }
        Song s = lib.addSong(title, artist, album, genre, secs);
        unsavedChanges = true;
        System.out.println("Added " + s);
    }

    private void deleteSong() {
        Song s = askSong("Song id to delete");
        if (s == null) return;
        String yes = prompt("Delete \"" + s.getTitle() + "\" from the library and all playlists? (y/n)");
        if (yes != null && yes.equalsIgnoreCase("y")) {
            lib.removeSong(s.getId());
            player.forgetSong(s);
            unsavedChanges = true;
            System.out.println("Deleted.");
        } else {
            System.out.println("Cancelled.");
        }
    }

    // ============================== playlists ==============================

    private void playlistsMenu() {
        while (true) {
            System.out.println();
            System.out.println("------------ PLAYLISTS ------------");
            DoublyLinkedList<Playlist> all = lib.allPlaylists();
            if (all.isEmpty()) {
                System.out.println("  (no playlists yet)");
            } else {
                int i = 1;
                for (Playlist p : all) System.out.println("  " + (i++) + ". " + p);
            }
            System.out.println(" 1) Open a playlist");
            System.out.println(" 2) Create a playlist");
            System.out.println(" 3) Rename a playlist");
            System.out.println(" 4) Delete a playlist");
            System.out.println(" 0) Back");
            String c = prompt("Choose");
            if (c == null || c.equals("0")) return;
            switch (c) {
                case "1": {
                    Playlist p = askPlaylist(all);
                    if (p != null) playlistMenu(p);
                    break;
                }
                case "2": {
                    String name = promptRequired("New playlist name");
                    if (name == null) return;
                    try {
                        Playlist p = lib.createPlaylist(name);
                        unsavedChanges = true;
                        System.out.println("Created \"" + p.getName() + "\".");
                        playlistMenu(p);
                    } catch (IllegalArgumentException e) {
                        System.out.println(e.getMessage());
                    }
                    break;
                }
                case "3": {
                    Playlist p = askPlaylist(all);
                    if (p == null) break;
                    String name = promptRequired("New name");
                    if (name == null) return;
                    try {
                        lib.renamePlaylist(p.getName(), name);
                        unsavedChanges = true;
                        System.out.println("Renamed.");
                    } catch (IllegalArgumentException e) {
                        System.out.println(e.getMessage());
                    }
                    break;
                }
                case "4": {
                    Playlist p = askPlaylist(all);
                    if (p == null) break;
                    String yes = prompt("Delete playlist \"" + p.getName() + "\"? (y/n)");
                    if (yes != null && yes.equalsIgnoreCase("y")) {
                        lib.deletePlaylist(p.getName());
                        player.forgetPlaylist(p);
                        unsavedChanges = true;
                        System.out.println("Deleted.");
                    }
                    break;
                }
                default: System.out.println("Please pick one of the numbers shown.");
            }
        }
    }

    private void playlistMenu(Playlist p) {
        while (true) {
            System.out.println();
            System.out.println("------------ " + p + " ------------");
            printPlaylist(p);
            System.out.println(" 1) Add a song (by id)");
            System.out.println(" 2) Add songs by searching titles");
            System.out.println(" 3) Remove a song");
            System.out.println(" 4) Move a song");
            System.out.println(" 5) Shuffle");
            System.out.println(" 6) Reverse order");
            System.out.println(" 7) Play this playlist");
            System.out.println(" 0) Back");
            String c = prompt("Choose");
            if (c == null || c.equals("0")) return;
            switch (c) {
                case "1": {
                    Song s = askSong("Song id to add");
                    if (s != null) {
                        p.add(s);
                        unsavedChanges = true;
                        System.out.println("Added " + s.getTitle() + ".");
                    }
                    break;
                }
                case "2": addBySearch(p); break;
                case "3": {
                    if (p.size() == 0) { System.out.println("Playlist is empty."); break; }
                    Integer pos = askPosition("Position to remove", p.size());
                    if (pos != null) {
                        Song removed = p.removeAt(pos);
                        unsavedChanges = true;
                        System.out.println("Removed " + removed.getTitle() + ".");
                    }
                    break;
                }
                case "4": {
                    if (p.size() < 2) { System.out.println("Need at least 2 songs to move."); break; }
                    Integer from = askPosition("Move song at position", p.size());
                    if (from == null) break;
                    Integer to = askPosition("To position", p.size());
                    if (to == null) break;
                    p.move(from, to);
                    unsavedChanges = true;
                    System.out.println("Moved.");
                    break;
                }
                case "5":
                    p.shuffle(rng);
                    unsavedChanges = true;
                    System.out.println("Shuffled.");
                    break;
                case "6":
                    p.reverse();
                    unsavedChanges = true;
                    System.out.println("Reversed.");
                    break;
                case "7": {
                    if (p.size() == 0) { System.out.println("Playlist is empty."); break; }
                    Integer start = askPosition("Start at position (Enter for 1)", p.size(), 0);
                    if (start == null) break;
                    System.out.println("Now playing: " + player.play(p, start));
                    break;
                }
                default: System.out.println("Please pick one of the numbers shown.");
            }
        }
    }

    private void addBySearch(Playlist p) {
        String q = prompt("Title starts with");
        if (q == null) return;
        DoublyLinkedList<Song> results = lib.searchTitle(q);
        if (results.isEmpty()) {
            System.out.println("No matches.");
            return;
        }
        int i = 1;
        for (Song s : results) System.out.println("  " + (i++) + ". " + s);
        String pick = prompt("Numbers to add, separated by spaces (or 'all')");
        if (pick == null || pick.isBlank()) return;
        int added = 0;
        if (pick.trim().equalsIgnoreCase("all")) {
            for (Song s : results) { p.add(s); added++; }
        } else {
            for (String part : pick.trim().split("[\\s,]+")) {
                try {
                    int n = Integer.parseInt(part);
                    if (n < 1 || n > results.size()) throw new NumberFormatException();
                    p.add(results.get(n - 1));
                    added++;
                } catch (NumberFormatException e) {
                    System.out.println("  skipped \"" + part + "\" (not a number from the list)");
                }
            }
        }
        if (added > 0) unsavedChanges = true;
        System.out.println("Added " + added + " song(s).");
    }

    // ============================== player ==============================

    private void playerMenu() {
        while (true) {
            System.out.println();
            System.out.println("------------ PLAYER ------------");
            System.out.println(nowPlayingLine());
            if (player.getPlaylist() != null) {
                System.out.println("  Playlist: " + player.getPlaylist().getName()
                        + "   Repeat: " + (player.isRepeat() ? "on" : "off"));
            }
            System.out.println(" 1) Next  >>");
            System.out.println(" 2) Previous  <<");
            System.out.println(" 3) Show Up Next queue");
            System.out.println(" 4) Add a song to Up Next");
            System.out.println(" 5) Clear Up Next");
            System.out.println(" 6) Show recently played");
            System.out.println(" 7) Toggle repeat");
            System.out.println(" 0) Back");
            String c = prompt("Choose");
            if (c == null || c.equals("0")) return;
            switch (c) {
                case "1": {
                    Song s = player.next();
                    System.out.println(s == null ? "End of the line - nothing left to play." : "Now playing: " + s);
                    break;
                }
                case "2": {
                    Song s = player.previous();
                    System.out.println(s == null ? "No earlier songs." : "Now playing: " + s);
                    break;
                }
                case "3": {
                    if (player.getUpNext().isEmpty()) {
                        System.out.println("Up Next is empty.");
                    } else {
                        int i = 1;
                        for (Song s : player.getUpNext()) System.out.println("  " + (i++) + ". " + s);
                    }
                    break;
                }
                case "4": {
                    Song s = askSong("Song id to queue");
                    if (s != null) {
                        player.enqueue(s);
                        System.out.println("Added to Up Next: " + s);
                    }
                    break;
                }
                case "5":
                    player.clearQueue();
                    System.out.println("Up Next cleared.");
                    break;
                case "6": {
                    LinkedStack<Song> h = player.getHistory();
                    if (h.isEmpty()) {
                        System.out.println("Nothing played yet.");
                    } else {
                        int i = 1;
                        for (Song s : h) {
                            System.out.println("  " + (i++) + ". " + s);
                            if (i > 10) break;
                        }
                    }
                    break;
                }
                case "7":
                    player.setRepeat(!player.isRepeat());
                    System.out.println("Repeat is " + (player.isRepeat() ? "on" : "off") + ".");
                    break;
                default: System.out.println("Please pick one of the numbers shown.");
            }
        }
    }

    // ============================== stats / save ==============================

    private void stats() {
        System.out.println();
        System.out.println("------------ STATS ------------");
        System.out.println("Songs in library:        " + lib.songCount());
        System.out.println("Artists:                 " + lib.artists().size());
        System.out.println("Playlists:               " + lib.playlistCount());
        int total = 0;
        for (Song s : lib.allSongsSorted()) total += s.getDurationSeconds();
        System.out.println("Total library length:    " + Song.formatTime(total));
        System.out.println("Hash table buckets:      " + lib.hashCapacity());
        System.out.println("Title BST height:        " + lib.bstHeight()
                + "  (perfectly balanced would be " + balancedHeight(lib.songCount()) + ")");
        System.out.println("Up Next queue size:      " + player.getUpNext().size());
        System.out.println("History stack size:      " + player.getHistory().size());
    }

    private static int balancedHeight(int n) {
        int h = 0;
        while (n > 0) { n /= 2; h++; }
        return h;
    }

    private void save() {
        try {
            storage.save(lib);
            unsavedChanges = false;
            System.out.println("Saved to " + storage.getLibraryFile().getParent());
        } catch (IOException e) {
            System.out.println("Save failed: " + e.getMessage());
        }
    }

    private void saveAndExit() {
        if (unsavedChanges) save();
        System.out.println("Goodbye!");
    }

    // ============================== input helpers ==============================

    private String nowPlayingLine() {
        Song cur = player.getCurrent();
        return cur == null ? "  [ nothing playing ]" : "  >> Now playing: " + cur;
    }

    /** Reads one line. Returns null if input has ended (Ctrl+D / end of file). */
    private String prompt(String label) {
        System.out.print(label + ": ");
        try {
            String line = in.readLine();
            return line == null ? null : line.trim();
        } catch (IOException e) {
            return null;
        }
    }

    private String promptRequired(String label) {
        while (true) {
            String s = prompt(label);
            if (s == null) return null;
            if (!s.isBlank()) return s;
            System.out.println("This can't be empty.");
        }
    }

    private Song askSong(String label) {
        String t = prompt(label);
        if (t == null || t.isBlank()) return null;
        try {
            Song s = lib.getSong(Integer.parseInt(t));
            if (s == null) System.out.println("No song with id " + t + ". (Use Library > List all songs to see ids.)");
            return s;
        } catch (NumberFormatException e) {
            System.out.println("Please type the song's id number.");
            return null;
        }
    }

    /** Asks for a 1-based position and returns it 0-based, or null. */
    private Integer askPosition(String label, int size) {
        return askPosition(label, size, -1);
    }

    private Integer askPosition(String label, int size, int defaultIndex) {
        String t = prompt(label + " [1-" + size + "]");
        if (t == null) return null;
        if (t.isBlank() && defaultIndex >= 0) return defaultIndex;
        try {
            int n = Integer.parseInt(t);
            if (n < 1 || n > size) throw new NumberFormatException();
            return n - 1;
        } catch (NumberFormatException e) {
            System.out.println("Please type a number from 1 to " + size + ".");
            return null;
        }
    }

    private Playlist askPlaylist(DoublyLinkedList<Playlist> all) {
        if (all.isEmpty()) {
            System.out.println("No playlists yet.");
            return null;
        }
        String t = prompt("Playlist number or name");
        if (t == null || t.isBlank()) return null;
        try {
            int n = Integer.parseInt(t);
            if (n >= 1 && n <= all.size()) return all.get(n - 1);
        } catch (NumberFormatException ignored) {
            // not a number; try it as a name
        }
        Playlist p = lib.getPlaylist(t);
        if (p == null) System.out.println("No playlist \"" + t + "\".");
        return p;
    }

    private void printSongs(DoublyLinkedList<Song> songs, String emptyMessage) {
        if (songs.isEmpty()) {
            System.out.println(emptyMessage);
            return;
        }
        System.out.printf("  %-4s %-32s %-22s %-18s %5s%n", "ID", "TITLE", "ARTIST", "GENRE", "TIME");
        for (Song s : songs) {
            System.out.printf("  %-4d %-32s %-22s %-18s %5s%n", s.getId(), cut(s.getTitle(), 32),
                    cut(s.getArtist(), 22), cut(s.getGenre(), 18), Song.formatTime(s.getDurationSeconds()));
        }
    }

    private void printPlaylist(Playlist p) {
        if (p.size() == 0) {
            System.out.println("  (empty - add songs with option 1 or 2)");
            return;
        }
        int i = 1;
        for (Song s : p.getSongs()) {
            boolean playing = player.getPlaylist() == p && player.getPlaylistIndex() == i - 1
                    && s.equals(player.getCurrent());
            System.out.printf("  %s%2d. %-32s %-22s %5s%n", playing ? ">" : " ", i, cut(s.getTitle(), 32),
                    cut(s.getArtist(), 22), Song.formatTime(s.getDurationSeconds()));
            i++;
        }
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
