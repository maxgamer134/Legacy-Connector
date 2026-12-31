package org.kylebeep.legacyconnector.core.flatten;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * The state 1.12.2 had for a block state of today's game: its block's old name and every property with its old name and value, those included that no metadata
 * held (a fence's sides, a door's hinge). The names are those of the game's own table for upgrading old worlds ({@link BlockStateData}).
 */
public final class OldVanillaStates {
    /** An old state: {@code log} with {@code axis=y, variant=oak}. */
    public record Old(String block, Map<String, String> properties) {
        Old with(String property, String value) {
            Map<String, String> changed = new HashMap<>(properties);
            changed.put(property, value);
            return new Old(block, Map.copyOf(changed));
        }
    }

    /** The plants of the flower pot whose old value was not their name of today ({@code BlockFlowerPot.EnumFlowerType}); null: 1.12.2 had none such. */
    private static final Map<String, String> POT_CONTENTS = Map.of("poppy", "rose", "azure_bluet", "houstonia", "red_mushroom", "mushroom_red",
            "brown_mushroom", "mushroom_brown");

    private OldVanillaStates() {}

    /** Every old state the game's table lists for an id and metadata. */
    private static final class Table {
        static final Map<Integer, List<Old>> BY_KEY = read();

        private static Map<Integer, List<Old>> read() {
            Map<Integer, List<Old>> out = new HashMap<>();
            for (var entry : BlockStateData.ID_BY_OLD.object2IntEntrySet()) {
                if (!(entry.getKey().convert(NbtOps.INSTANCE).getValue() instanceof CompoundTag tag)) continue;
                String name = tag.getString("Name");
                if (!name.startsWith("minecraft:")) continue;
                Map<String, String> properties = new HashMap<>();
                CompoundTag held = tag.getCompound("Properties");
                for (String property : held.getAllKeys()) properties.put(property, held.getString(property));
                out.computeIfAbsent(entry.getIntValue(), k -> new ArrayList<>()).add(new Old(name.substring("minecraft:".length()), Map.copyOf(properties)));
            }
            return out;
        }
    }

    /** Null for a state of a block 1.12.2 did not have. */
    public static Old of(BlockState state) {
        if (state.is(Blocks.ATTACHED_PUMPKIN_STEM) || state.is(Blocks.ATTACHED_MELON_STEM)) {
            return new Old(state.is(Blocks.ATTACHED_MELON_STEM) ? "melon_stem" : "pumpkin_stem",
                    Map.of("age", "7", "facing", state.getValue(BlockStateProperties.HORIZONTAL_FACING).getSerializedName()));
        }
        // the upper half of a tall plant held only that it was one; its kind is the lower half's
        if (state.getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            Old lower = of(state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
            return lower == null ? null : lower.with("half", "upper");
        }
        String contents = null;
        if (state.getBlock() instanceof net.minecraft.world.level.block.FlowerPotBlock pot) {
            String plant = BuiltInRegistries.BLOCK.getKey(pot.getPotted()).getPath();
            contents = plant.equals("air") ? "empty" : POT_CONTENTS.getOrDefault(plant, plant);
            state = Blocks.FLOWER_POT.defaultBlockState();
        }
        int key = VanillaFlattening.nearestLegacyKey(state);
        // a block of today that only reads as an old one (a deepslate ore) had no look of its own then
        if (key < 0 || VanillaFlattening.state(key >> 4, key & 15).getBlock() != state.getBlock()) return null;
        List<Old> listed = Table.BY_KEY.get(key);
        if (listed == null || listed.isEmpty()) return null;
        Old first = listed.get(0);
        Map<String, String> properties = new HashMap<>(first.properties());
        for (String property : first.properties().keySet()) {
            java.util.Set<String> values = new java.util.HashSet<>();
            for (Old one : listed) values.add(one.properties().get(property));
            // the metadata decides a value that is the same in every state of it (a log's bark on all sides has a direction today, and had none)
            if (values.size() < 2) continue;
            String now = property.equals("contents") ? contents : today(state, property, values);
            if (now != null && values.contains(now)) properties.put(property, now);
            else if (property.equals("contents")) return null;
            else if (property.equals("facing") && values.contains("up")) properties.put(property, "up"); // a stem without a fruit beside it
        }
        return new Old(first.block(), Map.copyOf(properties));
    }

    private static String today(BlockState state, String name, java.util.Set<String> old) {
        for (Property<?> property : state.getProperties()) if (property.getName().equals(name)) return value(state, property, old);
        return null;
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property, java.util.Set<String> old) {
        String now = property.getName(state.getValue(property));
        // a wall's side is none, low or tall today
        return old.contains(now) || !old.contains("true") ? now : now.equals("none") ? "false" : "true";
    }
}
