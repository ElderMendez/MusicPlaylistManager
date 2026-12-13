package ds;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A generic doubly linked list built from scratch.
 * Used for playlists: songs can be added, removed, and reordered,
 * and the list can be walked forward or backward.
 */
public class DoublyLinkedList<T> implements Iterable<T> {

    private class Node {
        T data;
        Node prev;
        Node next;

        Node(T data) {
            this.data = data;
        }
    }

    private Node head;
    private Node tail;
    private int size;

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    /** Adds an item to the end of the list. O(1) */
    public void addLast(T item) {
        Node n = new Node(item);
        if (head == null) {
            head = tail = n;
        } else {
            tail.next = n;
            n.prev = tail;
            tail = n;
        }
        size++;
    }

    /** Adds an item to the front of the list. O(1) */
    public void addFirst(T item) {
        Node n = new Node(item);
        if (head == null) {
            head = tail = n;
        } else {
            n.next = head;
            head.prev = n;
            head = n;
        }
        size++;
    }

    /** Inserts an item so that it ends up at position index. O(n) */
    public void insertAt(int index, T item) {
        if (index < 0 || index > size) {
            throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size);
        }
        if (index == 0) {
            addFirst(item);
            return;
        }
        if (index == size) {
            addLast(item);
            return;
        }
        Node after = nodeAt(index);
        Node before = after.prev;
        Node n = new Node(item);
        n.prev = before;
        n.next = after;
        before.next = n;
        after.prev = n;
        size++;
    }

    public T get(int index) {
        return nodeAt(index).data;
    }

    /** Removes and returns the item at index. O(n) to find, O(1) to unlink. */
    public T removeAt(int index) {
        Node n = nodeAt(index);
        unlink(n);
        return n.data;
    }

    /** Removes the first occurrence of item (uses equals). Returns true if removed. */
    public boolean remove(T item) {
        for (Node cur = head; cur != null; cur = cur.next) {
            if (cur.data == null ? item == null : cur.data.equals(item)) {
                unlink(cur);
                return true;
            }
        }
        return false;
    }

    /** Removes every occurrence of item. Returns how many were removed. */
    public int removeAll(T item) {
        int removed = 0;
        Node cur = head;
        while (cur != null) {
            Node next = cur.next;
            if (cur.data == null ? item == null : cur.data.equals(item)) {
                unlink(cur);
                removed++;
            }
            cur = next;
        }
        return removed;
    }

    public int indexOf(T item) {
        int i = 0;
        for (Node cur = head; cur != null; cur = cur.next, i++) {
            if (cur.data == null ? item == null : cur.data.equals(item)) {
                return i;
            }
        }
        return -1;
    }

    /** Moves the item at position from to position to, keeping the order of everything else. */
    public void move(int from, int to) {
        if (to < 0 || to >= size) {
            throw new IndexOutOfBoundsException("Index: " + to + ", Size: " + size);
        }
        if (from == to) {
            nodeAt(from); // still validates from
            return;
        }
        T item = removeAt(from);
        insertAt(to, item);
    }

    public void clear() {
        head = tail = null;
        size = 0;
    }

    /** Copies the list into an array (front to back). */
    @SuppressWarnings("unchecked")
    public T[] toArray(T[] template) {
        T[] arr = (T[]) java.lang.reflect.Array.newInstance(
                template.getClass().getComponentType(), size);
        int i = 0;
        for (Node cur = head; cur != null; cur = cur.next) {
            arr[i++] = cur.data;
        }
        return arr;
    }

    /** Walks the list from the tail back to the head. */
    public Iterable<T> reversed() {
        return () -> new Iterator<T>() {
            Node cur = tail;

            public boolean hasNext() {
                return cur != null;
            }

            public T next() {
                if (cur == null) throw new NoSuchElementException();
                T d = cur.data;
                cur = cur.prev;
                return d;
            }
        };
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            Node cur = head;

            public boolean hasNext() {
                return cur != null;
            }

            public T next() {
                if (cur == null) throw new NoSuchElementException();
                T d = cur.data;
                cur = cur.next;
                return d;
            }
        };
    }

    // ----- helpers -----

    /** Finds the node at index, starting from whichever end is closer. */
    private Node nodeAt(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size);
        }
        Node cur;
        if (index < size / 2) {
            cur = head;
            for (int i = 0; i < index; i++) cur = cur.next;
        } else {
            cur = tail;
            for (int i = size - 1; i > index; i--) cur = cur.prev;
        }
        return cur;
    }

    private void unlink(Node n) {
        if (n.prev == null) head = n.next; else n.prev.next = n.next;
        if (n.next == null) tail = n.prev; else n.next.prev = n.prev;
        n.prev = n.next = null;
        size--;
    }
}
