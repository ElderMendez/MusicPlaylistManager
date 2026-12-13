package app;

import ds.DoublyLinkedList;
import ds.LinkedStack;
import model.Playlist;
import model.SmartRule;
import model.Song;

/**
 * Undo / Redo built from two stacks (our own LinkedStack):
 *
 *   record(edit): push onto the undo stack and clear the redo stack
 *                 (a new change makes the old "future" impossible)
 *   undo():       pop from undo, reverse it, push onto redo
 *   redo():       pop from redo, apply it again, push onto undo
 *
 * Each Edit knows how to reverse itself. Most edits store "before" and "after"
 * copies of a playlist's order, so undoing just puts the old order back.
 */
public class UndoManager {

    /** One change that can be undone and redone. */
    public interface Edit {
        String description();

        void undo(MusicLibrary lib);

        void redo(MusicLibrary lib);
    }

    private static final int MAX_UNDO = 200;

    private final MusicLibrary lib;
    private final LinkedStack<Edit> undoStack = new LinkedStack<>();
    private final LinkedStack<Edit> redoStack = new LinkedStack<>();

    public UndoManager(MusicLibrary lib) {
        this.lib = lib;
    }

    /** Call this right after making a change. */
    public void record(Edit e) {
        if (e == null) return;
        undoStack.push(e);
        redoStack.clear();
        if (undoStack.size() > MAX_UNDO) dropOldest();
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    /** What Undo would undo, like "Shuffle Gym" (or null). */
    public String undoName() {
        return undoStack.isEmpty() ? null : undoStack.peek().description();
    }

    public String redoName() {
        return redoStack.isEmpty() ? null : redoStack.peek().description();
    }

    public int undoSize() {
        return undoStack.size();
    }

    public int redoSize() {
        return redoStack.size();
    }

    /**
     * Undoes the most recent change and returns its description.
     * If it can't be undone (for example a name is now taken), it stays on the stack
     * and an IllegalStateException explains why.
     */
    public String undo() {
        if (undoStack.isEmpty()) return null;
        Edit e = undoStack.pop();
        try {
            e.undo(lib);
        } catch (RuntimeException ex) {
            undoStack.push(e);
            throw new IllegalStateException("Can't undo \"" + e.description() + "\": " + ex.getMessage());
        }
        redoStack.push(e);
        return e.description();
    }

    public String redo() {
        if (redoStack.isEmpty()) return null;
        Edit e = redoStack.pop();
        try {
            e.redo(lib);
        } catch (RuntimeException ex) {
            redoStack.push(e);
            throw new IllegalStateException("Can't redo \"" + e.description() + "\": " + ex.getMessage());
        }
        undoStack.push(e);
        return e.description();
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }

    /** Keeps memory in check: removes the bottom (oldest) item of the undo stack. */
    private void dropOldest() {
        LinkedStack<Edit> tmp = new LinkedStack<>();
        while (!undoStack.isEmpty()) tmp.push(undoStack.pop()); // reversed: oldest on top
        tmp.pop();                                              // throw away the oldest
        while (!tmp.isEmpty()) undoStack.push(tmp.pop());
    }

    // =====================================================================
    //  The kinds of edits
    // =====================================================================

    /** Any change to a playlist's songs: add, remove, move, shuffle, reverse. */
    public static class PlaylistOrderEdit implements Edit {
        private final String name;
        private final Playlist playlist;
        private final Song[] before;
        private final Song[] after;

        /** before = playlist.snapshot() taken before the change; the "after" is taken now. */
        public PlaylistOrderEdit(String name, Playlist playlist, Song[] before) {
            this.name = name;
            this.playlist = playlist;
            this.before = before;
            this.after = playlist.snapshot();
        }

        public String description() { return name; }

        public void undo(MusicLibrary lib) { playlist.setSongs(before); }

        public void redo(MusicLibrary lib) { playlist.setSongs(after); }
    }

    public static class CreatePlaylistEdit implements Edit {
        private final Playlist playlist;

        public CreatePlaylistEdit(Playlist p) { playlist = p; }

        public String description() { return "Create playlist " + playlist.getName(); }

        public void undo(MusicLibrary lib) { lib.deletePlaylist(playlist.getName()); }

        public void redo(MusicLibrary lib) { lib.addPlaylist(playlist); }
    }

    public static class DeletePlaylistEdit implements Edit {
        private final Playlist playlist;

        public DeletePlaylistEdit(Playlist p) { playlist = p; }

        public String description() { return "Delete playlist " + playlist.getName(); }

        public void undo(MusicLibrary lib) { lib.addPlaylist(playlist); }

        public void redo(MusicLibrary lib) { lib.deletePlaylist(playlist.getName()); }
    }

    public static class RenamePlaylistEdit implements Edit {
        private final Playlist playlist;
        private final String oldName;
        private final String newName;

        public RenamePlaylistEdit(Playlist p, String oldName) {
            this.playlist = p;
            this.oldName = oldName;
            this.newName = p.getName();
        }

        public String description() { return "Rename " + oldName + " to " + newName; }

        public void undo(MusicLibrary lib) { lib.renamePlaylist(playlist.getName(), oldName); }

        public void redo(MusicLibrary lib) { lib.renamePlaylist(playlist.getName(), newName); }
    }

    /** A song that was added to the library (it isn't in any playlist yet). */
    public static class AddSongEdit implements Edit {
        private final Song song;

        public AddSongEdit(Song s) { song = s; }

        public String description() { return "Add " + song.getTitle(); }

        public void undo(MusicLibrary lib) { lib.removeSong(song.getId()); }

        public void redo(MusicLibrary lib) { lib.addExistingSong(song); }
    }

    /**
     * Deleting songs also removes them from every playlist, so this remembers the
     * order of every playlist that contained them. Create it BEFORE deleting.
     */
    public static class DeleteSongsEdit implements Edit {
        private final Song[] songs;
        private final Playlist[] playlists;
        private final Song[][] orders;

        public DeleteSongsEdit(MusicLibrary lib, Song[] songs) {
            this.songs = songs.clone();
            DoublyLinkedList<Playlist> affected = new DoublyLinkedList<>();
            for (Playlist p : lib.allPlaylists()) {
                for (Song s : songs) {
                    if (p.getSongs().indexOf(s) >= 0) {
                        affected.addLast(p);
                        break;
                    }
                }
            }
            playlists = affected.toArray(new Playlist[0]);
            orders = new Song[playlists.length][];
            for (int i = 0; i < playlists.length; i++) orders[i] = playlists[i].snapshot();
        }

        public String description() {
            return songs.length == 1 ? "Delete " + songs[0].getTitle() : "Delete " + songs.length + " songs";
        }

        public void undo(MusicLibrary lib) {
            for (Song s : songs) lib.addExistingSong(s);
            for (int i = 0; i < playlists.length; i++) playlists[i].setSongs(orders[i]);
        }

        public void redo(MusicLibrary lib) {
            for (Song s : songs) lib.removeSong(s.getId());
        }
    }

    public static class SmartRuleEdit implements Edit {
        private final Playlist playlist;
        private final SmartRule oldRule;
        private final SmartRule newRule;

        /** Create it AFTER changing the rule. */
        public SmartRuleEdit(Playlist p, SmartRule oldRule) {
            this.playlist = p;
            this.oldRule = oldRule;
            this.newRule = p.getRule();
        }

        public String description() { return "Change rule of " + playlist.getName(); }

        public void undo(MusicLibrary lib) { lib.setSmartRule(playlist, oldRule); }

        public void redo(MusicLibrary lib) { lib.setSmartRule(playlist, newRule); }
    }

    public static class LinkSpotifyEdit implements Edit {
        private final Song song;
        private final String oldUri;
        private final String newUri;

        /** Create it BEFORE changing the link. */
        public LinkSpotifyEdit(Song s, String newUri) {
            this.song = s;
            this.oldUri = s.getSpotifyUri();
            this.newUri = newUri;
        }

        public String description() { return "Link " + song.getTitle() + " to Spotify"; }

        public void undo(MusicLibrary lib) { lib.linkToSpotify(song, oldUri); }

        public void redo(MusicLibrary lib) { lib.linkToSpotify(song, newUri); }
    }

    /** Several edits that undo and redo together (like a Spotify import). */
    public static class CompositeEdit implements Edit {
        private final String name;
        private final DoublyLinkedList<Edit> parts = new DoublyLinkedList<>();

        public CompositeEdit(String name) { this.name = name; }

        public void add(Edit e) { parts.addLast(e); }

        public boolean isEmpty() { return parts.isEmpty(); }

        public String description() { return name; }

        public void undo(MusicLibrary lib) {
            for (Edit e : parts.reversed()) e.undo(lib); // last change first
        }

        public void redo(MusicLibrary lib) {
            for (Edit e : parts) e.redo(lib);
        }
    }
}
