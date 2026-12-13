package app;

import ds.DoublyLinkedList;
import ds.LinkedStack;
import model.Playlist;
import model.SmartRule;
import model.Song;
import spotify.SpotifyAuth;
import spotify.SpotifyClient;
import spotify.SpotifyException;
import spotify.SpotifyTrack;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Random;

/**
 * Console menu for the Music Playlist Manager.
 * Run:  java -cp out app.Main [dataFolder]
 */
public class Main {

    private final MusicLibrary lib = new MusicLibrary();
    private final Player player = new Player();
    private final UndoManager undo = new UndoManager(lib); // two stacks: undo and redo
    private final Storage storage;
    private final BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    private final Random rng = new Random();
    private boolean unsavedChanges = false;

    // Spotify is optional: everything works without it
    private final SpotifyClient spotify;
    private boolean spotifyPlayback;  // send Play/Next/Previous to Spotify?
    private boolean spotifyPaused;
    private String spotifyUser;       // display name, once known

    public Main(Path dataDir) {
        this.storage = new Storage(dataDir);
        this.spotify = new SpotifyClient(new SpotifyAuth(dataDir));
        this.spotifyPlayback = spotify.getAuth().isLoggedIn();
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
            System.out.println(" 7) Undo" + (undo.canUndo() ? "  (" + undo.undoName() + ")" : ""));
            System.out.println(" 8) Redo" + (undo.canRedo() ? "  (" + undo.redoName() + ")" : ""));
            System.out.println(" 6) Spotify  " + spotifyStatusShort());
            System.out.println(" 0) Save and exit");
            String choice = prompt("Choose");
            if (choice == null) { saveAndExit(); return; }
            switch (choice) {
                case "1": libraryMenu(); break;
                case "2": playlistsMenu(); break;
                case "3": playerMenu(); break;
                case "4": stats(); break;
                case "5": save(); break;
                case "7": undoOrRedo(true); break;
                case "8": undoOrRedo(false); break;
                case "6": spotifyMenu(); break;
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
                    if (s != null) announce(player.playSong(s));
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
        undo.record(new UndoManager.AddSongEdit(s));
        unsavedChanges = true;
        System.out.println("Added " + s);
    }

    private void deleteSong() {
        Song s = askSong("Song id to delete");
        if (s == null) return;
        String yes = prompt("Delete \"" + s.getTitle() + "\" from the library and all playlists? (y/n)");
        if (yes != null && yes.equalsIgnoreCase("y")) {
            UndoManager.Edit edit = new UndoManager.DeleteSongsEdit(lib, new Song[]{s});
            lib.removeSong(s.getId());
            undo.record(edit);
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
            System.out.println(" 5) Create a smart playlist (fills itself from a rule)");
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
                        undo.record(new UndoManager.CreatePlaylistEdit(p));
                        unsavedChanges = true;
                        System.out.println("Created \"" + p.getName() + "\".");
                        playlistMenu(p);
                    } catch (IllegalArgumentException e) {
                        System.out.println(e.getMessage());
                    }
                    break;
                }
                case "5": {
                    String name = promptRequired("Smart playlist name");
                    if (name == null) return;
                    SmartRule rule = askRule();
                    if (rule == null) break;
                    try {
                        Playlist p = lib.createSmartPlaylist(name, rule);
                        undo.record(new UndoManager.CreatePlaylistEdit(p));
                        unsavedChanges = true;
                        System.out.println("Created \"" + p.getName() + "\" with " + p.size() + " song(s).");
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
                        String old = p.getName();
                        lib.renamePlaylist(old, name);
                        undo.record(new UndoManager.RenamePlaylistEdit(p, old));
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
                        undo.record(new UndoManager.DeletePlaylistEdit(p));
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

    /** Asks for a smart playlist rule. Returns null if cancelled. */
    private SmartRule askRule() {
        SmartRule.Type[] types = SmartRule.Type.values();
        System.out.println("Songs where:");
        for (int i = 0; i < types.length; i++) System.out.println("  " + (i + 1) + ") " + types[i].label);
        Integer t = askPosition("Rule", types.length);
        if (t == null) return null;
        SmartRule.Type type = types[t];
        String value = "";
        if (type.needsValue()) {
            if (type == SmartRule.Type.GENRE) System.out.println("Genres: " + String.join(", ", sortedNames(lib.genres())));
            if (type.isTime()) System.out.println("(type a length like 3:30)");
            value = prompt(type.label);
            if (value == null) return null;
        }
        try {
            SmartRule rule = SmartRule.of(type, value);
            System.out.println(lib.matching(rule).size() + " song(s) match \"" + rule.describe() + "\" right now.");
            return rule;
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
            return null;
        }
    }

    private static String[] sortedNames(DoublyLinkedList<String> names) {
        String[] arr = names.toArray(new String[0]);
        java.util.Arrays.sort(arr, String.CASE_INSENSITIVE_ORDER);
        return arr;
    }

    /** A smart playlist can only be played or have its rule changed: its songs come from the rule. */
    private void smartPlaylistMenu(Playlist p) {
        while (true) {
            System.out.println();
            System.out.println("------------ " + p + " ------------");
            printPlaylist(p);
            System.out.println(" 1) Change the rule");
            System.out.println(" 7) Play this playlist");
            System.out.println(" 0) Back");
            String c = prompt("Choose");
            if (c == null || c.equals("0")) return;
            if (c.equals("1")) {
                SmartRule rule = askRule();
                if (rule == null) continue;
                SmartRule old = p.getRule();
                lib.setSmartRule(p, rule);
                undo.record(new UndoManager.SmartRuleEdit(p, old));
                player.resync();
                unsavedChanges = true;
            } else if (c.equals("7")) {
                if (p.size() == 0) { System.out.println("No songs match the rule yet."); continue; }
                announce(player.play(p, 0));
            } else {
                System.out.println("Smart playlists fill themselves from their rule, so songs can't be added or moved by hand.");
            }
        }
    }

    private void playlistMenu(Playlist p) {
        if (p.isSmart()) {
            smartPlaylistMenu(p);
            return;
        }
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
                        Song[] before = p.snapshot();
                        p.add(s);
                        undo.record(new UndoManager.PlaylistOrderEdit("Add " + s.getTitle() + " to " + p.getName(), p, before));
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
                        Song[] before = p.snapshot();
                        Song removed = p.removeAt(pos);
                        undo.record(new UndoManager.PlaylistOrderEdit("Remove " + removed.getTitle() + " from " + p.getName(), p, before));
                        unsavedChanges = true;
                        player.resync();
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
                    Song[] before = p.snapshot();
                    p.move(from, to);
                    undo.record(new UndoManager.PlaylistOrderEdit("Move " + p.get(to).getTitle(), p, before));
                    unsavedChanges = true;
                    player.resync();
                    System.out.println("Moved.");
                    break;
                }
                case "5":
                    Song[] beforeShuffle = p.snapshot();
                    p.shuffle(rng);
                    undo.record(new UndoManager.PlaylistOrderEdit("Shuffle " + p.getName(), p, beforeShuffle));
                    unsavedChanges = true;
                    player.resync();
                    System.out.println("Shuffled.");
                    break;
                case "6":
                    Song[] beforeReverse = p.snapshot();
                    p.reverse();
                    undo.record(new UndoManager.PlaylistOrderEdit("Reverse " + p.getName(), p, beforeReverse));
                    unsavedChanges = true;
                    player.resync();
                    System.out.println("Reversed.");
                    break;
                case "7": {
                    if (p.size() == 0) { System.out.println("Playlist is empty."); break; }
                    Integer start = askPosition("Start at position (Enter for 1)", p.size(), 0);
                    if (start == null) break;
                    announce(player.play(p, start));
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
        Song[] before = p.snapshot();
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
        if (added > 0) {
            unsavedChanges = true;
            undo.record(new UndoManager.PlaylistOrderEdit("Add " + added + " song(s) to " + p.getName(), p, before));
        }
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
                    announce(player.next());
                    break;
                }
                case "2": {
                    if (player.getHistory().isEmpty()) System.out.println("No earlier songs.");
                    else announce(player.previous());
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

    // ============================== Spotify ==============================

    private boolean spotifyActive() {
        return spotifyPlayback && spotify.getAuth().isLoggedIn();
    }

    private String spotifyStatusShort() {
        if (!spotify.getAuth().isLoggedIn()) return "(not connected)";
        return spotifyPlayback ? "(connected, playback on)" : "(connected, playback off)";
    }

    /** Prints the new song and, if Spotify playback is on, plays it there too. */
    private void announce(Song s) {
        if (s == null) {
            System.out.println("End of the line - nothing left to play.");
            if (spotifyActive()) {
                try {
                    spotify.pause();
                } catch (SpotifyException e) {
                    System.out.println("  Spotify: " + e.getMessage());
                }
            }
            return;
        }
        System.out.println("Now playing: " + s);
        if (!spotifyActive()) return;
        if (!s.isOnSpotify()) {
            System.out.println("  (this song isn't linked to Spotify, so it's silent - see Spotify > Link a library song)");
            try {
                spotify.pause(); // don't keep playing the previous track
            } catch (SpotifyException ignored) {
                // not important
            }
            return;
        }
        try {
            String device = spotify.play(s.getSpotifyUri());
            spotifyPaused = false;
            System.out.println("  [Spotify] playing" + (device != null ? " on " + device : ""));
        } catch (SpotifyException e) {
            System.out.println("  Spotify: " + e.getMessage());
        }
    }

    private void spotifyMenu() {
        while (true) {
            System.out.println();
            System.out.println("------------ SPOTIFY ------------");
            if (!spotify.getAuth().isLoggedIn()) {
                System.out.println("  Not connected. Choose 1 to connect your Spotify Premium account.");
            } else {
                System.out.println("  Connected" + (spotifyUser != null ? " as " + spotifyUser : "")
                        + ".  Playback through Spotify: " + (spotifyPlayback ? "ON" : "OFF"));
                System.out.println("  Songs linked to Spotify: " + lib.spotifySongCount());
            }
            System.out.println(" 1) Connect Spotify account");
            System.out.println(" 2) Import one of my Spotify playlists");
            System.out.println(" 3) Search Spotify and add songs");
            System.out.println(" 4) Link a library song to Spotify");
            System.out.println(" 5) Pause / resume Spotify");
            System.out.println(" 6) Show my Spotify devices");
            System.out.println(" 7) Turn Spotify playback on/off");
            System.out.println(" 8) Disconnect");
            System.out.println(" 0) Back");
            String c = prompt("Choose");
            if (c == null || c.equals("0")) return;
            if (!c.equals("1") && !c.equals("0") && c.matches("[2-8]") && !spotify.getAuth().isLoggedIn()) {
                System.out.println("Connect your Spotify account first (option 1).");
                continue;
            }
            try {
                switch (c) {
                    case "1": spotifyConnect(); break;
                    case "2": spotifyImportPlaylist(); break;
                    case "3": spotifySearchAndAdd(); break;
                    case "4": spotifyLinkSong(); break;
                    case "5":
                        if (spotifyPaused) {
                            spotify.resume();
                            spotifyPaused = false;
                            System.out.println("Resumed.");
                        } else {
                            spotify.pause();
                            spotifyPaused = true;
                            System.out.println("Paused.");
                        }
                        break;
                    case "6": {
                        List<SpotifyClient.Device> ds = spotify.devices();
                        if (ds.isEmpty()) {
                            System.out.println("No devices found. Open the Spotify app on your computer or phone first.");
                        } else {
                            for (SpotifyClient.Device d : ds) System.out.println("  - " + d);
                        }
                        break;
                    }
                    case "7":
                        spotifyPlayback = !spotifyPlayback;
                        System.out.println("Playback through Spotify is now " + (spotifyPlayback ? "ON" : "OFF") + ".");
                        break;
                    case "8":
                        spotify.getAuth().logout();
                        spotifyPlayback = false;
                        spotifyUser = null;
                        System.out.println("Disconnected. (Your songs and their Spotify links are kept.)");
                        break;
                    default: System.out.println("Please pick one of the numbers shown.");
                }
            } catch (SpotifyException e) {
                System.out.println("Spotify: " + e.getMessage());
            }
        }
    }

    private void spotifyConnect() throws SpotifyException {
        SpotifyAuth auth = spotify.getAuth();
        if (!auth.hasClientId()) {
            System.out.println();
            System.out.println("One-time setup (about 2 minutes):");
            System.out.println("  1. Go to https://developer.spotify.com/dashboard and log in.");
            System.out.println("  2. Click 'Create app'. Any name and description is fine.");
            System.out.println("  3. Add this exact Redirect URI:  " + auth.redirectUri());
            System.out.println("  4. Under 'Which API/SDKs are you planning to use?' check 'Web API', then Save.");
            System.out.println("  5. Open the app's Settings and copy its Client ID.");
            while (true) {
                String id = prompt("Paste your Client ID (or Enter to cancel)");
                if (id == null || id.isBlank()) return;
                try {
                    auth.setClientId(id);
                    break;
                } catch (IllegalArgumentException e) {
                    System.out.println(e.getMessage());
                } catch (java.io.IOException e) {
                    System.out.println("Couldn't save the Client ID: " + e.getMessage());
                    return;
                }
            }
        }
        System.out.println("Opening Spotify's login page in your browser...");
        auth.login(url -> {
            System.out.println("If it doesn't open, copy this link into your browser:");
            System.out.println(url);
            openBrowser(url);
            System.out.println("Waiting for you to log in and click Agree (up to 3 minutes)...");
        }, 180);
        spotifyUser = spotify.whoAmI();
        spotifyPlayback = true;
        System.out.println("Connected as " + spotifyUser + "! Spotify playback is ON.");
        System.out.println("Tip: keep the Spotify app open on your computer or phone so there's a device to play on.");
    }

    private void spotifyImportPlaylist() throws SpotifyException {
        System.out.println("Loading your Spotify playlists...");
        List<SpotifyClient.SpotifyPlaylist> pls = spotify.myPlaylists();
        if (pls.isEmpty()) {
            System.out.println("You don't have any Spotify playlists.");
            return;
        }
        int i = 1;
        for (SpotifyClient.SpotifyPlaylist p : pls) {
            System.out.println("  " + (i++) + ". " + p.name
                    + (p.trackCount >= 0 ? " (" + p.trackCount + " items)" : "")
                    + (p.ownedByMe ? "" : "  [made by someone else - can't import]"));
        }
        Integer pick = askPosition("Playlist to import", pls.size());
        if (pick == null) return;
        SpotifyClient.SpotifyPlaylist chosen = pls.get(pick);
        if (!chosen.ownedByMe) {
            System.out.println("Spotify only shares the songs in playlists you made yourself. "
                    + "Tip: in Spotify, copy those songs into a playlist of your own, then import that.");
            return;
        }
        List<SpotifyTrack> tracks = spotify.playlistTracks(chosen.id);
        if (tracks.isEmpty()) {
            System.out.println("That playlist has no songs that can be imported.");
            return;
        }
        UndoManager.CompositeEdit edit = new UndoManager.CompositeEdit("Import " + chosen.name);
        Playlist target = lib.getPlaylist(chosen.name);
        if (target != null && target.isSmart()) {
            System.out.println("You have a smart playlist with that name. Rename it first, then import again.");
            return;
        }
        if (target != null) {
            String yes = prompt("You already have a playlist called \"" + target.getName() + "\". Add these songs to it? (y/n)");
            if (yes == null || !yes.equalsIgnoreCase("y")) {
                System.out.println("Cancelled. (You can rename your playlist and try again.)");
                return;
            }
        } else {
            target = lib.createPlaylist(chosen.name);
            edit.add(new UndoManager.CreatePlaylistEdit(target));
        }
        Song[] order = target.snapshot();
        int before = lib.songCount();
        for (SpotifyTrack t : tracks) {
            boolean isNew = lib.getSongBySpotifyUri(t.uri) == null;
            Song s = lib.addOrGetSpotifyTrack(t.uri, t.name, t.artist, t.album, t.durationSeconds);
            if (isNew) edit.add(new UndoManager.AddSongEdit(s));
            target.add(s);
        }
        edit.add(new UndoManager.PlaylistOrderEdit("Import " + chosen.name, target, order));
        undo.record(edit);
        unsavedChanges = true;
        System.out.println("Imported " + tracks.size() + " songs into \"" + target.getName() + "\" ("
                + (lib.songCount() - before) + " new to your library).");
    }

    private void spotifySearchAndAdd() throws SpotifyException {
        String q = prompt("Search Spotify for");
        if (q == null || q.isBlank()) return;
        List<SpotifyTrack> results = spotify.searchTracks(q, 10);
        if (results.isEmpty()) {
            System.out.println("No results.");
            return;
        }
        for (int i = 0; i < results.size(); i++) {
            SpotifyTrack t = results.get(i);
            System.out.println("  " + (i + 1) + ". " + t + (lib.getSongBySpotifyUri(t.uri) != null ? "  (in library)" : ""));
        }
        String pick = prompt("Numbers to add, separated by spaces (or Enter to cancel)");
        if (pick == null || pick.isBlank()) return;
        DoublyLinkedList<Song> added = new DoublyLinkedList<>();
        UndoManager.CompositeEdit edit = new UndoManager.CompositeEdit("Add Spotify songs");
        for (String part : pick.trim().split("[\\s,]+")) {
            try {
                int n = Integer.parseInt(part);
                if (n < 1 || n > results.size()) throw new NumberFormatException();
                SpotifyTrack t = results.get(n - 1);
                boolean isNew = lib.getSongBySpotifyUri(t.uri) == null;
                Song s = lib.addOrGetSpotifyTrack(t.uri, t.name, t.artist, t.album, t.durationSeconds);
                if (isNew) edit.add(new UndoManager.AddSongEdit(s));
                added.addLast(s);
                System.out.println("  added " + s);
            } catch (NumberFormatException e) {
                System.out.println("  skipped \"" + part + "\" (not a number from the list)");
            }
        }
        if (added.isEmpty()) return;
        unsavedChanges = true;
        String pl = prompt("Also add to a playlist? Type its name (or Enter to skip)");
        if (pl == null || pl.isBlank()) {
            if (!edit.isEmpty()) undo.record(edit);
            return;
        }
        Playlist p = lib.getPlaylist(pl);
        if (p != null && p.isSmart()) {
            System.out.println("\"" + p.getName() + "\" is a smart playlist, so songs can't be added by hand.");
            if (!edit.isEmpty()) undo.record(edit);
            return;
        }
        if (p == null) {
            p = lib.createPlaylist(pl);
            edit.add(new UndoManager.CreatePlaylistEdit(p));
            System.out.println("Created playlist \"" + p.getName() + "\".");
        }
        Song[] order = p.snapshot();
        for (Song s : added) p.add(s);
        edit.add(new UndoManager.PlaylistOrderEdit("Add to " + p.getName(), p, order));
        undo.record(edit);
        System.out.println("Added " + added.size() + " song(s) to \"" + p.getName() + "\".");
    }

    private void spotifyLinkSong() throws SpotifyException {
        Song s = askSong("Library song id to link");
        if (s == null) return;
        List<SpotifyTrack> results = spotify.searchTracks(s.getTitle() + " " + s.getArtist(), 5);
        if (results.isEmpty()) {
            System.out.println("Spotify didn't find a match for \"" + s.getTitle() + "\".");
            return;
        }
        for (int i = 0; i < results.size(); i++) System.out.println("  " + (i + 1) + ". " + results.get(i));
        Integer pick = askPosition("Which one is it (Enter to cancel)", results.size());
        if (pick == null) return;
        try {
            UndoManager.Edit edit = new UndoManager.LinkSpotifyEdit(s, results.get(pick).uri);
            lib.linkToSpotify(s, results.get(pick).uri);
            undo.record(edit);
            unsavedChanges = true;
            System.out.println("Linked! \"" + s.getTitle() + "\" will now play through Spotify.");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void openBrowser(String url) {
        try {
            if (java.awt.Desktop.isDesktopSupported()
                    && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
            }
        } catch (Throwable ignored) {
            // No desktop (or it failed) - the link was printed so the user can open it by hand
        }
    }

    // ============================== undo / redo ==============================

    private void undoOrRedo(boolean isUndo) {
        try {
            String what = isUndo ? undo.undo() : undo.redo();
            if (what == null) {
                System.out.println(isUndo ? "Nothing to undo." : "Nothing to redo.");
                return;
            }
            // Make sure the player doesn't keep songs or playlists the undo removed
            player.forgetSongsNotIn(lib);
            Playlist pp = player.getPlaylist();
            if (pp != null && lib.getPlaylist(pp.getName()) != pp) player.forgetPlaylist(pp);
            player.resync();
            unsavedChanges = true;
            System.out.println((isUndo ? "Undid: " : "Redid: ") + what);
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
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
        System.out.println("Linked to Spotify:       " + lib.spotifySongCount() + " songs");
        System.out.println("Up Next queue size:      " + player.getUpNext().size());
        System.out.println("History stack size:      " + player.getHistory().size());
        System.out.println("Undo / redo stack sizes: " + undo.undoSize() + " / " + undo.redoSize());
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
        if (t.isBlank()) return defaultIndex >= 0 ? defaultIndex : null; // Enter = default or cancel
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
        boolean anySpotify = false;
        for (Song s : songs) {
            System.out.printf("  %-4d %-32s %-22s %-18s %5s%s%n", s.getId(), cut(s.getTitle(), 32),
                    cut(s.getArtist(), 22), cut(s.getGenre(), 18), Song.formatTime(s.getDurationSeconds()),
                    s.isOnSpotify() ? "  *" : "");
            if (s.isOnSpotify()) anySpotify = true;
        }
        if (anySpotify) System.out.println("  * = linked to Spotify");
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
