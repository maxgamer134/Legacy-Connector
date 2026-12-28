package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/**
 * The block side of ore dictionary tags. The ore dictionary lists item stacks, so only item tags were written and an ore, storage block, log or
 * sapling had its tag in the inventory but not in the world (veins, tree fellers and modern recipes check block tags). A block gets the tag when
 * every item that places it is in the item tag, so a block that keeps unrelated subtypes in one block is not tagged whole. Blocks that answer
 * Forge's {@code isWood} with true are logs whatever the mod named them in the ore dictionary (RedPower's rubber wood is "woodRubber"),
 * unless they are something made of wood: before 1.7 {@code isWood} only meant "leaves next to me do not decay", and Forestry's planks and
 * fences answer it too.
 */
public final class BlockTagMirror {
    private BlockTagMirror() {}

    public static boolean mirrored(Identifier tag) {
        String s = tag.toString();
        return s.startsWith("c:ores/") || s.startsWith("c:storage_blocks/") || s.equals("minecraft:logs") || s.equals("minecraft:planks")
                || s.equals("minecraft:saplings") || s.equals("minecraft:wooden_slabs") || s.equals("minecraft:wooden_stairs");
    }

    /** The mods' block items by block and back; {@code registered}: how many items the registry had (it only grows, and an item keeps its block). */
    private record Placing(int registered, Map<Block, List<String>> items, Map<String, Block> blocks) {}

    private static volatile Placing placing;

    private static Placing placing() {
        Placing known = placing;
        int registered = BuiltInRegistries.ITEM.size();
        if (known != null && known.registered == registered) return known;
        Map<Block, List<String>> out = new LinkedHashMap<>();
        Map<String, Block> blocks = new HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof BlockItem b)) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (id.getNamespace().equals("minecraft")) continue;
            out.computeIfAbsent(b.getBlock(), k -> new java.util.ArrayList<>(1)).add(id.toString());
            blocks.put(id.toString(), b.getBlock());
        }
        return placing = new Placing(registered, out, blocks);
    }

    /** The ids of the mods' blocks all of whose items are in {@code itemIds}. */
    static Set<String> blocksOf(Set<String> itemIds) {
        Set<String> out = new LinkedHashSet<>();
        if (itemIds.isEmpty()) return out;
        Placing known = placing();
        Set<Block> asked = new java.util.HashSet<>();
        for (String id : itemIds) {
            Block block = known.blocks.get(id);
            if (block == null || !asked.add(block)) continue;
            if (itemIds.containsAll(known.items.get(block))) out.add(BuiltInRegistries.BLOCK.getKey(block).toString());
        }
        return out;
    }

    static Set<String> itemsOf(Set<String> blockIds) {
        Set<String> out = new LinkedHashSet<>();
        for (var e : placing().items.entrySet()) {
            if (blockIds.contains(BuiltInRegistries.BLOCK.getKey(e.getKey()).toString())) out.addAll(e.getValue());
        }
        return out;
    }

    /** The mods' leaf blocks: a {@code BlockLeaves} or the leaves material (the rule of the block tag in {@code Data1710}). */
    static Set<String> leafBlocks() {
        Set<String> out = new LinkedHashSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof LegacyBlockAdapter adapter) || !(adapter.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.block.Block legacy)) continue;
            if (org.kylebeep.legacyconnector.v1_7_10.Data1710.isLeaves(legacy)) out.add(BuiltInRegistries.BLOCK.getKey(block).toString());
        }
        return out;
    }

    /** The legacy blocks that say they are wood ({@code Block.isWood}, which tree capitators and leaf decay asked). */
    static Set<String> woodBlocks() {
        Set<String> out = new LinkedHashSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof LegacyBlockAdapter adapter) || !(adapter.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.block.Block legacy)) continue;
            if (!LegacyBlockAdapter.overrides(legacy, "isWood", IBlockAccess.class, int.class, int.class, int.class)) continue;
            if (madeOfWood(legacy)) continue;
            try {
                if (legacy.isWood(null, 0, 0, 0)) out.add(BuiltInRegistries.BLOCK.getKey(block).toString());
            } catch (RuntimeException | LinkageError ignored) {
                // an answer that depends on the block in the world: no tag for the block as a whole
            }
        }
        return out;
    }

    private static boolean madeOfWood(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        if (block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFence || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFenceGate
                || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockStairs || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab
                || block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockDoor) return true;
        for (Class<?> c = block.getClass(); c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (WoodProducts.named(c.getSimpleName())) return true;
        }
        return WoodProducts.named(block.getUnlocalizedName());
    }
}
