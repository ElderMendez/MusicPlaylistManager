package ds;

import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * A LIFO stack built on singly linked nodes.
 * The player uses two of these (like a web browser's Back/Forward buttons):
 * one for recently played songs and one for songs to go "forward" to again.
 */
public class LinkedStack<T> implements Iterable<T> {

    private class Node {
        T data;
        Node next;

        Node(T data, Node next) {
            this.data = data;
            this.next = next;
        }
    }

    private Node top;
    private int size;

    /** O(1) */
    public void push(T item) {
        top = new Node(item, top);
        size++;
    }

    /** O(1) */
    public T pop() {
        if (top == null) throw new NoSuchElementException("Stack is empty");
        T d = top.data;
        top = top.next;
        size--;
        return d;
    }

    public T peek() {
        if (top == null) throw new NoSuchElementException("Stack is empty");
        return top.data;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    public void clear() {
        top = null;
        size = 0;
    }

    /** Iterates from the top of the stack down. */
    @Override
    public Iterator<T> iterator() {
        return new Iterator<T>() {
            Node cur = top;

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
