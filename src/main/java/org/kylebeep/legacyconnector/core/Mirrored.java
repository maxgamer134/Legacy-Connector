package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * A list of the game's (the players of a level or of the server) seen through the layer: the same list while the game's members and the tick stay the
 * same, a new one else. A read costs one identity comparison for each member.
 */
public final class Mirrored<M, E> implements Supplier<ArrayList<E>> {
    private record Seen<E>(Object[] members, ArrayList<E> views, long tick) {}

    private final Supplier<? extends List<? extends M>> game;
    private final Function<? super M, ? extends E> view;
    private final LongSupplier tick;
    private volatile Seen<E> seen;

    /** @param view the legacy object of a member, or null for one the list leaves out */
    public Mirrored(Supplier<? extends List<? extends M>> game, Function<? super M, ? extends E> view, LongSupplier tick) {
        this.game = game;
        this.view = view;
        this.tick = tick;
    }

    @Override
    @SuppressWarnings("unchecked")
    public ArrayList<E> get() {
        List<? extends M> members = game.get();
        long now = tick.getAsLong();
        Seen<E> last = seen;
        if (last != null && last.tick == now && same(last.members, members)) return last.views;
        Object[] all = members.toArray();
        ArrayList<E> views = new ArrayList<>(all.length);
        for (Object member : all) {
            if (member == null) continue; // copied by another thread while the game took one out
            E e = view.apply((M) member);
            if (e != null) views.add(e);
        }
        seen = new Seen<>(all, views, now);
        return views;
    }

    private static boolean same(Object[] seen, List<?> members) {
        if (seen.length != members.size()) return false;
        try {
            for (int i = 0; i < seen.length; i++) if (seen[i] != members.get(i)) return false;
        } catch (IndexOutOfBoundsException e) {
            return false; // read by another thread while the game took one out
        }
        return true;
    }
}
