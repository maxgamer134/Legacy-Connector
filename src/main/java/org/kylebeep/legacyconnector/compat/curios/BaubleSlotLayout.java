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
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Which Curios slot stands for which place of the Baubles inventory: the fixed ones and those mods asked for while they started. Uses no class of Curios. */
public final class BaubleSlotLayout {
    /** The Curios slots every player gets, by BaubleType ordinal. */
    static final List<String> BASE = List.of("ring", "necklace", "belt", "curio", "head", "body", "charm");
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
            case "amulet" -> "necklace";
            case "trinket" -> "curio";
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

    public String id(int slot) {
        return ids.get(slot);
    }

    /** The place within the Curios slots of the same id. */
    public int index(int slot) {
        return indexes.get(slot);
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
                    if (name.equals(BaubleExpandedSlots.universalType)) out.addAll(sizes.keySet());
                    else if (sizes.containsKey(curiosId(name))) out.add(curiosId(name)); // a kind no mod asked a slot for has none
                }
                return out;
            }
        }
        BaubleType type = bauble.getBaubleType(stack);
        if (type == BaubleType.UNIVERSAL) out.addAll(sizes.keySet());
        else if (type != null && type.ordinal() < BASE.size()) out.add(BASE.get(type.ordinal()));
        return out;
    }

    /** The name of a slot Curios has no text for, from the text the mod has for the kind; null for a slot that is none of these. */
    public static String nameOf(String id, Function<String, String> texts) {
        String kind = now().kindOf.get(id);
        if (kind == null) return null;
        String text = texts.apply("slot." + kind);
        return text == null ? BaubleItemHelper.mcc$plainName(kind) : text.replaceAll("\u00a7.", "");
    }
}
