import app.MusicLibrary;
import app.Player;
import app.Storage;
import app.UndoManager;
import ds.DoublyLinkedList;
import ds.HashTable;
import ds.LinkedQueue;
import ds.LinkedStack;
import ds.SongBST;
import model.Playlist;
import model.SmartRule;
import model.Song;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/**
 * Simple test suite (no libraries needed).
 * Run with ./test.sh  or:  javac -d out $(find src test -name "*.java") && java -cp out TestRunner
 */
public class TestRunner {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        testDoublyLinkedList();
        testQueue();
        testStack();
        testHashTable();
        testBST();
        testLibrary();
        testPlaylist();
        testPlayer();
        testStorage();
        testUndo();
        testSmartPlaylists();

        int[] sp = spotify.SpotifyTests.run();  // uses a fake local Spotify server, no internet needed
        passed += sp[0];
        failed += sp[1];

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    private static void check(boolean cond, String name) {
        if (cond) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    private static String join(Iterable<?> items) {
        StringBuilder sb = new StringBuilder();
        for (Object o : items) {
            if (sb.length() > 0) sb.append(",");
            sb.append(o);
        }
        return sb.toString();
    }

    private static void testDoublyLinkedList() {
        DoublyLinkedList<String> l = new DoublyLinkedList<>();
        check(l.isEmpty(), "DLL starts empty");
        l.addLast("b");
        l.addLast("c");
        l.addFirst("a");
        check(join(l).equals("a,b,c"), "DLL addFirst/addLast");
        l.insertAt(1, "x");
        check(join(l).equals("a,x,b,c"), "DLL insertAt middle");
        check(l.removeAt(1).equals("x"), "DLL removeAt returns item");
        check(join(l.reversed()).equals("c,b,a"), "DLL reversed iteration");
        l.move(0, 2);
        check(join(l).equals("b,c,a"), "DLL move front to back");
        l.move(2, 0);
        check(join(l).equals("a,b,c"), "DLL move back to front");
        check(l.indexOf("c") == 2 && l.indexOf("z") == -1, "DLL indexOf");
        l.addLast("a");
        check(l.removeAll("a") == 2 && join(l).equals("b,c"), "DLL removeAll");
        l.removeAt(1);
        l.removeAt(0);
        check(l.isEmpty() && !l.iterator().hasNext() && !l.reversed().iterator().hasNext(), "DLL empty after removes");
        boolean threw = false;
        try { l.get(0); } catch (IndexOutOfBoundsException e) { threw = true; }
        check(threw, "DLL get on empty throws");
    }

    private static void testQueue() {
        LinkedQueue<Integer> q = new LinkedQueue<>();
        for (int i = 1; i <= 3; i++) q.enqueue(i);
        check(q.peek() == 1 && q.size() == 3, "Queue peek/size");
        check(q.dequeue() == 1 && q.dequeue() == 2, "Queue FIFO order");
        q.enqueue(4);
        check(join(q).equals("3,4"), "Queue iteration after mixed ops");
        q.dequeue();
        q.dequeue();
        check(q.isEmpty(), "Queue empty");
        q.enqueue(5);
        check(q.peek() == 5, "Queue reusable after emptying");
    }

    private static void testStack() {
        LinkedStack<String> s = new LinkedStack<>();
        s.push("a");
        s.push("b");
        s.push("c");
        check(join(s).equals("c,b,a"), "Stack iterates top-down");
        check(s.pop().equals("c") && s.peek().equals("b"), "Stack LIFO");
        s.clear();
        boolean threw = false;
        try { s.pop(); } catch (java.util.NoSuchElementException e) { threw = true; }
        check(threw, "Stack pop on empty throws");
    }

    private static void testHashTable() {
        HashTable<String, Integer> h = new HashTable<>(4);
        for (int i = 0; i < 1000; i++) h.put("key" + i, i);
        check(h.size() == 1000, "HashTable size after 1000 puts");
        check(h.capacity() > 1000, "HashTable resized");
        boolean allFound = true;
        for (int i = 0; i < 1000; i++) if (h.get("key" + i) != i) allFound = false;
        check(allFound, "HashTable finds every key after resize");
        check(h.put("key5", 55) == 5 && h.get("key5") == 55 && h.size() == 1000, "HashTable replace");
        check(h.remove("key5") == 55 && !h.containsKey("key5") && h.size() == 999, "HashTable remove");
        check(h.remove("missing") == null, "HashTable remove missing");
        check(h.keys().size() == 999 && h.values().size() == 999, "HashTable keys/values");
        // negative hash codes must not crash
        HashTable<Integer, String> neg = new HashTable<>();
        neg.put(-7, "x");
        check("x".equals(neg.get(-7)), "HashTable handles negative hashCode");
    }

    private static void testBST() {
        SongBST t = new SongBST();
        String[] titles = {"Mango", "apple", "Banana", "cherry", "Apricot", "zebra", "Kiwi", "banana"};
        Song[] songs = new Song[titles.length];
        for (int i = 0; i < titles.length; i++) {
            songs[i] = new Song(i + 1, titles[i], "Artist", "", "", 100);
            t.insert(songs[i]);
        }
        check(t.size() == 8, "BST size (duplicate titles kept)");
        StringBuilder sb = new StringBuilder();
        for (Song s : t.inOrder()) sb.append(s.getTitle()).append(" ");
        check(sb.toString().trim().equals("apple Apricot Banana banana cherry Kiwi Mango zebra"), "BST in-order alphabetical: " + sb);
        check(t.startsWith("ap").size() == 2, "BST prefix 'ap'");
        check(t.startsWith("BAN").size() == 2, "BST prefix case-insensitive");
        check(t.startsWith("q").isEmpty(), "BST prefix no match");
        check(t.startsWith("").size() == 8, "BST empty prefix returns all");
        // remove a node with two children (root "Mango")
        check(t.remove(songs[0]), "BST remove root");
        check(t.size() == 7 && t.startsWith("mango").isEmpty(), "BST root gone");
        check(!t.remove(songs[0]), "BST remove twice returns false");
        for (Song s : songs) t.remove(s);
        check(t.isEmpty() && t.height() == 0, "BST empty after removing all");
    }

    private static void testLibrary() {
        MusicLibrary lib = new MusicLibrary();
        Song a = lib.addSong("Song A", "Band", "", "Rock", 200);
        Song b = lib.addSong("Song B", "band", "", "Rock", 180); // same artist, different case
        Song c = lib.addSong("Other", "Solo", "", "Pop", 150);
        check(a.getId() == 1 && c.getId() == 3, "Library assigns ids");
        check(lib.getSongsByArtist("BAND").size() == 2, "Library artist lookup case-insensitive");
        check(lib.searchTitle("song").size() == 2, "Library title search");
        Playlist p = lib.createPlaylist("Mix");
        p.add(a);
        p.add(b);
        p.add(a);
        boolean dup = false;
        try { lib.createPlaylist("mix"); } catch (IllegalArgumentException e) { dup = true; }
        check(dup, "Library rejects duplicate playlist names");
        lib.removeSong(a.getId());
        check(lib.getSong(1) == null && lib.songCount() == 2, "Library removeSong");
        check(p.size() == 1 && p.get(0).equals(b), "Removing a song removes it from playlists");
        check(lib.searchTitle("song a").isEmpty(), "Removed song gone from BST");
        Song d = lib.addSong("New", "X", "", "", 60);
        check(d.getId() == 4, "Ids are not reused");
        lib.renamePlaylist("mix", "Party");
        check(lib.getPlaylist("party") == p && lib.getPlaylist("mix") == null, "Rename playlist");
    }


    private static String ids(Playlist p) {
        StringBuilder sb = new StringBuilder();
        for (Song s : p.getSongs()) sb.append(s.getId()).append(' ');
        return sb.toString().trim();
    }

    private static void testUndo() {
        MusicLibrary lib = new MusicLibrary();
        UndoManager u = new UndoManager(lib);
        Song a = lib.addSong("Alpha", "X", "", "", 100);
        Song b = lib.addSong("Bravo", "Y", "", "", 100);
        Song c = lib.addSong("Charlie", "Y", "", "", 100, "spotify:track:CCC");
        Playlist p = lib.createPlaylist("Mix");
        p.add(a); p.add(b); p.add(c);
        Playlist q = lib.createPlaylist("Other");
        q.add(c); q.add(a);
        check(!u.canUndo() && u.undo() == null, "Undo with empty stack does nothing");

        // reorder edits
        Song[] before = p.snapshot();
        p.reverse();
        u.record(new UndoManager.PlaylistOrderEdit("Reverse Mix", p, before));
        check(ids(p).equals("3 2 1") && "Reverse Mix".equals(u.undoName()), "Edit recorded");
        check("Reverse Mix".equals(u.undo()) && ids(p).equals("1 2 3"), "Undo reverse");
        check(u.canRedo() && "Reverse Mix".equals(u.redo()) && ids(p).equals("3 2 1"), "Redo reverse");
        u.undo();
        before = p.snapshot();
        p.move(0, 2);
        u.record(new UndoManager.PlaylistOrderEdit("Move", p, before));
        check(!u.canRedo(), "New change clears the redo stack");
        u.undo();
        check(ids(p).equals("1 2 3"), "Undo move");

        // delete a song that is in two playlists, then undo
        UndoManager.Edit del = new UndoManager.DeleteSongsEdit(lib, new Song[]{c});
        lib.removeSong(c.getId());
        u.record(del);
        check(ids(p).equals("1 2") && ids(q).equals("1") && lib.getSong(3) == null, "Delete removes from playlists");
        u.undo();
        check(lib.getSong(3) == c && ids(p).equals("1 2 3") && ids(q).equals("3 1"), "Undo delete restores song and positions");
        check(lib.searchTitle("char").size() == 1 && lib.getSongsByArtist("y").size() == 2
                && lib.getSongBySpotifyUri("spotify:track:CCC") == c, "Undo delete restores BST, artist, and Spotify indexes");
        u.redo();
        check(lib.getSong(3) == null && ids(q).equals("1"), "Redo delete");
        u.undo();

        // playlists: create / rename / delete
        Playlist n = lib.createPlaylist("New");
        u.record(new UndoManager.CreatePlaylistEdit(n));
        u.undo();
        check(lib.getPlaylist("new") == null, "Undo create playlist");
        u.redo();
        check(lib.getPlaylist("new") == n, "Redo create playlist");
        lib.renamePlaylist("New", "Renamed");
        u.record(new UndoManager.RenamePlaylistEdit(n, "New"));
        u.undo();
        check(lib.getPlaylist("new") == n && lib.getPlaylist("renamed") == null, "Undo rename");
        u.redo();
        check(lib.getPlaylist("renamed") == n, "Redo rename");
        lib.deletePlaylist("Mix");
        u.record(new UndoManager.DeletePlaylistEdit(p));
        u.undo();
        check(lib.getPlaylist("mix") == p && ids(p).equals("1 2 3"), "Undo delete playlist keeps its songs");

        // conflict: name taken in the meantime -> clear error, stack unchanged
        lib.deletePlaylist("Mix");
        u.record(new UndoManager.DeletePlaylistEdit(p));
        lib.createPlaylist("Mix");
        int sizeBefore = u.undoSize();
        boolean conflict = false;
        try { u.undo(); } catch (IllegalStateException e) { conflict = e.getMessage().contains("already exists"); }
        check(conflict && u.undoSize() == sizeBefore && u.canUndo(), "Undo conflict is reported and kept on the stack");
        lib.deletePlaylist("Mix");
        u.undo();
        check(lib.getPlaylist("mix") == p, "Undo works after the conflict is resolved");

        // add song / link
        Song d = lib.addSong("Delta", "Z", "", "", 50);
        u.record(new UndoManager.AddSongEdit(d));
        u.undo();
        check(lib.getSong(d.getId()) == null && lib.searchTitle("delta").isEmpty(), "Undo add song");
        u.redo();
        check(lib.getSong(d.getId()) == d, "Redo add song");
        UndoManager.Edit link = new UndoManager.LinkSpotifyEdit(d, "spotify:track:DDD");
        lib.linkToSpotify(d, "spotify:track:DDD");
        u.record(link);
        u.undo();
        check(!d.isOnSpotify() && lib.getSongBySpotifyUri("spotify:track:DDD") == null, "Undo link");
        u.redo();
        check(lib.getSongBySpotifyUri("spotify:track:DDD") == d, "Redo link");

        // composite (like a Spotify import): new playlist + new songs + an existing song
        UndoManager.CompositeEdit imp = new UndoManager.CompositeEdit("Import Road Trip");
        Playlist rt = lib.createPlaylist("Road Trip");
        imp.add(new UndoManager.CreatePlaylistEdit(rt));
        Song[] order = rt.snapshot();
        Song e1 = lib.addOrGetSpotifyTrack("spotify:track:E1", "Echo", "E", "", 60);
        imp.add(new UndoManager.AddSongEdit(e1));
        rt.add(e1);
        rt.add(lib.addOrGetSpotifyTrack("spotify:track:CCC", "Charlie", "Y", "", 100)); // already in library
        imp.add(new UndoManager.PlaylistOrderEdit("Import", rt, order));
        u.record(imp);
        int songs = lib.songCount();
        u.undo();
        check(lib.getPlaylist("road trip") == null && lib.getSong(e1.getId()) == null
                && lib.getSong(c.getId()) == c && lib.songCount() == songs - 1, "Undo import removes only what it added");
        u.redo();
        check(lib.getPlaylist("road trip") == rt && rt.size() == 2 && rt.get(0) == e1, "Redo import");

        // player forgets songs that an undo removed
        Player pl = new Player();
        pl.play(rt, 0);
        pl.enqueue(e1);
        u.undo();
        pl.forgetSongsNotIn(lib);
        check(pl.getCurrent() == null && pl.getUpNext().isEmpty(), "Player forgets songs removed by undo");

        // the undo stack is capped so it can't grow forever
        UndoManager big = new UndoManager(lib);
        for (int i = 0; i < 205; i++) {
            final int k = i;
            big.record(new UndoManager.Edit() {
                public String description() { return "e" + k; }
                public void undo(MusicLibrary l) { }
                public void redo(MusicLibrary l) { }
            });
        }
        check(big.undoSize() == 200 && "e204".equals(big.undoName()), "Undo history keeps the newest 200");
        int count = 0;
        String last = null;
        while (big.canUndo()) { last = big.undo(); count++; }
        check(count == 200 && "e5".equals(last), "Oldest edits were the ones dropped");
    }


    private static void testSmartPlaylists() throws Exception {
        MusicLibrary lib = new MusicLibrary();
        Song a = lib.addSong("Zebra Song", "Queen", "", "Rock", 200);
        Song b = lib.addSong("Apple Song", "queen", "", "rock", 400);
        Song c = lib.addSong("Mango", "Dua Lipa", "", "Pop", 150);

        Playlist rock = lib.createSmartPlaylist("Rock", SmartRule.of(SmartRule.Type.GENRE, "ROCK"));
        check(rock.isSmart() && ids(rock).equals("2 1"), "Genre rule matches, case-insensitive, A-Z (" + ids(rock) + ")");
        Playlist queen = lib.createSmartPlaylist("Queen", SmartRule.of(SmartRule.Type.ARTIST, "Queen"));
        check(queen.size() == 2, "Artist rule");
        Playlist shortOnes = lib.createSmartPlaylist("Short", SmartRule.of(SmartRule.Type.SHORTER, "3:30"));
        check(ids(shortOnes).equals("3 1"), "Shorter-than rule");
        Playlist longOnes = lib.createSmartPlaylist("Long", SmartRule.of(SmartRule.Type.LONGER, "5:00"));
        check(ids(longOnes).equals("2"), "Longer-than rule");
        Playlist title = lib.createSmartPlaylist("A", SmartRule.of(SmartRule.Type.TITLE_STARTS, "ap"));
        check(ids(title).equals("2"), "Title-starts rule");
        Playlist sp = lib.createSmartPlaylist("On Spotify", SmartRule.of(SmartRule.Type.SPOTIFY, ""));
        check(sp.size() == 0, "Spotify rule, nothing linked yet");

        // updates automatically
        Song d = lib.addSong("Bohemian", "Queen", "", "Rock", 355);
        check(ids(rock).equals("2 4 1") && queen.size() == 3, "New song joins matching smart playlists");
        lib.linkToSpotify(c, "spotify:track:M");
        check(ids(sp).equals("3"), "Linking a song updates the Spotify playlist");
        lib.removeSong(a.getId());
        check(ids(rock).equals("2 4") && ids(shortOnes).equals("3"), "Deleted song leaves smart playlists");
        check(lib.genres().size() == 2, "Genre index");

        // bad rules give friendly messages
        boolean bad1 = false, bad2 = false;
        try { SmartRule.of(SmartRule.Type.GENRE, "  "); } catch (IllegalArgumentException e) { bad1 = true; }
        try { SmartRule.of(SmartRule.Type.SHORTER, "abc"); } catch (IllegalArgumentException e) { bad2 = e.getMessage().contains("3:30"); }
        check(bad1 && bad2, "Bad rule values are rejected with a clear message");
        check(SmartRule.of(SmartRule.Type.SHORTER, "3:30").describe().equals("Shorter than 3:30"), "Rule description");

        // change rule + undo / redo
        UndoManager u = new UndoManager(lib);
        SmartRule old = rock.getRule();
        lib.setSmartRule(rock, SmartRule.of(SmartRule.Type.GENRE, "Pop"));
        u.record(new UndoManager.SmartRuleEdit(rock, old));
        check(ids(rock).equals("3"), "Change rule refills");
        u.undo();
        check(ids(rock).equals("2 4") && rock.getRule().getText().equals("ROCK"), "Undo rule change");
        u.redo();
        check(ids(rock).equals("3"), "Redo rule change");
        // delete smart playlist, add a matching song, then undo the delete -> it's up to date
        lib.deletePlaylist("Queen");
        u.record(new UndoManager.DeletePlaylistEdit(queen));
        lib.addSong("Another One", "Queen", "", "Rock", 215);
        u.undo();
        check(lib.getPlaylist("queen") == queen && queen.size() == 3, "Undo delete brings the smart playlist back up to date");

        // save + load keeps rules, and playlists.csv doesn't list smart songs
        Path dir = Files.createTempDirectory("mpm-smart");
        new Storage(dir).save(lib);
        check(!Files.readString(dir.resolve("playlists.csv")).contains("Rock,"), "Smart songs aren't saved as a normal playlist");
        MusicLibrary loaded = new MusicLibrary();
        DoublyLinkedList<String> w = new Storage(dir).load(loaded);
        Playlist lr = loaded.getPlaylist("short");
        check(w.isEmpty() && lr != null && lr.isSmart() && lr.getRule().getSeconds() == 210 && lr.size() == shortOnes.size(),
                "Smart playlists load with their rules");
        check(loaded.getPlaylist("on spotify").size() == 1, "Spotify smart playlist reloads");
        Files.writeString(dir.resolve("smart_playlists.csv"), "name,rule,value\nOk,GENRE,Pop\nBad,NOPE,x\nEmpty,ARTIST,\n");
        MusicLibrary messy = new MusicLibrary();
        DoublyLinkedList<String> w2 = new Storage(dir).load(messy);
        check(messy.getPlaylist("ok") != null && w2.size() == 2, "Bad smart playlist lines are skipped with warnings");

        // player keeps its place when a smart playlist refills
        MusicLibrary lib2 = new MusicLibrary();
        lib2.addSong("B", "X", "", "Rock", 100);
        lib2.addSong("D", "X", "", "Rock", 100);
        Playlist r2 = lib2.createSmartPlaylist("R", SmartRule.of(SmartRule.Type.GENRE, "rock"));
        Player pl = new Player();
        pl.play(r2, 1); // D
        lib2.addSong("A", "X", "", "Rock", 100); // goes first, D moves to index 2
        pl.resync();
        check(pl.getPlaylistIndex() == 2 && pl.getCurrent().getTitle().equals("D"), "Player follows the song after a refill");
    }

    private static void testPlaylist() {
        Playlist p = new Playlist("T");
        for (int i = 1; i <= 5; i++) p.add(new Song(i, "S" + i, "A", "", "", 60));
        check(p.totalSeconds() == 300, "Playlist total length");
        p.reverse();
        check(p.get(0).getId() == 5 && p.get(4).getId() == 1, "Playlist reverse");
        p.shuffle(new Random(42));
        int sum = 0;
        for (Song s : p.getSongs()) sum += s.getId();
        check(p.size() == 5 && sum == 15, "Shuffle keeps every song");
        check(Song.formatTime(3725).equals("1:02:05") && Song.formatTime(65).equals("1:05"), "formatTime");
        check(Song.parseTime("3:45") == 225 && Song.parseTime("90") == 90, "parseTime");
    }

    private static void testPlayer() {
        Playlist p = new Playlist("P");
        Song s1 = new Song(1, "One", "A", "", "", 60);
        Song s2 = new Song(2, "Two", "A", "", "", 60);
        Song s3 = new Song(3, "Three", "A", "", "", 60);
        Song q = new Song(9, "Queued", "B", "", "", 60);
        p.add(s1);
        p.add(s2);
        p.add(s3);

        Player pl = new Player();
        check(pl.play(p, 0).equals(s1), "Player starts at chosen song");
        pl.enqueue(q);
        check(pl.next().equals(q), "Up Next plays before playlist");
        check(pl.next().equals(s2), "Then playlist continues");
        check(pl.previous().equals(q), "Previous goes back");
        check(pl.previous().equals(s1), "Previous again");
        check(pl.previous() == null && pl.getCurrent().equals(s1), "No history left");
        check(pl.next().equals(q), "Next goes forward again after Previous");
        check(pl.next().equals(s2), "Forward stack replays in order");
        check(pl.next().equals(s3), "Then back to playlist");
        check(pl.next() == null, "Stops at end without repeat");
        check(pl.previous().equals(s3), "Can go back after the end");

        Player r = new Player();
        r.setRepeat(true);
        r.play(p, 2);
        check(r.next().equals(s1), "Repeat wraps around");

        Player f = new Player();
        f.play(p, 0);
        f.enqueue(s2);
        f.forgetSong(s2);
        check(f.getUpNext().isEmpty(), "forgetSong removes from queue");
    }

    private static void testStorage() throws Exception {
        Path dir = Files.createTempDirectory("mpm-test");
        MusicLibrary lib = new MusicLibrary();
        Song a = lib.addSong("Hello, \"World\"", "Comma, Artist", "Alb", "Pop", 201);
        Song b = lib.addSong("Plain", "Someone", "", "", 59, "spotify:track:abc123");
        Playlist p = lib.createPlaylist("My, List");
        p.add(b);
        p.add(a);
        lib.createPlaylist("Empty One");
        new Storage(dir).save(lib);

        MusicLibrary loaded = new MusicLibrary();
        DoublyLinkedList<String> warnings = new Storage(dir).load(loaded);
        check(warnings.isEmpty(), "Storage loads without warnings: " + join(warnings));
        check(loaded.songCount() == 2, "Storage song count");
        Song la = loaded.getSong(a.getId());
        check(la != null && la.getTitle().equals("Hello, \"World\"") && la.getArtist().equals("Comma, Artist")
                && la.getDurationSeconds() == 201, "Storage keeps commas and quotes");
        Playlist lp = loaded.getPlaylist("my, list");
        check(lp != null && lp.size() == 2 && lp.get(0).getId() == b.getId(), "Storage keeps playlist order");
        check(loaded.getPlaylist("Empty One") != null, "Storage keeps empty playlists");
        check("spotify:track:abc123".equals(loaded.getSong(b.getId()).getSpotifyUri())
                && loaded.getSong(a.getId()).getSpotifyUri() == null
                && loaded.getSongBySpotifyUri("spotify:track:abc123") != null, "Storage keeps Spotify links");
        check(loaded.addSong("Next", "X", "", "", 10).getId() == 3, "Ids continue after load");

        // Bad lines are skipped with a warning instead of crashing
        Files.writeString(dir.resolve("library.csv"), "id,title,artist,album,genre,duration\n1,Ok,A,,,1:00\nbroken line\n2,Bad,B,,,xx\n");
        Files.writeString(dir.resolve("playlists.csv"), "playlist,songId\nL,1\nL,99\n");
        MusicLibrary messy = new MusicLibrary();
        DoublyLinkedList<String> w2 = new Storage(dir).load(messy);
        check(messy.songCount() == 1 && w2.size() == 3, "Storage skips bad lines (" + w2.size() + " warnings)");
    }
}
