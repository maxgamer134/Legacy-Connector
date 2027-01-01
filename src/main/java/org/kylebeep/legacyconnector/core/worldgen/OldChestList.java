package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * What mods made of the list a structure's chests of the old game were filled from: entries of their own, and entries of the game taken out or put back with
 * another weight or number.
 *
 * @param added   the mods' own entries
 * @param changed the game's items whose entries are not as they were
 * @param rest    what the game's items weigh together now, as a part of what they weighed
 */
public record OldChestList<E>(List<E> added, List<Change<E>> changed, double rest) {
    /**
     * An item of the game whose entry was taken out.
     *
     * @param game  the entry as it was
     * @param share its weight now, as a part of what it was: 0 when it is gone, what was put back with the old number of items included
     * @param back  what was put back with another number
     */
    public record Change<E>(E game, double share, List<Back<E>> back) {
        double all() {
            return share + back.stream().mapToDouble(Back::share).sum();
        }
    }

    /** An entry put back, with its weight as a part of the old one's. */
    public record Back<E>(E entry, double share) {}

    /** How entries of one version compare. */
    public interface Kind<E> {
        boolean sameItem(E entry, E game);

        /** Whether an entry brings as many of the item as the game's. */
        boolean sameNumber(E entry, E game);

        double weight(E game);

        /** The weight of an entry a mod wrote, beside the game's list {@link #weight} speaks of. */
        double weight(E entry, E game);
    }

    /** @param game the entries the game had, as the very objects that were in the list */
    public static <E> OldChestList<E> read(Collection<E> game, List<E> now, Kind<E> kind) {
        List<E> left = new ArrayList<>(game), others = new ArrayList<>();
        for (E e : now) {
            if (e == null) continue;
            int at = -1;
            for (int i = 0; i < left.size() && at < 0; i++) if (left.get(i) == e) at = i;
            if (at < 0) others.add(e);
            else left.remove(at);
        }
        List<Change<E>> changed = new ArrayList<>();
        double all = game.stream().mapToDouble(kind::weight).sum(), rest = all;
        while (!left.isEmpty()) { // left: the entries taken out
            E first = left.get(0);
            List<E> gone = left.stream().filter(g -> kind.sameItem(g, first)).toList();
            left.removeAll(gone);
            double was = game.stream().filter(g -> kind.sameItem(g, first)).mapToDouble(kind::weight).sum();
            double share = was - gone.stream().mapToDouble(kind::weight).sum();
            List<Back<E>> back = new ArrayList<>();
            for (var i = others.iterator(); i.hasNext();) {
                E e = i.next();
                if (!kind.sameItem(e, first)) continue;
                i.remove();
                double weight = Math.max(0, kind.weight(e, first));
                if (gone.stream().anyMatch(g -> kind.sameNumber(e, g))) share += weight;
                else if (weight > 0) back.add(new Back<>(e, weight / was));
            }
            var change = new Change<>(first, share / was, List.copyOf(back));
            rest += was * (change.all() - 1);
            if (!back.isEmpty() || Math.abs(share - was) > 1.0E-6 * was) changed.add(change);
        }
        return new OldChestList<>(List.copyOf(others), List.copyOf(changed), all == 0 ? 1 : Math.max(0, rest) / all);
    }

    /** {@link #rest} when what was put back of some items counts as the mods' own. */
    public double restWithout(Collection<Change<E>> own, Collection<E> game, Kind<E> kind) {
        double all = game.stream().mapToDouble(kind::weight).sum(), less = 0;
        for (var c : own) less += game.stream().filter(g -> kind.sameItem(g, c.game())).mapToDouble(kind::weight).sum() * c.all();
        return all == 0 ? rest : Math.max(0, rest - less / all);
    }
}
