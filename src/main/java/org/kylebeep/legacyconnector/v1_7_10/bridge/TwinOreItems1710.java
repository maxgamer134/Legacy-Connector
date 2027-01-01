package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.v1_12_2.bridge.OreHost;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.adapter.TwinOreItem1710;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Items for the deepslate ore variants of 1.7.10 and older mods ({@code <ore item>_deepslate}), as 1.12.2 variants have. Made after postInit,
 * when the ore dictionary says which blocks and metadata are ores. Only stone ores get one: a block with a variant but no ore name (a mod's
 * plain rock) does not.
 */
public final class TwinOreItems1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");

    /** One variant item: the ore's item, the legacy item and block metadata it stands for. */
    public record Twin(net.minecraft.world.item.Item base, TwinOreItem1710 item, int blockMeta) {}

    private static final Map<net.minecraft.world.item.Item, Twin> BY_BASE = new ConcurrentHashMap<>();
    private static final List<Twin> TWINS = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Variant blocks broken or taken away in the current tick, per position: the game time and the block. */
    private record Broken(net.minecraft.world.level.LevelAccessor level, long pos) {}

    private static final Map<Broken, Map.Entry<Long, net.minecraft.world.level.block.Block>> BROKEN = new ConcurrentHashMap<>();

    static {
        // the last ones stay until 256 more are mined, and each holds its level
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(BROKEN::clear);
    }


    private TwinOreItems1710() {}

    public static List<Twin> all() {
        return TWINS;
    }

    /** The variant of an ore's item, or null. */
    public static net.minecraft.world.item.Item twinItem(net.minecraft.world.item.Item base) {
        Twin t = BY_BASE.get(base);
        return t == null ? null : t.item();
    }

    /** The stack as its variant's item, or null when it has none. */
    public static net.minecraft.world.item.ItemStack twinStack(net.minecraft.world.item.ItemStack stack) {
        var twin = stack.isEmpty() ? null : twinItem(stack.getItem());
        return twin == null ? null : new net.minecraft.world.item.ItemStack(twin.builtInRegistryHolder(), stack.getCount(), stack.getComponentsPatch());
    }

    /**
     * The drops a legacy block named for the block at that place, with a variant's ore as the variant's item where the variant stands or stood until this
     * tick. The list itself when nothing changes; a copy otherwise, the block may keep the one it answered.
     */
    public static ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> dropsAt(ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> drops,
            legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
        if (drops == null || TWINS.isEmpty() || world == null || !(world.mcc$liveLevel() instanceof net.minecraft.world.level.Level level) || level.isClientSide) {
            return drops;
        }
        ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> out = null;
        for (int i = 0; i < drops.size(); i++) {
            var drop = drops.get(i);
            var twin = drop == null || drop.getItem() == null ? null : twinStack(drop.mcc$modern());
            if (twin == null || !standsAt(level, new net.minecraft.core.BlockPos(x, y, z), ((TwinOreItem1710) twin.getItem()).getBlock())) continue;
            var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(twin);
            if (legacy == null || legacy.getItem() == null) continue;
            if (out == null) out = new ArrayList<>(drops);
            out.set(i, legacy);
        }
        return out != null ? out : drops;
    }

    private static boolean standsAt(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.Block variant) {
        if (level.getBlockState(pos).getBlock() == variant) return true;
        var broken = BROKEN.get(new Broken(level, pos.asLong()));
        return broken != null && broken.getKey() == level.getGameTime() && broken.getValue() == variant;
    }

    public static synchronized void register() {
        for (Block block : BlockBridge.blocksWithDeepVariant()) {
            try {
                register(block);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("No deepslate ore item for {}: {}", block.getClass().getName(), e.toString());
            }
        }
        if (TWINS.isEmpty()) return;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(TwinOreItems1710::onBreak);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(TwinOreItems1710::onJoin);
        LOG.info("1.7.10 deepslate ore items: {}", TWINS.size());
    }

    private static void register(Block block) {
        if (!(block.mcc$modern instanceof LegacyBlockAdapter base) || base.deepVariant() == null) return;
        if (!(Item.getItemFromBlock(block) instanceof ItemBlock item)) return;
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(base.block());
        if (BlockBridge.nonStoneHost(block)) return; // a generator puts this ore into netherrack, end stone, sand...: no deepslate form
        boolean named = BlockBridge.isOre(block, blockId.getPath());
        List<Integer> metas = new ArrayList<>(item.mcc$variants.keySet());
        metas.sort(java.util.Comparator.reverseOrder()); // metadata 0 last: it becomes the variant block's own item
        for (int meta : metas) {
            var modern = item.mcc$variants.get(meta);
            if (modern == null || base.inOwnRock(item.getMetadata(meta))) continue;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
            ResourceLocation twinId = id.withSuffix("_deepslate");
            if (id.getNamespace().equals("minecraft") || BuiltInRegistries.ITEM.containsKey(twinId)) continue;
            ItemStack stack = new ItemStack(item, 1, meta);
            Map<String, Boolean> names = new LinkedHashMap<>();
            for (int ore : OreDictionary.getOreIDs(stack)) {
                String name = OreDictionary.getOreName(ore);
                if (name.length() > 3 && name.startsWith("ore") && Character.isUpperCase(name.charAt(3))) names.put(name, true);
            }
            // "Block of Cavenium" (ore dictionary blockCavenium only) shares the ore's block but is no ore: no deepslate item
            if (BlockFlattening1710.isStorageSubtype(item, meta)) continue;
            if (names.isEmpty() && !named) continue;
            if (names.keySet().stream().anyMatch(n -> n.startsWith("oreNether") || n.startsWith("oreEnd"))) continue;
            List<String> texts = new ArrayList<>(names.keySet());
            texts.add(id.getPath());
            try {
                String unlocalized = item.getUnlocalizedName(stack);
                if (unlocalized != null) texts.add(unlocalized);
            } catch (RuntimeException | LinkageError e) {
                // the registry name and the ore names tell
            }
            if (OreHost.of(texts, null) != null) continue;
            if (OreHost.inOtherRock(texts)) {
                base.sitsInOwnRock(item.getMetadata(meta));
                BlockBridge.aliasRenamed(BuiltInRegistries.ITEM, twinId, id); // an earlier build's deepslate item reads as the ore itself
                org.kylebeep.legacyconnector.core.TwinNames.note("1.7.10", BuiltInRegistries.ITEM, twinId, id);
                continue;
            }
            int blockMeta = org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.meta(item.getMetadata(meta));
            var twin = new TwinOreItem1710(base, base.deepVariant(), item, meta, org.kylebeep.legacyconnector.core.host.HostProperties.item());
            // the twin's subtype block of this metadata, set before registering: that is when the block learns its item
            if (base.deepVariant().stateForMeta(blockMeta).getBlock() instanceof LegacyBlockAdapter member && member != base.deepVariant()) {
                twin.setFlattenedBlock(member);
            }
            LegacyRegistrar.register(BuiltInRegistries.ITEM, twinId, (net.minecraft.world.item.Item) twin);
            org.kylebeep.legacyconnector.core.TwinNames.note("1.7.10", BuiltInRegistries.ITEM, twinId, id);
            net.minecraft.world.item.Item.BY_BLOCK.put(twin.getBlock(), twin);
            Twin t = new Twin(modern, twin, blockMeta);
            TWINS.add(t);
            BY_BASE.put(modern, t);
        }
    }

    private static void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (!(event.getState().getBlock() instanceof LegacyBlockAdapter a) || !a.isDeepVariant()
                || !(event.getLevel() instanceof net.minecraft.world.level.Level level)) return;
        removed(level, event.getPos(), a.block());
    }

    /** A variant block goes: also through a tool or machine that sets the place to air and tells nobody, before it asks the block for its drops. */
    public static void removed(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.Block variant) {
        if (level.isClientSide || TWINS.isEmpty()) return;
        long now = level.getGameTime();
        if (BROKEN.size() > 256) BROKEN.values().removeIf(e -> e.getKey() != now);
        BROKEN.put(new Broken(level, pos.asLong()), Map.entry(now, variant));
    }

    /** The legacy drop code only knows the ore's own item: that item appearing where the variant was just mined is the variant's. */
    private static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (BROKEN.isEmpty() || event.loadedFromDisk() || !(event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity entity)) return;
        var twin = twinStack(entity.getItem());
        if (twin == null) return;
        var broken = BROKEN.get(new Broken(event.getLevel(), entity.blockPosition().asLong()));
        if (broken == null || broken.getKey() != event.getLevel().getGameTime()
                || ((TwinOreItem1710) twin.getItem()).getBlock() != broken.getValue()) return;
        entity.setItem(twin);
    }
}
