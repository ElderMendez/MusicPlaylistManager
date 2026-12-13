package ds;

import model.Song;

/**
 * A binary search tree of songs ordered by title (case-insensitive), then by id
 * so that two songs with the same title can both be stored.
 *
 * Used to list the library in alphabetical order (in-order traversal)
 * and to find every song whose title starts with some text (prefix search).
 */
public class SongBST {

    private static class Node {
        Song song;
        Node left;
        Node right;

        Node(Song song) {
            this.song = song;
        }
    }

    private Node root;
    private int size;

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    private static int compare(Song a, Song b) {
        int c = a.getTitle().compareToIgnoreCase(b.getTitle());
        return c != 0 ? c : Integer.compare(a.getId(), b.getId());
    }

    public void insert(Song song) {
        root = insert(root, song);
    }

    private Node insert(Node node, Song song) {
        if (node == null) {
            size++;
            return new Node(song);
        }
        int c = compare(song, node.song);
        if (c < 0) node.left = insert(node.left, song);
        else if (c > 0) node.right = insert(node.right, song);
        // c == 0 means this exact song is already in the tree: do nothing
        return node;
    }

    public boolean remove(Song song) {
        int before = size;
        root = remove(root, song);
        return size < before;
    }

    private Node remove(Node node, Song song) {
        if (node == null) return null;
        int c = compare(song, node.song);
        if (c < 0) {
            node.left = remove(node.left, song);
        } else if (c > 0) {
            node.right = remove(node.right, song);
        } else {
            size--;
            // Case 1 and 2: zero or one child
            if (node.left == null) return node.right;
            if (node.right == null) return node.left;
            // Case 3: two children -> replace with in-order successor
            Node succ = node.right;
            while (succ.left != null) succ = succ.left;
            node.song = succ.song;
            size++; // the recursive call below will decrement again
            node.right = remove(node.right, succ.song);
        }
        return node;
    }

    /** All songs in alphabetical order by title. */
    public DoublyLinkedList<Song> inOrder() {
        DoublyLinkedList<Song> out = new DoublyLinkedList<>();
        inOrder(root, out);
        return out;
    }

    private void inOrder(Node node, DoublyLinkedList<Song> out) {
        if (node == null) return;
        inOrder(node.left, out);
        out.addLast(node.song);
        inOrder(node.right, out);
    }

    /**
     * All songs whose title starts with prefix (case-insensitive), alphabetically.
     * Skips subtrees that can't contain a match, so it doesn't visit the whole tree.
     */
    public DoublyLinkedList<Song> startsWith(String prefix) {
        DoublyLinkedList<Song> out = new DoublyLinkedList<>();
        startsWith(root, prefix.toLowerCase(), out);
        return out;
    }

    private void startsWith(Node node, String prefix, DoublyLinkedList<Song> out) {
        if (node == null) return;
        String title = node.song.getTitle().toLowerCase();
        // Shorten the title to the prefix length so we can compare "ranges"
        String cut = title.length() > prefix.length() ? title.substring(0, prefix.length()) : title;
        int c = cut.compareTo(prefix);
        if (c >= 0) startsWith(node.left, prefix, out);   // matches may be to the left
        if (title.startsWith(prefix)) out.addLast(node.song);
        if (c <= 0) startsWith(node.right, prefix, out);  // matches may be to the right
    }

    /** Height of the tree (empty tree = 0). Shown in the stats screen. */
    public int height() {
        return height(root);
    }

    private int height(Node node) {
        if (node == null) return 0;
        return 1 + Math.max(height(node.left), height(node.right));
    }
}
