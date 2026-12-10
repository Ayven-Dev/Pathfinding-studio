package com.pathfinding.algorithms;

import java.util.Arrays;
import java.util.NoSuchElementException;

/**
 * Tas binaire min dont les éléments sont des entiers de {@code [0, capacity)}, chacun présent au plus une fois.
 * Contrairement à {@link java.util.PriorityQueue}, il sait baisser la priorité d'un élément déjà présent :
 * A* n'a donc jamais de doublon périmé à écarter.
 */
final class IndexedMinHeap {

    private static final int ABSENT = -1;

    private final int[] heap;      // heap[i] = élément à la position i ; la racine est en 1
    private final int[] pos;       // pos[node] = position de l'élément dans le tas, ABSENT s'il n'y est pas
    private final double[] keys;   // keys[node] = priorité de l'élément
    private int size;

    IndexedMinHeap(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity >= 1");
        heap = new int[capacity + 1];
        pos = new int[capacity];
        keys = new double[capacity];
        Arrays.fill(pos, ABSENT);
    }

    boolean isEmpty() { return size == 0; }
    int size()        { return size; }

    boolean contains(int node) { return pos[node] != ABSENT; }

    void insert(int node, double key) {
        if (contains(node)) {
            throw new IllegalStateException("Nœud " + node + " déjà dans le tas (utiliser decreaseKey)");
        }
        size++;
        heap[size] = node;
        pos[node] = size;
        keys[node] = key;
        siftUp(size);
    }

    void decreaseKey(int node, double newKey) {
        keys[node] = newKey;
        siftUp(pos[node]);
    }

    int extractMin() {
        if (size == 0) throw new NoSuchElementException("Tas vide");
        int min = heap[1];
        swap(1, size);
        pos[min] = ABSENT;
        size--;
        siftDown(1);
        return min;
    }

    private void siftUp(int i) {
        while (i > 1 && keys[heap[i]] < keys[heap[i / 2]]) {
            swap(i, i / 2);
            i /= 2;
        }
    }

    private void siftDown(int i) {
        while (2 * i <= size) {
            int child = 2 * i;
            if (child < size && keys[heap[child + 1]] < keys[heap[child]]) child++;
            if (keys[heap[i]] <= keys[heap[child]]) break;
            swap(i, child);
            i = child;
        }
    }

    private void swap(int i, int j) {
        int a = heap[i], b = heap[j];
        heap[i] = b;
        heap[j] = a;
        pos[b] = i;
        pos[a] = j;
    }
}
