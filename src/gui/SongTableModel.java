package gui;

import ds.DoublyLinkedList;
import model.Song;

import javax.swing.table.AbstractTableModel;

/**
 * Feeds songs to the JTable. Each row also remembers the song's position in the
 * playlist being shown, so a filtered view can still play/move/remove the right song.
 */
class SongTableModel extends AbstractTableModel {

    static final int COL_NUM = 0, COL_TITLE = 1, COL_ARTIST = 2, COL_ALBUM = 3, COL_GENRE = 4, COL_TIME = 5, COL_SPOTIFY = 6;
    private static final String[] COLUMNS = {"#", "Title", "Artist", "Album", "Genre", "Time", ""};

    private Song[] songs = new Song[0];
    private int[] positions = new int[0];

    /** songs and their positions (0-based) in the playlist or list being shown. */
    void setRows(DoublyLinkedList<Song> list, DoublyLinkedList<Integer> pos) {
        songs = list.toArray(new Song[0]);
        positions = new int[songs.length];
        int i = 0;
        for (Integer p : pos) positions[i++] = p;
        fireTableDataChanged();
    }

    Song getSong(int row) {
        return songs[row];
    }

    int getPosition(int row) {
        return positions[row];
    }

    /** Finds the row showing playlist position pos, or -1. */
    int rowForPosition(int pos) {
        for (int r = 0; r < positions.length; r++) if (positions[r] == pos) return r;
        return -1;
    }

    @Override
    public int getRowCount() {
        return songs.length;
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int c) {
        return COLUMNS[c];
    }

    @Override
    public Object getValueAt(int row, int col) {
        Song s = songs[row];
        switch (col) {
            case COL_NUM: return positions[row] + 1;
            case COL_TITLE: return s.getTitle();
            case COL_ARTIST: return s.getArtist();
            case COL_ALBUM: return s.getAlbum();
            case COL_GENRE: return s.getGenre();
            case COL_TIME: return Song.formatTime(s.getDurationSeconds());
            case COL_SPOTIFY: return s.isOnSpotify();
            default: return "";
        }
    }
}
