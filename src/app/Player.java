package app;

import ds.LinkedQueue;
import ds.LinkedStack;
import model.Playlist;
import model.Song;

/**
 * Simulates playback (no real audio).
 *
 * Which song comes next?
 *   1. If you pressed Previous earlier, Next first goes "forward" again (forward stack).
 *   2. Otherwise, anything in the Up Next queue plays first (FIFO queue).
 *   3. Otherwise, the next song in the current playlist (doubly linked list).
 *
 * Previous pops the history stack, like a browser's Back button.
 */
public class Player {

    private Playlist playlist;     // what's playing, may be null
    private int playlistIndex = -1; // position of the last song taken from the playlist
    private Song current;
    private boolean repeat;

    private final LinkedQueue<Song> upNext = new LinkedQueue<>();
    private final LinkedStack<Song> history = new LinkedStack<>();
    private final LinkedStack<Song> forward = new LinkedStack<>();

    /** Starts playing a playlist at the given position. */
    public Song play(Playlist p, int startIndex) {
        if (p == null || p.size() == 0) throw new IllegalArgumentException("Playlist is empty");
        if (startIndex < 0 || startIndex >= p.size()) throw new IndexOutOfBoundsException("No song #" + (startIndex + 1));
        if (current != null) history.push(current);
        forward.clear();
        playlist = p;
        playlistIndex = startIndex;
        current = p.get(startIndex);
        return current;
    }

    /** Plays one song right now (from the library), without changing the playlist position. */
    public Song playSong(Song s) {
        if (current != null) history.push(current);
        forward.clear();
        current = s;
        return current;
    }

    /** Adds a song to the end of the Up Next queue. */
    public void enqueue(Song s) {
        upNext.enqueue(s);
    }

    /** Skips to the next song. Returns null if there is nothing left to play. */
    public Song next() {
        Song nextSong = null;
        if (!forward.isEmpty()) {
            nextSong = forward.pop();
        } else if (!upNext.isEmpty()) {
            nextSong = upNext.dequeue();
        } else if (playlist != null && playlist.size() > 0) {
            int i = playlistIndex + 1;
            if (i >= playlist.size()) {
                if (!repeat) return stopAtEnd();
                i = 0;
            }
            playlistIndex = i;
            nextSong = playlist.get(i);
        }
        if (nextSong == null) return stopAtEnd();
        if (current != null) history.push(current);
        current = nextSong;
        return current;
    }

    private Song stopAtEnd() {
        if (current != null) history.push(current);
        current = null;
        return null;
    }

    /** Goes back to the previously played song. Returns null if there is no history. */
    public Song previous() {
        if (history.isEmpty()) return null;
        if (current != null) forward.push(current);
        current = history.pop();
        return current;
    }

    /** Call this when a song is deleted from the library so the player never plays it. */
    public void forgetSong(Song s) {
        if (s.equals(current)) current = null;
        rebuildWithout(upNext, s);
        rebuildWithout(history, s);
        rebuildWithout(forward, s);
        if (playlist != null && playlistIndex >= playlist.size()) {
            playlistIndex = playlist.size() - 1;
        }
    }

    /**
     * After Undo/Redo, forgets any song that's no longer in the library
     * (checks the current song, Up Next, and both history stacks).
     */
    public void forgetSongsNotIn(MusicLibrary lib) {
        ds.DoublyLinkedList<Song> gone = new ds.DoublyLinkedList<>();
        if (current != null && lib.getSong(current.getId()) != current) gone.addLast(current);
        for (Song s : upNext) if (lib.getSong(s.getId()) != s) gone.addLast(s);
        for (Song s : history) if (lib.getSong(s.getId()) != s) gone.addLast(s);
        for (Song s : forward) if (lib.getSong(s.getId()) != s) gone.addLast(s);
        for (Song s : gone) forgetSong(s);
    }

    /** Call this when a playlist is deleted. */
    public void forgetPlaylist(Playlist p) {
        if (p == playlist) {
            playlist = null;
            playlistIndex = -1;
        }
    }

    private static void rebuildWithout(LinkedQueue<Song> q, Song s) {
        int n = q.size();
        for (int i = 0; i < n; i++) {
            Song x = q.dequeue();
            if (!x.equals(s)) q.enqueue(x);
        }
    }

    private static void rebuildWithout(LinkedStack<Song> st, Song s) {
        LinkedStack<Song> tmp = new LinkedStack<>();
        while (!st.isEmpty()) {
            Song x = st.pop();
            if (!x.equals(s)) tmp.push(x);
        }
        while (!tmp.isEmpty()) st.push(tmp.pop());
    }

    /**
     * Call this after the playing playlist is edited (songs removed, moved, shuffled)
     * so Next continues from wherever the current song is now.
     */
    public void resync() {
        if (playlist == null) return;
        if (current != null) {
            int i = playlist.getSongs().indexOf(current);
            if (i >= 0) {
                playlistIndex = i;
                return;
            }
        }
        if (playlistIndex >= playlist.size()) playlistIndex = playlist.size() - 1;
    }

    /** Removes the item at position i (0 = front) from the Up Next queue. */
    public void removeFromQueue(int i) {
        int n = upNext.size();
        for (int k = 0; k < n; k++) {
            Song x = upNext.dequeue();
            if (k != i) upNext.enqueue(x);
        }
    }

    public void clearQueue() {
        upNext.clear();
    }

    public Song getCurrent() { return current; }
    public Playlist getPlaylist() { return playlist; }
    public int getPlaylistIndex() { return playlistIndex; }
    public LinkedQueue<Song> getUpNext() { return upNext; }
    public LinkedStack<Song> getHistory() { return history; }
    public boolean isRepeat() { return repeat; }
    public void setRepeat(boolean repeat) { this.repeat = repeat; }
}
