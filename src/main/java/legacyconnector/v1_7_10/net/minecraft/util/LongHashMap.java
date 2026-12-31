package legacyconnector.v1_7_10.net.minecraft.util;

/** 1.7.10's map keyed by longs (chunk coordinates, block positions): chains of entries in a table that doubles when it is three quarters full. */
public class LongHashMap {
    private transient Entry[] hashArray = new Entry[16];
    private transient int numHashElements;
    private int capacity = 12;
    private final float percentUseable = 0.75F;
    private volatile transient int modCount;

    private static int getHashedKey(long key) {
        return hash((int) (key ^ key >>> 32));
    }

    private static int hash(int h) {
        h ^= h >>> 20 ^ h >>> 12;
        return h ^ h >>> 7 ^ h >>> 4;
    }

    private static int getHashIndex(int hash, int length) {
        return hash & length - 1;
    }

    public int getNumHashElements() {
        return numHashElements;
    }

    public Object getValueByKey(long key) {
        Entry e = getEntry(key);
        return e == null ? null : e.value;
    }

    public boolean containsItem(long key) {
        return getEntry(key) != null;
    }

    final Entry getEntry(long key) {
        Entry[] table = hashArray;
        for (Entry e = table[getHashIndex(getHashedKey(key), table.length)]; e != null; e = e.nextEntry) if (e.key == key) return e;
        return null;
    }

    public void add(long key, Object value) {
        int hash = getHashedKey(key);
        int index = getHashIndex(hash, hashArray.length);
        for (Entry e = hashArray[index]; e != null; e = e.nextEntry) {
            if (e.key == key) {
                e.value = value;
                return;
            }
        }
        modCount++;
        createKey(hash, key, value, index);
    }

    private void resizeTable(int length) {
        if (hashArray.length == 1 << 30) {
            capacity = Integer.MAX_VALUE;
            return;
        }
        Entry[] table = new Entry[length];
        copyHashTableTo(table);
        hashArray = table;
        capacity = (int) (length * percentUseable);
    }

    private void copyHashTableTo(Entry[] to) {
        Entry[] from = hashArray;
        for (int i = 0; i < from.length; i++) {
            Entry e = from[i];
            if (e == null) continue;
            from[i] = null;
            do {
                Entry next = e.nextEntry;
                int index = getHashIndex(e.hash, to.length);
                e.nextEntry = to[index];
                to[index] = e;
                e = next;
            } while (e != null);
        }
    }

    public Object remove(long key) {
        Entry e = removeKey(key);
        return e == null ? null : e.value;
    }

    final Entry removeKey(long key) {
        int index = getHashIndex(getHashedKey(key), hashArray.length);
        Entry before = hashArray[index];
        Entry e = before;
        while (e != null) {
            Entry next = e.nextEntry;
            if (e.key == key) {
                modCount++;
                numHashElements--;
                if (before == e) hashArray[index] = next;
                else before.nextEntry = next;
                return e;
            }
            before = e;
            e = next;
        }
        return null;
    }

    private void createKey(int hash, long key, Object value, int index) {
        hashArray[index] = new Entry(hash, key, value, hashArray[index]);
        if (numHashElements++ >= capacity) resizeTable(2 * hashArray.length);
    }

    static class Entry {
        final long key;
        Object value;
        Entry nextEntry;
        final int hash;

        Entry(int hash, long key, Object value, Entry next) {
            this.value = value;
            this.nextEntry = next;
            this.key = key;
            this.hash = hash;
        }

        public final long getKey() {
            return key;
        }

        public final Object getValue() {
            return value;
        }

        @Override
        public final boolean equals(Object o) {
            return o instanceof Entry other && key == other.key && java.util.Objects.equals(value, other.value);
        }

        @Override
        public final int hashCode() {
            return getHashedKey(key);
        }

        @Override
        public final String toString() {
            return key + "=" + value;
        }
    }
}
