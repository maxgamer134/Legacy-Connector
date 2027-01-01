package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.RandomAccess;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;

/**
 * 1.7.10's {@code World.loadedTileEntityList}: the tile entities the world ticks (those whose {@code canUpdate()} says so, as Forge listed them, the
 * game's own among them, and those a mod added). A live view: a tile entity added to or taken from the world shows at the next read, also in a list a mod keeps. What is read
 * is a snapshot that is replaced, never changed, when something changes, so an iteration runs on while tile entities come and go (1.7.10 held such changes
 * back until its own loop was done). Nothing is built until a mod reads the list.
 *
 * <p>Adding a tile entity makes its host tick it whatever {@code canUpdate()} says (IndustrialCraft 2 adds its tiles from a world tick callback, on the
 * server only), removing one stops its ticking; it stays in its chunk either way, as in 1.7.10.
 */
public final class LoadedTiles1710 extends AbstractList<Object> implements RandomAccess {
    /** Where the tile entities come from ({@code LegacyBlockEntity}). */
    public interface Source {
        /** Another number after every change. */
        long version();

        /** Whether this thread may create tile entities that nothing has asked for yet (the level's own thread). */
        boolean mayCreate();

        /** The listed tile entities; without {@code create} only those that exist already. */
        List<TileEntity> tiles(boolean create);

        /** Whether the tile entity is one of {@link #tiles}. */
        boolean lists(TileEntity te);

        /** A mod put the tile entity into the list, or took it out. */
        void list(TileEntity te, boolean on);
    }

    private static final Object[] NONE = {};

    private final Source source;
    private Object[] shown = NONE;
    private long shownVersion = Long.MIN_VALUE;
    /** Tile entities are being created for the list: their code may read it again. */
    private boolean building;

    public LoadedTiles1710(Source source) {
        this.source = source;
    }

    private Object[] now() {
        if (!source.mayCreate() || building) return source.tiles(false).toArray();
        long version = source.version();
        if (version == shownVersion) return shown;
        building = true;
        try {
            // creating a tile entity is a change too: once more until nothing new came up
            for (int pass = 0; pass < 3; pass++) {
                version = source.version();
                shown = source.tiles(true).toArray();
                shownVersion = version;
                if (source.version() == version) break;
            }
        } finally {
            building = false;
        }
        return shown;
    }

    @Override
    public int size() {
        return now().length;
    }

    @Override
    public Object get(int index) {
        return now()[index];
    }

    @Override
    public boolean contains(Object o) {
        return o instanceof TileEntity te && source.lists(te);
    }

    @Override
    public Object[] toArray() {
        return now().clone();
    }

    @Override
    public <T> T[] toArray(T[] a) {
        return new ArrayList<>(java.util.Arrays.asList(now())).toArray(a);
    }

    @Override
    public boolean add(Object o) {
        if (o instanceof TileEntity te) source.list(te, true);
        return true;
    }

    @Override
    public void add(int index, Object o) {
        add(o);
    }

    @Override
    public Object set(int index, Object o) {
        Object old = get(index);
        if (old != o) {
            remove(old);
            add(o);
        }
        return old;
    }

    @Override
    public boolean remove(Object o) {
        if (!(o instanceof TileEntity te)) return false;
        boolean listed = source.lists(te);
        source.list(te, false);
        return listed;
    }

    @Override
    public Object remove(int index) {
        Object old = get(index);
        remove(old);
        return old;
    }

    @Override
    public boolean removeAll(Collection<?> c) {
        boolean any = false;
        for (Object o : c.toArray()) any |= remove(o);
        return any;
    }

    @Override
    public boolean retainAll(Collection<?> c) {
        return removeIf(o -> !c.contains(o));
    }

    @Override
    public boolean removeIf(java.util.function.Predicate<? super Object> test) {
        boolean any = false;
        for (Object o : now()) if (test.test(o)) any |= remove(o);
        return any;
    }

    @Override
    public void clear() {
        for (Object o : now()) remove(o);
    }

    @Override
    public java.util.Iterator<Object> iterator() {
        return listIterator(0);
    }

    @Override
    public java.util.ListIterator<Object> listIterator(int from) {
        return new Walk(now(), from);
    }

    /** Over what the list held when the iteration began. */
    private final class Walk implements java.util.ListIterator<Object> {
        private final Object[] tiles;
        private int next;
        private int last = -1;

        Walk(Object[] tiles, int from) {
            java.util.Objects.checkIndex(from, tiles.length + 1);
            this.tiles = tiles;
            this.next = from;
        }

        @Override
        public boolean hasNext() {
            return next < tiles.length;
        }

        @Override
        public Object next() {
            if (next >= tiles.length) throw new java.util.NoSuchElementException();
            return tiles[last = next++];
        }

        @Override
        public boolean hasPrevious() {
            return next > 0;
        }

        @Override
        public Object previous() {
            if (next <= 0) throw new java.util.NoSuchElementException();
            return tiles[last = --next];
        }

        @Override
        public int nextIndex() {
            return next;
        }

        @Override
        public int previousIndex() {
            return next - 1;
        }

        @Override
        public void remove() {
            if (last < 0) throw new IllegalStateException();
            LoadedTiles1710.this.remove(tiles[last]);
            last = -1;
        }

        @Override
        public void set(Object o) {
            if (last < 0) throw new IllegalStateException();
            if (tiles[last] == o) return;
            LoadedTiles1710.this.remove(tiles[last]);
            LoadedTiles1710.this.add(o);
        }

        @Override
        public void add(Object o) {
            LoadedTiles1710.this.add(o);
        }
    }
}
