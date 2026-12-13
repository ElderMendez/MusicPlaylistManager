package model;

import ds.DoublyLinkedList;

import java.util.Random;

/**
 * A named, ordered list of songs, stored in a doubly linked list.
 * A smart playlist also has a rule: the library fills it with every song that
 * matches (A-Z), and you can't edit its songs by hand.
 */
public class Playlist {

    private String name;
    private final DoublyLinkedList<Song> songs = new DoublyLinkedList<>();
    private SmartRule rule; // null for a normal playlist

    public Playlist(String name) {
        setName(name);
    }

    public Playlist(String name, SmartRule rule) {
        setName(name);
        this.rule = rule;
    }

    public boolean isSmart() {
        return rule != null;
    }

    public SmartRule getRule() {
        return rule;
    }

    /** Only MusicLibrary should call this, so it can refill the playlist right after. */
    public void setRule(SmartRule rule) {
        this.rule = rule;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Playlist name is required");
        this.name = name.trim();
    }

    public DoublyLinkedList<Song> getSongs() {
        return songs;
    }

    public int size() {
        return songs.size();
    }

    public Song get(int index) {
        return songs.get(index);
    }

    public void add(Song song) {
        songs.addLast(song);
    }

    public void insert(int index, Song song) {
        songs.insertAt(index, song);
    }

    public Song removeAt(int index) {
        return songs.removeAt(index);
    }

    /** Removes every copy of this song (used when a song is deleted from the library). */
    public int removeSong(Song song) {
        return songs.removeAll(song);
    }

    public void move(int from, int to) {
        songs.move(from, to);
    }

    /** A copy of the current song order (used by Undo/Redo). */
    public Song[] snapshot() {
        return songs.toArray(new Song[0]);
    }

    /** Replaces the songs with the given order (used by Undo/Redo). */
    public void setSongs(Song[] order) {
        songs.clear();
        for (Song s : order) songs.addLast(s);
    }

    public int totalSeconds() {
        int total = 0;
        for (Song s : songs) total += s.getDurationSeconds();
        return total;
    }

    /** Shuffles the playlist with the Fisher-Yates algorithm. */
    public void shuffle(Random rng) {
        Song[] arr = songs.toArray(new Song[0]);
        for (int i = arr.length - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            Song tmp = arr[i];
            arr[i] = arr[j];
            arr[j] = tmp;
        }
        songs.clear();
        for (Song s : arr) songs.addLast(s);
    }

    /** Reverses the playlist by walking the doubly linked list backward. */
    public void reverse() {
        DoublyLinkedList<Song> copy = new DoublyLinkedList<>();
        for (Song s : songs.reversed()) copy.addLast(s);
        songs.clear();
        for (Song s : copy) songs.addLast(s);
    }

    @Override
    public String toString() {
        return String.format("%s (%d songs, %s)%s", name, size(), Song.formatTime(totalSeconds()),
                isSmart() ? "  [smart: " + rule.describe() + "]" : "");
    }
}
