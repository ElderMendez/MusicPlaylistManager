package app;

import ds.DoublyLinkedList;
import ds.HashTable;
import ds.SongBST;
import model.Playlist;
import model.SmartRule;
import model.Song;

/**
 * Holds every song plus all playlists, and keeps the indexes in sync:
 *   - songsById     (HashTable)  : find a song by its id in O(1) average
 *   - songsByArtist (HashTable -> DoublyLinkedList) : all songs by an artist
 *   - songsByTitle  (BST)        : alphabetical listing + prefix search
 *   - playlists     (HashTable)  : find a playlist by name (case-insensitive)
 *   - songsBySpotifyUri (HashTable) : avoids importing the same Spotify track twice
 *   - songsByGenre  (HashTable -> DoublyLinkedList) : all songs in a genre (used by smart playlists)
 */
public class MusicLibrary {

    private final HashTable<Integer, Song> songsById = new HashTable<>();
    private final HashTable<String, DoublyLinkedList<Song>> songsByArtist = new HashTable<>();
    private final SongBST songsByTitle = new SongBST();
    private final HashTable<String, Playlist> playlists = new HashTable<>();
    private final HashTable<String, Song> songsBySpotifyUri = new HashTable<>();
    private final HashTable<String, DoublyLinkedList<Song>> songsByGenre = new HashTable<>();
    private int nextId = 1;

    // ===================== Songs =====================

    /** Creates a new song with the next free id and adds it to every index. */
    public Song addSong(String title, String artist, String album, String genre, int durationSeconds) {
        return addSong(title, artist, album, genre, durationSeconds, null);
    }

    /** Same as above, but linked to a Spotify track (spotifyUri may be null). */
    public Song addSong(String title, String artist, String album, String genre, int durationSeconds,
                        String spotifyUri) {
        Song s = new Song(nextId, title, artist, album, genre, durationSeconds, spotifyUri);
        addExistingSong(s);
        return s;
    }

    /**
     * Adds a Spotify track to the library, or returns the song already linked to it.
     * Imported songs use the genre "Spotify" because Spotify doesn't give a genre per track.
     */
    public Song addOrGetSpotifyTrack(String uri, String title, String artist, String album, int durationSeconds) {
        Song existing = songsBySpotifyUri.get(uri);
        if (existing != null) return existing;
        return addSong(title, artist, album, "Spotify", durationSeconds, uri);
    }

    /** Links an existing library song to a Spotify track (or unlinks it if uri is null). */
    public void linkToSpotify(Song s, String uri) {
        Song other = uri == null ? null : songsBySpotifyUri.get(uri);
        if (other != null && !other.equals(s)) {
            throw new IllegalArgumentException("That Spotify track is already linked to " + other);
        }
        if (s.isOnSpotify()) songsBySpotifyUri.remove(s.getSpotifyUri());
        s.setSpotifyUri(uri);
        if (s.isOnSpotify()) songsBySpotifyUri.put(s.getSpotifyUri(), s);
        refreshSmartPlaylists(); // "Linked to Spotify" playlists change
    }

    public Song getSongBySpotifyUri(String uri) {
        return songsBySpotifyUri.get(uri);
    }

    /** Adds a song that already has an id (used when loading from a file). */
    public void addExistingSong(Song s) {
        if (songsById.containsKey(s.getId())) {
            throw new IllegalArgumentException("Duplicate song id " + s.getId());
        }
        if (s.isOnSpotify() && songsBySpotifyUri.containsKey(s.getSpotifyUri())) {
            throw new IllegalArgumentException("Spotify track already in library: " + s.getSpotifyUri());
        }
        if (s.isOnSpotify()) songsBySpotifyUri.put(s.getSpotifyUri(), s);
        songsById.put(s.getId(), s);
        String artistKey = s.getArtist().toLowerCase();
        DoublyLinkedList<Song> list = songsByArtist.get(artistKey);
        if (list == null) {
            list = new DoublyLinkedList<>();
            songsByArtist.put(artistKey, list);
        }
        list.addLast(s);
        songsByTitle.insert(s);
        if (!s.getGenre().isEmpty()) {
            String g = s.getGenre().toLowerCase();
            DoublyLinkedList<Song> gl = songsByGenre.get(g);
            if (gl == null) {
                gl = new DoublyLinkedList<>();
                songsByGenre.put(g, gl);
            }
            gl.addLast(s);
        }
        if (s.getId() >= nextId) nextId = s.getId() + 1;
        refreshSmartPlaylists();
    }

    /** Removes a song from the library, every index, and every playlist. */
    public Song removeSong(int id) {
        Song s = songsById.remove(id);
        if (s == null) return null;
        String artistKey = s.getArtist().toLowerCase();
        DoublyLinkedList<Song> list = songsByArtist.get(artistKey);
        if (list != null) {
            list.remove(s);
            if (list.isEmpty()) songsByArtist.remove(artistKey);
        }
        songsByTitle.remove(s);
        if (s.isOnSpotify()) songsBySpotifyUri.remove(s.getSpotifyUri());
        if (!s.getGenre().isEmpty()) {
            String g = s.getGenre().toLowerCase();
            DoublyLinkedList<Song> gl = songsByGenre.get(g);
            if (gl != null) {
                gl.remove(s);
                if (gl.isEmpty()) songsByGenre.remove(g);
            }
        }
        for (Playlist p : playlists.values()) {
            p.removeSong(s);
        }
        return s;
    }

    public Song getSong(int id) {
        return songsById.get(id);
    }

    public DoublyLinkedList<Song> getSongsByArtist(String artist) {
        DoublyLinkedList<Song> list = songsByArtist.get(artist.trim().toLowerCase());
        return list == null ? new DoublyLinkedList<>() : list;
    }

