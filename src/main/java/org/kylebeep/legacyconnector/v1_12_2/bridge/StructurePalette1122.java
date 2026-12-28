package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.Template;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

/**
 * A 1.12.2 structure template read by the modern game ({@code /place template}, a structure block). The game's data fixer upgrades the vanilla
 * blocks of its palette and leaves a mod's own as they were written, with 1.12.2's properties, which their modern blocks do not have: every one
 * would stand in its default state. Those entries are read by the mod's block, as in the mod's own building, and named by the state it has now.
 */
public final class StructurePalette1122 {
    /** The first snapshot of 1.13 with flattened blocks: a template from it on has modern states. */
    private static final int FLATTENED = 1451;

    private StructurePalette1122() {}

    /** What stands in a 1.12.2 flower pot (item and data) and the potted block of today, as {@code ChunkPalettedStorageFix} turns those of a chunk. */
    private static final Map<String, String> POTS = Map.ofEntries(Map.entry("red_flower0", "poppy"), Map.entry("red_flower1", "blue_orchid"),
            Map.entry("red_flower2", "allium"), Map.entry("red_flower3", "azure_bluet"), Map.entry("red_flower4", "red_tulip"),
            Map.entry("red_flower5", "orange_tulip"), Map.entry("red_flower6", "white_tulip"), Map.entry("red_flower7", "pink_tulip"),
            Map.entry("red_flower8", "oxeye_daisy"), Map.entry("yellow_flower0", "dandelion"), Map.entry("sapling0", "oak_sapling"),
            Map.entry("sapling1", "spruce_sapling"), Map.entry("sapling2", "birch_sapling"), Map.entry("sapling3", "jungle_sapling"),
            Map.entry("sapling4", "acacia_sapling"), Map.entry("sapling5", "dark_oak_sapling"), Map.entry("red_mushroom0", "red_mushroom"),
            Map.entry("brown_mushroom0", "brown_mushroom"), Map.entry("deadbush0", "dead_bush"), Map.entry("tallgrass2", "fern"),
            Map.entry("cactus0", "cactus"));
    /** The colours by 1.12.2's block data; a banner counts them from the other end. */
    private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple",
            "blue", "brown", "green", "red", "black"};
    private static final String[] SKULLS = {"skeleton", "wither_skeleton", "zombie", "player", "creeper", "dragon"};
    /** What the game's data fixer calls a block it can only name with its tile entity; no block has that name. */
    private static final String UNNAMED = "%%FILTER_ME%%";

    /**
     * Runs the game's data fixer over a template. It knows no tile entity for a flower pot or a note block, which 1.12.2 had, and gave up on a whole
     * building with one: those become the block state they are today, as in an upgraded chunk. The same goes for what is a block of its own today
     * and was told by its tile entity: the kind of a skull (without it the building could not be read either) and the colour of a bed or banner.
     */
    public static CompoundTag fixed(CompoundTag old, int version, UnaryOperator<CompoundTag> fixer) {
        if (version >= FLATTENED) return fixer.apply(old);
        Map<Integer, CompoundTag> states = new LinkedHashMap<>();
        CompoundTag copy = old.copy();
        ListTag blocks = org.kylebeep.legacyconnector.core.OldNbt.list(old, "blocks", Tag.TAG_COMPOUND), without = org.kylebeep.legacyconnector.core.OldNbt.list(copy, "blocks", Tag.TAG_COMPOUND);
        ListTag names = org.kylebeep.legacyconnector.core.OldNbt.list(old, "palette", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag tile = blocks.getCompoundOrEmpty(i).getCompoundOrEmpty("nbt");
            if (tile.isEmpty()) continue;
            CompoundTag state = plain(tile);
            if (state != null) without.getCompoundOrEmpty(i).remove("nbt");
            else state = kind(names.getCompoundOrEmpty(blocks.getCompoundOrEmpty(i).getIntOr("state", 0)), tile);
            if (state != null) states.put(i, state);
        }
        if (names.isEmpty()) return complete(old, fixer.apply(old), version);
        CompoundTag fixed = complete(old, fixer.apply(copy), version);
        ListTag after = org.kylebeep.legacyconnector.core.OldNbt.list(fixed, "blocks", Tag.TAG_COMPOUND), palette = org.kylebeep.legacyconnector.core.OldNbt.list(fixed, "palette", Tag.TAG_COMPOUND);
        if (after.size() != blocks.size()) return fixed;
        states.forEach((i, state) -> {
            int index = palette.indexOf(state);
            if (index < 0) {
                index = palette.size();
                palette.add(state);
            }
            after.getCompoundOrEmpty(i).putInt("state", index);
        });
        for (int i = 0; i < palette.size(); i++) {
            // a skull without its tile entity: nothing, as in an upgraded chunk
            String name = palette.getCompoundOrEmpty(i).getStringOr("Name", "");
            if (name.endsWith(UNNAMED)) palette.set(i, state("air", null, null));
            // 1.12.2 wrote names in small letters, and one no block has was air; the reader of today gives up on a building with a capital in one
            else if (net.minecraft.resources.Identifier.tryParse(name) == null) {
                String lower = name.toLowerCase(java.util.Locale.ROOT);
                if (net.minecraft.resources.Identifier.tryParse(lower) == null) palette.set(i, state("air", null, null));
                else palette.getCompoundOrEmpty(i).putString("Name", lower);
            }
        }
        return fixed;
    }

    private static CompoundTag state(String name, String property, String value) {
        CompoundTag state = new CompoundTag();
        state.putString("Name", "minecraft:" + name);
        if (property != null) {
            CompoundTag properties = new CompoundTag();
            properties.putString(property, value);
            state.put("Properties", properties);
        }
        return state;
    }

    /** The block of today of an old skull, bed or banner, which keeps its tile entity, or null for any other ({@code ChunkPalettedStorageFix}). */
    private static CompoundTag kind(CompoundTag entry, CompoundTag tile) {
        CompoundTag had = entry.getCompoundOrEmpty("Properties");
        String facing = had.getStringOr("facing", "");
        switch (entry.getStringOr("Name", "")) {
            case "minecraft:skull" -> {
                int type = tile.getIntOr("SkullType", 0), turn = tile.getIntOr("Rot", 0);
                boolean floor = facing.equals("up") || facing.equals("down");
                if (type < 0 || type >= SKULLS.length || floor && (turn < 0 || turn > 15)) return state("skeleton_wall_skull", "facing", "north");
                String kind = type < 2 ? "skull" : "head";
                return floor ? state(SKULLS[type] + "_" + kind, "rotation", Integer.toString(turn)) : state(SKULLS[type] + "_wall_" + kind, "facing", facing);
            }
            case "minecraft:bed" -> {
                int color = tile.getIntOr("color", 0);
                if (color < 0 || color > 15) return null;
                CompoundTag bed = state(COLORS[color] + "_bed", "facing", facing);
                for (String p : new String[] {"occupied", "part"}) bed.getCompoundOrEmpty("Properties").putString(p, had.getStringOr(p, ""));
                return bed;
            }
            case "minecraft:standing_banner", "minecraft:wall_banner" -> {
                int color = 15 - tile.getIntOr("Base", 0);
                if (color < 0 || color > 15) return null;
                return facing.isEmpty() ? state(COLORS[color] + "_banner", "rotation", had.getStringOr("rotation", "")) : state(COLORS[color] + "_wall_banner", "facing", facing);
            }
            default -> {
                return null;
            }
        }
    }

    /** The state of a flower pot's or note block's old tile entity, or null for any other. */
    private static CompoundTag plain(CompoundTag tile) {
        String id = tile.getStringOr("id", "").replaceFirst("^minecraft:", "");
        CompoundTag state = new CompoundTag();
        if (id.equals("flower_pot") || id.equals("FlowerPot")) {
            String plant = POTS.get(tile.getStringOr("Item", "").replaceFirst("^minecraft:", "") + tile.getIntOr("Data", 0));
            state.putString("Name", plant == null ? "minecraft:flower_pot" : "minecraft:potted_" + plant);
        } else if (id.equals("noteblock") || id.equals("Music")) {
            state.putString("Name", "minecraft:note_block");
            CompoundTag properties = new CompoundTag();
            properties.putString("powered", Boolean.toString(tile.getBooleanOr("powered", false)));
            properties.putString("note", Integer.toString(Math.min(Math.max(tile.getByteOr("note", (byte) 0), 0), 24)));
            state.put("Properties", properties);
        } else {
            return null;
        }
        return state;
    }

    /**
     * @param old the template as it was saved
     * @param fixed the same after the game's data fixer
     */
    public static CompoundTag complete(CompoundTag old, CompoundTag fixed, int version) {
        if (fixed == null || version >= FLATTENED || !org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.12.2")) return fixed;
        return complete(old, fixed, StructurePalette1122::modern);
    }

    static CompoundTag complete(CompoundTag old, CompoundTag fixed, Function<CompoundTag, CompoundTag> modern) {
        ListTag before = org.kylebeep.legacyconnector.core.OldNbt.list(old, "palette", Tag.TAG_COMPOUND);
        ListTag after = org.kylebeep.legacyconnector.core.OldNbt.list(fixed, "palette", Tag.TAG_COMPOUND);
        if (before.size() != after.size()) return fixed;
        for (int i = 0; i < before.size(); i++) {
            CompoundTag entry = before.getCompoundOrEmpty(i);
            String name = entry.getStringOr("Name", "");
            if (name.indexOf(':') < 0 || name.startsWith("minecraft:")) continue;
            CompoundTag now = modern.apply(entry);
            if (now != null) after.set(i, now);
        }
        return fixed;
    }

    /** The state as the modern game writes it, or null when no 1.12.2 mod has the block. */
    private static CompoundTag modern(CompoundTag entry) {
        try {
            var state = Template.mcc$state(new NBTTagCompound(entry.copy()));
            return state == null ? null : NbtUtils.writeBlockState(StatesBridge1122.toModern(state));
        } catch (RuntimeException | LinkageError e) {
            return null; // the entry stays as the game reads it
        }
    }
}
