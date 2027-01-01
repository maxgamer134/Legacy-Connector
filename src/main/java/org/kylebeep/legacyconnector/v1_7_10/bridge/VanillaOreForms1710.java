package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;

/**
 * Which of the game's recipes stood in the list as ore recipes. {@code OreDictionary.initVanillaEntries} walked the list once: a shaped or shapeless
 * recipe with an ingredient of its replacement table (the same item and the very metadata of the table), whose output is none of its exclusions, was
 * taken out, and an ore recipe made of it was put at the end. Both tables are read from its code, for each release that had others ({@link Form}).
 */
public final class VanillaOreForms1710 {
    /** The releases by what their Forge replaced. */
    public enum Form {
        V1_7_10,
        /** Forge 9.11.1.1345: sticks, planks, stone, cobblestone and dyes. */
        V1_6_4,
        /** Forge 7.8.1.738 and 6.6.2.534: sticks, planks and dyes. */
        V1_5_2,
        /** Forge 4.2.5.303 and 3.4.9.171: it had the ore dictionary, but left the game's recipes as they were. */
        NONE;

        /** The one of a mod for this release ({@code Ids.releaseOnStack}: null for a mod that is no older one). */
        static Form of(String release) {
            if (release == null) return V1_7_10;
            return switch (release) {
                case "1.6.4" -> V1_6_4;
                case "1.5.2", "1.4.7" -> V1_5_2;
                case "1.3.2", "1.2.5", "1.1", "1.0" -> NONE;
                default -> V1_7_10;
            };
        }

        /** The one of the mod whose code asks. */
        public static Form asked() {
            return of(legacyconnector.v1_6_4.net.minecraft.util.Ids.releaseOnStack());
        }
    }

    private static final int ANY = OreDictionary.WILDCARD_VALUE;
    private static final String[] DYES = {"Black", "Red", "Green", "Brown", "Blue", "Purple", "Cyan", "LightGray", "Gray", "Pink", "Lime", "Yellow", "LightBlue",
            "Magenta", "Orange", "White"};

    private static final class Tables {
        final Map<Item, Map<Integer, String>> replacements = new IdentityHashMap<>();
        final List<ItemStack> exclusions = new ArrayList<>();

        Tables(Form form) {
            if (form == Form.NONE) return;
            exclusions.addAll(List.of(new ItemStack(Blocks.lapis_block), new ItemStack(Items.cookie)));
            put(new ItemStack(Items.stick), "stickWood");
            put(new ItemStack(Blocks.planks, 1, ANY), "plankWood");
            for (int i = 0; i < DYES.length; i++) put(new ItemStack(Items.dye, 1, i), "dye" + DYES[i]);
            if (form == Form.V1_5_2) return;
            exclusions.addAll(List.of(new ItemStack(Blocks.stonebrick), new ItemStack(Blocks.stone_slab, 1, form == Form.V1_6_4 ? 0 : ANY), // 1.6.4: the slab of stone alone
                    new ItemStack(Blocks.stone_stairs), new ItemStack(Blocks.cobblestone_wall), new ItemStack(Blocks.oak_stairs),
                    new ItemStack(Blocks.spruce_stairs), new ItemStack(Blocks.birch_stairs), new ItemStack(Blocks.jungle_stairs)));
            put(new ItemStack(Blocks.planks), "plankWood");
            put(new ItemStack(Blocks.stone), "stone");
            put(new ItemStack(Blocks.stone, 1, ANY), "stone");
            put(new ItemStack(Blocks.cobblestone), "cobblestone");
            put(new ItemStack(Blocks.cobblestone, 1, ANY), "cobblestone");
            if (form == Form.V1_6_4) return;
            exclusions.addAll(List.of(new ItemStack(Blocks.acacia_stairs), new ItemStack(Blocks.dark_oak_stairs), new ItemStack(Blocks.glass_pane)));
            put(new ItemStack(Items.gold_ingot), "ingotGold");
            put(new ItemStack(Items.iron_ingot), "ingotIron");
            put(new ItemStack(Items.diamond), "gemDiamond");
            put(new ItemStack(Items.emerald), "gemEmerald");
            put(new ItemStack(Items.redstone), "dustRedstone");
            put(new ItemStack(Items.glowstone_dust), "dustGlowstone");
            put(new ItemStack(Blocks.glowstone), "glowstone");
            put(new ItemStack(Items.slime_ball), "slimeball");
            put(new ItemStack(Blocks.glass), "blockGlassColorless");
            for (int i = 0; i < DYES.length; i++) {
                put(new ItemStack(Blocks.stained_glass, 1, 15 - i), "blockGlass" + DYES[i]);
                put(new ItemStack(Blocks.stained_glass_pane, 1, 15 - i), "paneGlass" + DYES[i]);
            }
        }

        private void put(ItemStack stack, String name) {
            if (stack.getItem() != null) replacements.computeIfAbsent(stack.getItem(), k -> new HashMap<>()).put(stack.getItemDamage(), name);
        }
    }

    private static final Map<Form, Tables> TABLES = new java.util.concurrent.ConcurrentHashMap<>();

    private VanillaOreForms1710() {}

    /**
     * For each of a recipe's stacks (null for an empty cell) the ore name Forge put in its place, or null where the stack stayed; null as a whole for a
     * recipe Forge left alone. An exclusion's any-metadata (the stone slabs') did not count: Forge asked with the output first, so their recipes were replaced too.
     */
    static String[] of(Form form, ItemStack output, List<ItemStack> cells, boolean shaped) {
        Tables tables = TABLES.computeIfAbsent(form, Tables::new);
        for (ItemStack excluded : tables.exclusions) if (OreDictionary.itemMatches(output, excluded, false)) return null;
        boolean replaced = false;
        for (ItemStack cell : cells) replaced |= name(tables, cell, true) != null;
        if (!replaced) return null;
        String[] names = new String[cells.size()];
        // Forge compared the metadata strictly for a shaped recipe's cells and loosely for a shapeless one's
        for (int i = 0; i < names.length; i++) names[i] = name(tables, cells.get(i), shaped);
        return names;
    }

    private static String name(Tables tables, ItemStack cell, boolean strict) {
        if (cell == null || cell.getItem() == null) return null;
        Map<Integer, String> names = tables.replacements.get(cell.getItem());
        if (names == null) return null;
        String exact = names.get(cell.getItemDamage());
        return exact != null || strict ? exact : names.get(ANY);
    }
}
