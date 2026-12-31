package org.kylebeep.legacyconnector.core.pack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The generated assets lie above the mods' own resources. The game keeps the order of the packs in options.txt and only adds the required packs
 * that are missing there, so a list with the generated pack at the bottom stayed that way in every start: the game then read the blockstate files
 * of the old jars instead of the translated ones, and the generated pack's filter, which hides those files, only works on packs below it.
 *
 * <p>The packs legacy mods add while the game runs keep the place they had in the old game's list: above the mods' files (translated or not) and below
 * the packs the player chose. Those a coremod puts in after the player's packs, right before the list is loaded, are above everything.
 */
public final class GeneratedPackOrder {
    public static final String ASSETS = "legacyconnector_legacy_assets";

    /** Packs mods added to the game's list ({@code defaultResourcePacks}, {@code resourcePackList}) or its resource manager, per version. */
    public static final String ADDED_1122 = "legacyconnector_runtime_packs_1122";
    public static final String ADDED_1710 = "legacyconnector_runtime_packs_1710";
    /** The translated 1.12.2 blockstate files of the packs the player chose: right above those packs. */
    static final String CHOSEN_STATES = "legacyconnector_chosen_blockstates";
    /** Packs a coremod's hook appended behind the player's. */
    public static final String FORCED_1122 = "legacyconnector_forced_packs_1122";
    public static final String FORCED_1710 = "legacyconnector_forced_packs_1710";

    private GeneratedPackOrder() {}

    /** {@code packs} (lowest first) in the order they are used; the same list when it is in that order. */
    public static <T> List<T> order(List<T> packs, Function<T, String> id) {
        List<T> out = new ArrayList<>(aboveMods(packs, id));
        List<T> added = take(out, id, ADDED_1710, ADDED_1122);
        List<T> states = take(out, id, CHOSEN_STATES);
        List<T> forced = take(out, id, FORCED_1710, FORCED_1122);
        if (!added.isEmpty()) {
            int at = 0;
            for (int i = 0; i < out.size(); i++) if (id.apply(out.get(i)).equals(ASSETS) || isGameOrMod(id.apply(out.get(i)))) at = i + 1;
            out.addAll(at, added);
        }
        out.addAll(states);
        out.addAll(forced);
        return out.equals(packs) ? packs : List.copyOf(out);
    }

    /** Removes the packs with these ids, in the order of the ids. */
    private static <T> List<T> take(List<T> packs, Function<T, String> id, String... ids) {
        List<T> out = new ArrayList<>();
        for (String wanted : ids) {
            for (int i = packs.size() - 1; i >= 0; i--) if (id.apply(packs.get(i)).equals(wanted)) out.add(packs.remove(i));
        }
        return out;
    }

    private static boolean isGameOrMod(String name) {
        return name.equals("vanilla") || name.equals("mod_resources") || name.startsWith("mod/");
    }

    /** {@code packs} (lowest first) with the generated assets moved to just above the highest pack of the game and the mods; the same list when they are. */
    public static <T> List<T> aboveMods(List<T> packs, Function<T, String> id) {
        int own = -1;
        int mods = -1;
        for (int i = 0; i < packs.size(); i++) {
            String name = id.apply(packs.get(i));
            if (name.equals(ASSETS)) own = i;
            else if (isGameOrMod(name)) mods = i;
        }
        if (own < 0 || own > mods) return packs;
        List<T> out = new ArrayList<>(packs);
        T pack = out.remove(own);
        out.add(mods, pack); // the packs after it moved down by one
        return List.copyOf(out);
    }
}
