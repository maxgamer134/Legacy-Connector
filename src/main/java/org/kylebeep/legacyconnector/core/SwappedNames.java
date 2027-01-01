package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * Worlds of a build in which a mod's block under one of the game's names was a block of its own ({@code mod:torch[meta=1]}), because the game's could not
 * hold it, while here the game's block runs the mod's. What stands there becomes the game's block of the same metadata: in chunks before they are read, and
 * in the block states entities and structures keep. The name alone is an alias of the registry, so the world is not told that the block is gone.
 */
public final class SwappedNames {
    private static final Map<String, IntFunction<BlockState>> STATES = new ConcurrentHashMap<>();

    private SwappedNames() {}

    /** {@code old} was the mod's block; {@code states}: the game's state for a metadata. */
    public static void add(ResourceLocation old, IntFunction<BlockState> states) {
        if (BuiltInRegistries.BLOCK.containsKey(old)) return; // the mod has another block of that name
        STATES.put(old.toString(), states);
        MissingContent.alias(BuiltInRegistries.BLOCK, old, BuiltInRegistries.BLOCK.getKey(states.apply(0).getBlock()));
    }

    /** Undoes {@link #add} but for the alias (tests). */
    static void forget(ResourceLocation old) {
        STATES.remove(old.toString());
    }

    /** The game's state for a saved one of such a block, or null for any other. */
    public static BlockState now(CompoundTag saved) {
        if (STATES.isEmpty()) return null;
        String name = saved.getString("Name");
        var states = STATES.get(name);
        if (states == null || BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(name))) return null;
        int meta = 0;
        try {
            meta = Integer.parseInt(saved.getCompound("Properties").getString("meta")) & 15;
        } catch (NumberFormatException e) {
            // saved without one: its first state
        }
        return states.apply(meta);
    }

    /** Changes a chunk's tag as it comes from the disk. */
    public static void chunk(CompoundTag tag) {
        if (STATES.isEmpty()) return;
        ListTag sections = tag.getList("sections", Tag.TAG_COMPOUND);
        Map<Integer, CompoundTag> plants = new java.util.TreeMap<>();
        for (int i = 0; i < sections.size(); i++) {
            ListTag palette = palette(sections.getCompound(i));
            for (int k = 0; k < palette.size(); k++) {
                BlockState now = now(palette.getCompound(k));
                if (now == null) continue;
                palette.set(k, NbtUtils.writeBlockState(now));
                tag.putBoolean("shouldSave", true);
                if (now.getBlock() instanceof DoublePlantBlock && now.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
                    plants.put((int) sections.getCompound(i).getByte("Y"), sections.getCompound(i));
                }
            }
        }
        if (plants.isEmpty()) return;
        Map<Integer, CompoundTag> all = new java.util.HashMap<>();
        for (int i = 0; i < sections.size(); i++) all.put((int) sections.getCompound(i).getByte("Y"), sections.getCompound(i));
        plants.forEach((y, section) -> upperHalves(section, all.get(y - 1)));
    }

    private static ListTag palette(CompoundTag section) {
        return section.getCompound("block_states").getList("palette", Tag.TAG_COMPOUND);
    }

    /** The palette number of every block of a section ({@code PalettedContainer.Strategy.SECTION_STATES}: nothing for one state, at least 4 bits for more). */
    private static int[] cells(CompoundTag section) {
        int[] cells = new int[4096];
        int size = palette(section).size();
        if (size > 1) new SimpleBitStorage(bits(size), 4096, section.getCompound("block_states").getLongArray("data")).unpack(cells);
        return cells;
    }

    private static int bits(int size) {
        return Math.max(4, net.minecraft.util.Mth.ceillog2(size));
    }

    /** An old tall plant's upper half said no kind: each becomes that of the plant below it, without which the game would take it away. */
    private static void upperHalves(CompoundTag section, CompoundTag below) {
        ListTag palette = palette(section), under = below == null ? new ListTag() : palette(below);
        int[] cells = cells(section), underCells = below == null ? null : cells(below);
        boolean changed = false;
        for (int cell = 0; cell < 4096; cell++) {
            CompoundTag upper = palette.getCompound(cells[cell]);
            if (!isPlant(upper, "upper")) continue;
            CompoundTag lower = cell >= 256 ? palette.getCompound(cells[cell - 256]) : under.isEmpty() ? new CompoundTag() : under.getCompound(underCells[cell + 3840]);
            if (!isPlant(lower, "lower") || lower.getString("Name").equals(upper.getString("Name"))) continue;
            CompoundTag own = upper.copy();
            own.putString("Name", lower.getString("Name"));
            int at = palette.indexOf(own);
            if (at < 0) {
                at = palette.size();
                palette.add(own);
            }
            cells[cell] = at;
            changed = true;
        }
        if (changed) section.getCompound("block_states").putLongArray("data", new SimpleBitStorage(bits(palette.size()), 4096, cells).getRaw());
    }

    private static boolean isPlant(CompoundTag saved, String half) {
        return saved.getCompound("Properties").getString("half").equals(half)
                && BuiltInRegistries.BLOCK.get(ResourceLocation.parse(saved.getString("Name"))) instanceof DoublePlantBlock;
    }
}
