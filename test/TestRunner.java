import app.MusicLibrary;
import app.Player;
import app.Storage;
import ds.DoublyLinkedList;
import ds.HashTable;
import ds.LinkedQueue;
import ds.LinkedStack;
import ds.SongBST;
import model.Playlist;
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
