package ds;

/**
 * A hash table using separate chaining, built from scratch.
 * Used for O(1) average lookups: songs by ID, songs by artist, playlists by name.
 * The table doubles in size when the load factor goes over 0.75.
 */
public class HashTable<K, V> {

    private static class Entry<K, V> {
        final K key;
        V value;
        Entry<K, V> next;

        Entry(K key, V value, Entry<K, V> next) {
            this.key = key;
            this.value = value;
            this.next = next;
        }
    }

    private static final double MAX_LOAD = 0.75;

    private Entry<K, V>[] buckets;
    private int size;

    public HashTable() {
        this(16);
    }

    @SuppressWarnings("unchecked")
    public HashTable(int capacity) {
        buckets = (Entry<K, V>[]) new Entry[Math.max(4, capacity)];
    }

    private int indexFor(K key, int length) {
        // Math.floorMod keeps the index non-negative even for negative hash codes
        return Math.floorMod(key.hashCode(), length);
    }

    /** Inserts or replaces. Returns the old value, or null. */
    public V put(K key, V value) {
        if (key == null) throw new IllegalArgumentException("Key cannot be null");
        int i = indexFor(key, buckets.length);
        for (Entry<K, V> e = buckets[i]; e != null; e = e.next) {
            if (e.key.equals(key)) {
                V old = e.value;
                e.value = value;
                return old;
            }
        }
        buckets[i] = new Entry<>(key, value, buckets[i]);
        size++;
        if ((double) size / buckets.length > MAX_LOAD) {
            resize();
        }
        return null;
    }

    public V get(K key) {
        if (key == null) return null;
        for (Entry<K, V> e = buckets[indexFor(key, buckets.length)]; e != null; e = e.next) {
            if (e.key.equals(key)) return e.value;
        }
        return null;
    }

    public boolean containsKey(K key) {
        if (key == null) return false;
        for (Entry<K, V> e = buckets[indexFor(key, buckets.length)]; e != null; e = e.next) {
            if (e.key.equals(key)) return true;
        }
        return false;
    }

    /** Removes the key. Returns its value, or null if it wasn't there. */
    public V remove(K key) {
        if (key == null) return null;
        int i = indexFor(key, buckets.length);
        Entry<K, V> prev = null;
        for (Entry<K, V> e = buckets[i]; e != null; prev = e, e = e.next) {
            if (e.key.equals(key)) {
                if (prev == null) buckets[i] = e.next; else prev.next = e.next;
                size--;
                return e.value;
            }
        }
        return null;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int capacity() {
        return buckets.length;
    }

    /** Returns all keys (in no particular order). */
    public DoublyLinkedList<K> keys() {
        DoublyLinkedList<K> list = new DoublyLinkedList<>();
        for (Entry<K, V> head : buckets) {
            for (Entry<K, V> e = head; e != null; e = e.next) {
                list.addLast(e.key);
            }
        }
        return list;
    }

    /** Returns all values (in no particular order). */
    public DoublyLinkedList<V> values() {
        DoublyLinkedList<V> list = new DoublyLinkedList<>();
        for (Entry<K, V> head : buckets) {
            for (Entry<K, V> e = head; e != null; e = e.next) {
                list.addLast(e.value);
            }
        }
        return list;
    }

    @SuppressWarnings("unchecked")
    private void resize() {
        Entry<K, V>[] old = buckets;
        buckets = (Entry<K, V>[]) new Entry[old.length * 2];
        for (Entry<K, V> head : old) {
            Entry<K, V> e = head;
            while (e != null) {
                Entry<K, V> next = e.next;
                int i = indexFor(e.key, buckets.length);
                e.next = buckets[i];
                buckets[i] = e;
                e = next;
            }
        }
    }
}
