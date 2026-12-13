package ds;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A FIFO queue built on singly linked nodes.
 * Used for the "Up Next" queue: songs play in the order they were queued.
 */
public class LinkedQueue<T> implements Iterable<T> {

    private class Node {
        T data;
        Node next;

        Node(T data) {
            this.data = data;
        }
    }

    private Node front;
    private Node back;
    private int size;

    /** Adds to the back. O(1) */
    public void enqueue(T item) {
        Node n = new Node(item);
        if (back == null) {
            front = back = n;
        } else {
            back.next = n;
            back = n;
        }
        size++;
    }

    /** Removes from the front. O(1) */
    public T dequeue() {
        if (front == null) throw new NoSuchElementException("Queue is empty");
        T d = front.data;
        front = front.next;
        if (front == null) back = null;
        size--;
        return d;
    }

    public T peek() {
        if (front == null) throw new NoSuchElementException("Queue is empty");
        return front.data;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    public void clear() {
        front = back = null;
        size = 0;
    }

    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            Node cur = front;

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
}