    public DoublyLinkedList<Song> searchTitle(String prefix) {
        return songsByTitle.startsWith(prefix.trim());
    }

    public DoublyLinkedList<Song> allSongsSorted() {
        return songsByTitle.inOrder();
    }

    /** Artist names (original capitalization), unsorted. */
    public DoublyLinkedList<String> artists() {
        DoublyLinkedList<String> out = new DoublyLinkedList<>();
        for (DoublyLinkedList<Song> list : songsByArtist.values()) {
            if (!list.isEmpty()) out.addLast(list.get(0).getArtist());
        }
        return out;
    }

    /** Genre names (original capitalization), unsorted. */
    public DoublyLinkedList<String> genres() {
        DoublyLinkedList<String> out = new DoublyLinkedList<>();
        for (DoublyLinkedList<Song> list : songsByGenre.values()) {
            if (!list.isEmpty()) out.addLast(list.get(0).getGenre());
        }
        return out;
    }

    public int spotifySongCount() {
        return songsBySpotifyUri.size();
    }

    public int songCount() {
        return songsById.size();
    }

    public int bstHeight() {
        return songsByTitle.height();
    }

    public int hashCapacity() {
        return songsById.capacity();
    }

    // ===================== Playlists =====================

    public Playlist createPlaylist(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Playlist name is required");
        String key = name.trim().toLowerCase();
        if (playlists.containsKey(key)) throw new IllegalArgumentException("A playlist named \"" + name.trim() + "\" already exists");
        Playlist p = new Playlist(name);
        playlists.put(key, p);
        return p;
    }

    /** Puts an existing Playlist object back (used by Undo/Redo). */
    public void addPlaylist(Playlist p) {
        String key = p.getName().toLowerCase();
        if (playlists.containsKey(key)) {
            throw new IllegalStateException("a playlist named \"" + p.getName() + "\" already exists");
        }
        playlists.put(key, p);
        if (p.isSmart()) refreshSmart(p); // the library may have changed while it was gone
    }

    public Playlist getPlaylist(String name) {
        return playlists.get(name.trim().toLowerCase());
    }

    public boolean deletePlaylist(String name) {
        return playlists.remove(name.trim().toLowerCase()) != null;
    }

    public void renamePlaylist(String oldName, String newName) {
        Playlist p = getPlaylist(oldName);
        if (p == null) throw new IllegalArgumentException("No playlist named \"" + oldName + "\"");
        String newKey = newName.trim().toLowerCase();
        if (!newKey.equals(oldName.trim().toLowerCase()) && playlists.containsKey(newKey)) {
            throw new IllegalArgumentException("A playlist named \"" + newName.trim() + "\" already exists");
        }
        playlists.remove(oldName.trim().toLowerCase());
        p.setName(newName);
        playlists.put(newKey, p);
    }

    // ===================== Smart playlists =====================

    /**
     * Every song matching the rule, A-Z by title.
     * Genre and artist rules jump straight to the matching songs through a hash table
     * instead of checking every song; title rules use the BST's prefix search.
     */
    public DoublyLinkedList<Song> matching(SmartRule rule) {
        DoublyLinkedList<Song> candidates;
        switch (rule.getType()) {
            case GENRE:
                candidates = songsByGenre.get(rule.getText().toLowerCase());
                break;
            case ARTIST:
                candidates = songsByArtist.get(rule.getText().toLowerCase());
                break;
            case SPOTIFY:
                candidates = songsBySpotifyUri.values();
                break;
            case TITLE_STARTS:
                return songsByTitle.startsWith(rule.getText()); // already A-Z
            default: { // length rules: check every song, in A-Z order
                DoublyLinkedList<Song> out = new DoublyLinkedList<>();
                for (Song s : songsByTitle.inOrder()) if (rule.matches(s)) out.addLast(s);
                return out;
            }
        }
        // Sort the hash table's matches A-Z with a small BST (a "tree sort")
        SongBST sorter = new SongBST();
        if (candidates != null) for (Song s : candidates) sorter.insert(s);
        return sorter.inOrder();
    }

    public Playlist createSmartPlaylist(String name, SmartRule rule) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Playlist name is required");
        if (rule == null) throw new IllegalArgumentException("Pick a rule.");
        String key = name.trim().toLowerCase();
        if (playlists.containsKey(key)) throw new IllegalArgumentException("A playlist named \"" + name.trim() + "\" already exists");
        Playlist p = new Playlist(name, rule);
        playlists.put(key, p);
        refreshSmart(p);
        return p;
    }

    /** Changes a smart playlist's rule and refills it. */
    public void setSmartRule(Playlist p, SmartRule rule) {
        if (!p.isSmart() || rule == null) throw new IllegalArgumentException("Not a smart playlist");
        p.setRule(rule);
        refreshSmart(p);
    }

    private void refreshSmart(Playlist p) {
        p.setSongs(matching(p.getRule()).toArray(new Song[0]));
    }

    /** Refills every smart playlist (called whenever songs are added or linked). */
    public void refreshSmartPlaylists() {
        for (Playlist p : playlists.values()) if (p.isSmart()) refreshSmart(p);
    }

    /** All playlists, sorted by name (simple insertion into a linked list). */
    public DoublyLinkedList<Playlist> allPlaylists() {
        DoublyLinkedList<Playlist> sorted = new DoublyLinkedList<>();
        for (Playlist p : playlists.values()) {
            int i = 0;
            for (Playlist q : sorted) {
                if (p.getName().compareToIgnoreCase(q.getName()) < 0) break;
                i++;
            }
            sorted.insertAt(i, p);
        }
        return sorted;
    }

    public int playlistCount() {
        return playlists.size();
    }
}
