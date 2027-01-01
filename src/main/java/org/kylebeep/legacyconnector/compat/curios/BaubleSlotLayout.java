package org.kylebeep.legacyconnector.compat.curios;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.IBauble;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleItemHelper;
import legacyconnector.v1_7_10.baubles.api.expanded.IBaubleExpanded;
import legacyconnector.v1_7_10.baubles.common.BaublesConfig;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Which Curios slot stands for which place of the Baubles inventory: those of Baubles and those mods asked for while they started. Uses no class of Curios. */
public final class BaubleSlotLayout {
    private static volatile BaubleSlotLayout current = new BaubleSlotLayout(List.of());

    /** The list this was made from; {@link BaubleExpandedSlots} puts another one in its place when something changes. */
    private final List<String> kinds;
    private final List<String> ids = new ArrayList<>();
    private final List<Integer> indexes = new ArrayList<>();
    private final Map<String, Integer> sizes = new LinkedHashMap<>();
    private final Map<String, String> kindOf = new LinkedHashMap<>();

    private BaubleSlotLayout(List<String> kinds) {
        this.kinds = kinds;
        for (String kind : kinds) {
            String id = curiosId(kind);
            ids.add(id);
            if (id.isEmpty()) {
                indexes.add(0);
                continue;
            }
            indexes.add(sizes.merge(id, 1, Integer::sum) - 1);
            kindOf.putIfAbsent(id, kind);
        }
    }

    public static BaubleSlotLayout now() {
        BaubleSlotLayout layout = current;
        List<String> kinds = BaubleExpandedSlots.mcc$slots();
        if (layout.kinds != kinds) current = layout = new BaubleSlotLayout(kinds);
        return layout;
    }

    /** Curios' own slot for a kind where it has one, else one named like the kind (a slot id is a file name, too). */
    static String curiosId(String kind) {
        return switch (kind) {
            case "unknown" -> ""; // a place nothing can be put into; no player has a Curios slot for it
            case "amulet" -> "necklace";
            case "cape" -> "back";
            case "gauntlet" -> "hands";
            default -> {
                String id = kind.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
                yield id.startsWith("_") ? "slot" + id : id; // Curios skips files that begin with an underscore
            }
        };
    }

    public int size() {
        return ids.size();
    }

    /** Empty for a place without a Curios slot. */
    public String id(int slot) {
        return ids.get(slot);
    }

    /** The place within the Curios slots of the same id. */
    public int index(int slot) {
        return indexes.get(slot);
    }

    /** The Baubles place that stands for a Curios slot, -1 for none (a slot another mod added). */
    int slot(String id, int index) {
        for (int i = 0; i < ids.size(); i++) if (ids.get(i).equals(id) && indexes.get(i) == index) return i;
        return -1;
    }

    /** How many slots of each Curios id the players need. */
    public Map<String, Integer> sizes() {
        return sizes;
    }

    /** The Curios slot ids an item may be worn in: its Baubles Expanded type names when it has them (Baubles Expanded then never asks for the other), else its {@link BaubleType}; {@code UNIVERSAL} takes any. */
    public Set<String> slotsOf(IBauble bauble, ItemStack stack) {
        Set<String> out = new LinkedHashSet<>();
        if (bauble instanceof IBaubleExpanded expanded) {
            String[] names = expanded.getBaubleTypes(stack);
            if (names != null) {
                for (String name : names) {
                    if (name == null) continue;
                    add(out, name); // a kind no mod asked a slot for has none
                }
                return out;
            }
        }
        BaubleType type = bauble.getBaubleType(stack);
        if (type == null) return out;
        add(out, BaubleExpandedSlots.getTypeFromBaubleType(type));
        return out;
    }

    private void add(Set<String> out, String kind) {
        for (int i = 0; i < ids.size(); i++) if (!ids.get(i).isEmpty() && BaublesConfig.canTypeFitSlot(kind, kinds.get(i))) out.add(ids.get(i));
    }

    /** The name of a slot Curios has no text for, from the text the mod has for the kind; null for a slot that is none of these. */
    public static String nameOf(String id, Function<String, String> texts) {
        String kind = now().kindOf.get(id);
        if (kind == null) return null;
        String text = texts.apply("slot." + kind);
        return text == null ? BaubleItemHelper.mcc$plainName(kind) : text.replaceAll("\u00a7.", "");
    }
}
