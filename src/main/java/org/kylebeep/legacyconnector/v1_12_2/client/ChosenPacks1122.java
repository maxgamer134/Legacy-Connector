package org.kylebeep.legacyconnector.v1_12_2.client;

import java.util.AbstractList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * {@code GameSettings.resourcePacks}: the chosen packs under the names 1.12.2 kept, as a list over the modern options. The packs the game always loads are
 * not in it, as they were not in 1.12.2's; a mod that takes a name out, or puts one in, changes the choice.
 */
public final class ChosenPacks1122 extends AbstractList<String> {
    private final Supplier<List<String>> ids;
    private final Predicate<String> required;
    private final UnaryOperator<String> id;

    /**
     * @param ids the options' list of the moment (it is replaced as a whole when the field is written)
     * @param required whether the game always loads the pack of this id
     * @param id the id of a 1.12.2 name
     */
    public ChosenPacks1122(Supplier<List<String>> ids, Predicate<String> required, UnaryOperator<String> id) {
        this.ids = ids;
        this.required = required;
        this.id = id;
    }

    /** Where the {@code index}th chosen pack stands in the options' list; its end for the index after the last. */
    private int at(List<String> all, int index) {
        int seen = 0;
        for (int i = 0; i < all.size(); i++) {
            if (required.test(all.get(i))) continue;
            if (seen++ == index) return i;
        }
        if (index == seen) return all.size();
        throw new IndexOutOfBoundsException(index);
    }

    private int existing(List<String> all, int index) {
        int i = at(all, index);
        if (i == all.size()) throw new IndexOutOfBoundsException(index);
        return i;
    }

    @Override
    public int size() {
        int n = 0;
        for (String each : ids.get()) if (!required.test(each)) n++;
        return n;
    }

    @Override
    public String get(int index) {
        var all = ids.get();
        return PackNames1122.name(all.get(existing(all, index)));
    }

    @Override
    public String set(int index, String name) {
        var all = ids.get();
        return PackNames1122.name(all.set(existing(all, index), id.apply(name)));
    }

    @Override
    public void add(int index, String name) {
        var all = ids.get();
        all.add(at(all, index), id.apply(name));
    }

    @Override
    public String remove(int index) {
        var all = ids.get();
        String gone = PackNames1122.name(all.remove(existing(all, index)));
        return gone;
    }
}
