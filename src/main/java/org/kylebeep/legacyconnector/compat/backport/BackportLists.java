package org.kylebeep.legacyconnector.compat.backport;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockCrops;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFlower;
import legacyconnector.v1_7_10.net.minecraft.block.BlockStem;
import legacyconnector.v1_7_10.net.minecraft.block.IGrowable;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.pack.DataMapFiles;
import org.kylebeep.legacyconnector.core.tags.TagFiles;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * What a back-port mod's composter and bees took from other mods, for the game's composter and bees that stand in for them: the composter list becomes the
 * data map {@code neoforge:compostables}, the bees' flowers the tags {@code minecraft:flowers}, and their crops grow under the game's bee.
 */
public final class BackportLists {
    private static final int ANY = Short.MAX_VALUE;
    private static volatile Set<Block> crops = Set.of();

    private BackportLists() {}

    private static boolean on(String mod, String switches) {
        return BackportSwitches.any() && BackportSwitches.replaced(mod, switches) && !BackportSwitches.offBefore(mod, switches);
    }

    /** The generated data pack's part. */
    public static void data(Map<String, Supplier<byte[]>> out) {
        if (!BackportSwitches.any()) return;
        if (on(BackportHosted.MOD, "enableComposter")) compost(out, BackportHosted.map("api.CompostingRegistry", "getComposts"));
        if (on(BackportHosted.MOD, "enableBees")) {
            bees(out, BackportHosted.list("api.BeePlantRegistry", "BEE_FLOWERS"), BackportHosted.list("api.BeePlantRegistry", "BEE_CROPS"), BlockBridge.modBlocks());
        } else {
            crops = Set.of();
        }
    }

    /** Changes when a mod or script changed one of the lists after the data pack was made ({@code LegacyRecipeSync}). */
    public static long digest() {
        if (!BackportSwitches.any()) return 0;
        long h = 0;
        for (Map.Entry<?, ?> e : new ArrayList<>(BackportHosted.map("api.CompostingRegistry", "getComposts").entrySet())) {
            if (e.getKey() instanceof ItemStack k) h += (System.identityHashCode(k.getItem()) * 31L + k.getItemDamage()) * 31 + String.valueOf(e.getValue()).hashCode();
        }
        return h * 31 + BackportHosted.list("api.BeePlantRegistry", "BEE_FLOWERS").size() * 1000L + BackportHosted.list("api.BeePlantRegistry", "BEE_CROPS").size();
    }

    static void compost(Map<String, Supplier<byte[]>> out, Map<?, ?> composts) {
        Map<String, JsonElement> values = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : new ArrayList<>(composts.entrySet())) {
            if (!(e.getKey() instanceof ItemStack stack) || stack.getItem() == null || !(e.getValue() instanceof Integer percent) || percent <= 0) continue;
            // the mod counted a whole layer per 100 percent; the game's composter gives one at most
            float chance = Math.min(1F, percent / 100F);
            for (net.minecraft.world.item.Item modern : items(stack.getItem(), stack.getItemDamage())) {
                Identifier id = BuiltInRegistries.ITEM.getKey(modern);
                if (ComposterBlock.COMPOSTABLES.containsKey(modern)) {
                    // the game's own chance stands; only one that a mod or script gave an item 1.7.10 had differs from it (the mod's list is the game's)
                    if (stack.getItem().mcc$vanilla == null || stack.getItem().mcc$vanilla.legacyId() < 0 || ComposterBlock.COMPOSTABLES.getFloat(modern) == chance) continue;
                }
                values.putIfAbsent(id.toString(), new JsonPrimitive(chance));
            }
        }
        DataMapFiles.add(out, "item/compostables", values);
    }

    /** The modern items of a legacy item's value; the wildcard is all of them. */
    private static Set<net.minecraft.world.item.Item> items(Item item, int meta) {
        Set<net.minecraft.world.item.Item> out = new LinkedHashSet<>();
        for (int m : metas(item, meta)) {
            net.minecraft.world.item.ItemStack modern = ItemBridge.toModern(item, 1, m);
            if (!modern.isEmpty() && !modern.is(net.minecraft.world.item.Items.BARRIER)) out.add(modern.getItem());
        }
        return out;
    }

    static List<Integer> metas(Item item, int meta) {
        if (meta != ANY) return List.of(meta);
        if (!item.mcc$variants.isEmpty()) return new ArrayList<>(item.mcc$variants.keySet());
        if (!item.getHasSubtypes()) return List.of(0);
        List<Integer> all = new ArrayList<>();
        for (int m = 0; m < 16; m++) all.add(m);
        return all;
    }

    static void bees(Map<String, Supplier<byte[]>> out, java.util.Collection<?> flowers, java.util.Collection<?> grown, List<Block> hosted) {
        Set<String> blocks = new LinkedHashSet<>();
        Set<String> items = new LinkedHashSet<>();
        Set<Block> crop = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object o : flowers) {
            BackportHosted.Mapping m = BackportHosted.mapping(o);
            if (m != null) flower(m.block(), m.meta(), blocks, items);
        }
        for (Object o : grown) if (o instanceof Block b) crop.add(b);
        // the mod's own rule at the end of loading (BeePlantRegistry.init), which it skips when its bees are off: every mod's flowers, crops and stems
        for (Block b : hosted) {
            if (b instanceof BlockFlower) flower(b, ANY, blocks, items);
            if (b instanceof BlockCrops || b instanceof BlockStem) crop.add(b);
        }
        crops = crop;
        if (blocks.isEmpty()) return;
        TagFiles.add(out, "block", "minecraft:flowers", blocks);
        if (!items.isEmpty()) TagFiles.add(out, "item", "minecraft:flowers", items);
    }

    private static void flower(Block block, int meta, Set<String> blocks, Set<String> items) {
        if (block.mcc$modern == null && block.mcc$vanilla == null) return;
        for (int m = meta == ANY ? 0 : meta; m <= (meta == ANY ? 15 : meta); m++) {
            BlockState state = BlockBridge.toModern(block, m);
            if (!state.isAir()) blocks.add(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        }
        Item item = ItemBridge.fromBlock(block);
        if (item != null) for (var modern : items(item, meta)) items.add(BuiltInRegistries.ITEM.getKey(modern).toString());
    }

    /** A bee with pollen is over {@code state}: a crop of the list that can grow gets one step older. True when it did. */
    public static boolean grow(ServerLevel level, BlockPos pos, BlockState state) {
        Set<Block> known = crops;
        if (known.isEmpty() || !(state.getBlock() instanceof LegacyBlockAdapter)) return false;
        Block crop = BlockBridge.rawLegacyBlock(state);
        if (!(crop instanceof IGrowable growable) || !known.contains(crop)) return false;
        World world = World.mcc$wrap(level);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!growable.canFertilize(world, x, y, z, false) || !growable.shouldFertilize(world, world.rand, x, y, z)) return false;
        world.setBlockMetadataWithNotify(x, y, z, world.getBlockMetadata(x, y, z) + 1, 2);
        level.levelEvent(2011, pos, 15); // the game's sparkle for a crop its bee grew
        return true;
    }
}
