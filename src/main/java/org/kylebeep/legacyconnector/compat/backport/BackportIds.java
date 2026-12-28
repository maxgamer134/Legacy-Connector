package org.kylebeep.legacyconnector.compat.backport;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;

/**
 * The blocks and items of {@link BackportSwitches}' mods and the same thing in Minecraft 1.21.1 ({@code compat/backport/ids.tsv}), by the mod's name and
 * metadata. A block row gives the exact state: property values of its own, and the rest from the old vanilla block that used its metadata the same way.
 */
public final class BackportIds {
    /** One name: {@code states} by metadata for a block; {@code items} by damage for an item, {@code any} for all other damage values. */
    static final class Entry {
        final String mod, name, switches;
        final boolean block;
        BlockState[] states;
        Map<Integer, Item> items;
        Item any;

        Entry(String mod, String name, String switches, boolean block) {
            this.mod = mod;
            this.name = name;
            this.switches = switches;
            this.block = block;
        }

        /** The item of the block's metadata (damage) or of the item's damage; null when there is none. */
        Item item(int damage) {
            if (block) {
                BlockState s = states[damage >= 0 && damage < 16 ? damage : 0];
                return s == null || s.getBlock().asItem() == Items.AIR ? null : s.getBlock().asItem();
            }
            Item i = items == null ? null : items.get(damage);
            return i != null ? i : any != null ? any : items.get(0);
        }

        /** The one block of all states, or null when the metadata tells several apart. */
        net.minecraft.world.level.block.Block onlyBlock() {
            net.minecraft.world.level.block.Block only = null;
            for (BlockState s : states) {
                if (s == null) continue;
                if (only != null && only != s.getBlock()) return null;
                only = s.getBlock();
            }
            return only;
        }
    }

    private static volatile Map<String, Entry> blocks;
    private static volatile Map<String, Entry> items;

    private BackportIds() {}

    private static synchronized void load() {
        if (blocks != null) return;
        Map<String, Entry> b = new HashMap<>(), i = new HashMap<>();
        for (String[] c : BackportSwitches.lines("ids.tsv", 7)) {
            boolean block = c[0].equals("block");
            Entry e = (block ? b : i).computeIfAbsent(c[1] + ":" + c[2], k -> new Entry(c[1], c[2], c[6], block));
            if (block) addBlock(e, c[3], c[4], c[5]);
            else addItem(e, c[3], c[4]);
        }
        for (Entry e : b.values()) finish(e);
        items = i;
        blocks = b;
    }

    private static void addItem(Entry e, String metas, String target) {
        Item item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(target)).orElseThrow(() -> new IllegalStateException("ids.tsv: no item " + target));
        if (metas.equals("*")) {
            e.any = item;
            return;
        }
        if (e.items == null) e.items = new HashMap<>();
        for (int m : metas(metas)) e.items.put(m, item);
    }

    private static void addBlock(Entry e, String metas, String target, String like) {
        if (e.states == null) e.states = new BlockState[17]; // 16: the state of "*"
        if (metas.equals("*")) {
            for (int m = 0; m < 16; m++) if (e.states[m] == null) e.states[m] = like.isEmpty() ? null : state(target, like, m);
            e.states[16] = state(target, like, 0);
            return;
        }
        for (int m : metas(metas)) e.states[m] = state(target, like, m);
    }

    /** Metadata the mod never gave the block reads as the row for all of it, else as its lowest value. */
    private static void finish(Entry e) {
        BlockState rest = e.states[16];
        for (int m = 0; rest == null && m < 16; m++) rest = e.states[m];
        BlockState[] out = new BlockState[16];
        for (int m = 0; m < 16; m++) out[m] = e.states[m] != null ? e.states[m] : rest;
        e.states = out;
    }

    private static java.util.List<Integer> metas(String spec) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (String part : spec.split(",")) {
            int dash = part.indexOf('-');
            int from = Integer.parseInt(dash < 0 ? part : part.substring(0, dash)), to = dash < 0 ? from : Integer.parseInt(part.substring(dash + 1));
            for (int m = from; m <= to; m++) out.add(m);
        }
        return out;
    }

    static BlockState state(String target, String like, int meta) {
        int bracket = target.indexOf('[');
        String id = bracket < 0 ? target : target.substring(0, bracket);
        BlockState out = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id)).orElseThrow(() -> new IllegalStateException("ids.tsv: no block " + id)).defaultBlockState();
        if (!like.isEmpty()) {
            int legacy = VanillaFlattening.blockId(like);
            if (legacy < 0) throw new IllegalStateException("ids.tsv: no old block " + like);
            BlockState from = VanillaFlattening.state(legacy, meta);
            for (Property<?> p : from.getProperties()) out = copy(out, p, from);
        }
        if (bracket >= 0) {
            for (String pair : target.substring(bracket + 1, target.length() - 1).split(",")) {
                int eq = pair.indexOf('=');
                out = set(out, pair.substring(0, eq), pair.substring(eq + 1), target);
            }
        }
        return out;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState out, Property<T> p, BlockState from) {
        Property<?> own = out.getBlock().getStateDefinition().getProperty(p.getName());
        return own == null ? out : set(out, own.getName(), p.getName(from.getValue(p)), from.toString());
    }

    private static BlockState set(BlockState state, String name, String value, String where) {
        Property<?> p = state.getBlock().getStateDefinition().getProperty(name);
        if (p == null) throw new IllegalStateException("ids.tsv: " + where + " has no property " + name);
        return set(state, p, value, where);
    }

    private static <T extends Comparable<T>> BlockState set(BlockState state, Property<T> p, String value, String where) {
        T v = p.getValue(value).orElseThrow(() -> new IllegalStateException("ids.tsv: " + where + ": " + p.getName() + " cannot be " + value));
        return state.setValue(p, v);
    }

    private static Entry live(Map<String, Entry> map, String name) {
        Entry e = map.get(name);
        if (e == null) e = map.get(BackportSwitches.lower(name));
        return e != null && BackportSwitches.replaced(e.mod, e.switches) ? e : null;
    }

    /** The row of the mod's block {@code name} ("mod:name") when the game's own block takes its place, or null. */
    static Entry block(String name) {
        if (!BackportSwitches.any()) return null;
        load();
        return live(blocks, name);
    }

    /** The row of the mod's item, an item block's included. */
    static Entry item(String name) {
        if (!BackportSwitches.any()) return null;
        load();
        Entry e = live(items, name);
        return e != null ? e : live(blocks, name);
    }

    /** Whether the table has a block row for this name, whatever is switched on. */
    static boolean known(String name) {
        load();
        return blocks.containsKey(name) || blocks.containsKey(BackportSwitches.lower(name)) || name.equals(BackportBoxes.NAME);
    }

    /** Whether the table has an item for this name, a block's included. */
    static boolean knownItem(String name) {
        load();
        return items.containsKey(name) || items.containsKey(BackportSwitches.lower(name)) || known(name);
    }

    static Map<String, Entry> allBlocks() {
        load();
        return blocks;
    }

    static Map<String, Entry> allItems() {
        load();
        return items;
    }

    /** The game's state for the mod's block {@code name} with {@code meta}, or null when the block is (still) the mod's own. */
    public static BlockState stateOf(String name, int meta) {
        Entry e = block(name);
        return e == null ? null : e.states[meta & 15];
    }
}
