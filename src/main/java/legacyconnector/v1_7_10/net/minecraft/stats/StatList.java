package legacyconnector.v1_7_10.net.minecraft.stats;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;

/** Vanilla statistic lists; mods insert into them and read the general stats by field. */
public class StatList {
    public static final Map<String, StatBase> oneShotStats = new HashMap<>();
    public static final List<StatBase> allStats = new ArrayList<>();
    public static final List<StatBase> generalStats = new ArrayList<>();
    public static final List<StatBase> itemStats = new ArrayList<>();
    public static final List<StatBase> objectMineStats = new ArrayList<>();

    public static final StatBase[] mineBlockStatArray = new StatBase[4096];
    public static final StatBase[] objectCraftStats = new StatBase[32000];
    public static final StatBase[] objectUseStats = new StatBase[32000];
    public static final StatBase[] objectBreakStats = new StatBase[32000];

    public static final StatBase leaveGameStat = basic("stat.leaveGame", StatBase.simpleStatType);
    public static final StatBase minutesPlayedStat = basic("stat.playOneMinute", StatBase.timeStatType);
    public static final StatBase distanceWalkedStat = basic("stat.walkOneCm", StatBase.distanceStatType);
    public static final StatBase distanceSwumStat = basic("stat.swimOneCm", StatBase.distanceStatType);
    public static final StatBase distanceFallenStat = basic("stat.fallOneCm", StatBase.distanceStatType);
    public static final StatBase distanceClimbedStat = basic("stat.climbOneCm", StatBase.distanceStatType);
    public static final StatBase distanceFlownStat = basic("stat.flyOneCm", StatBase.distanceStatType);
    public static final StatBase distanceDoveStat = basic("stat.diveOneCm", StatBase.distanceStatType);
    public static final StatBase distanceByMinecartStat = basic("stat.minecartOneCm", StatBase.distanceStatType);
    public static final StatBase distanceByBoatStat = basic("stat.boatOneCm", StatBase.distanceStatType);
    public static final StatBase distanceByPigStat = basic("stat.pigOneCm", StatBase.distanceStatType);
    /** Distance by horse. */
    public static final StatBase field_151185_q = basic("stat.horseOneCm", StatBase.distanceStatType);
    public static final StatBase jumpStat = basic("stat.jump", StatBase.simpleStatType);
    public static final StatBase dropStat = basic("stat.drop", StatBase.simpleStatType);
    public static final StatBase damageDealtStat = counted("stat.damageDealt", StatBase.simpleStatType);
    public static final StatBase damageTakenStat = counted("stat.damageTaken", StatBase.simpleStatType);
    public static final StatBase deathsStat = counted("stat.deaths", StatBase.simpleStatType);
    public static final StatBase mobKillsStat = counted("stat.mobKills", StatBase.simpleStatType);
    public static final StatBase animalsBredStat = counted("stat.animalsBred", StatBase.simpleStatType);
    public static final StatBase playerKillsStat = counted("stat.playerKills", StatBase.simpleStatType);
    public static final StatBase fishCaughtStat = counted("stat.fishCaught", StatBase.simpleStatType);
    /** Junk and treasure fished. */
    public static final StatBase field_151183_A = counted("stat.junkFished", StatBase.simpleStatType);
    public static final StatBase field_151184_B = counted("stat.treasureFished", StatBase.simpleStatType);

    /** The figures that need the achievement of an open inventory first. */
    private static StatBase counted(String key, IStatType type) {
        return new StatBasic(key, new ChatComponentTranslation(key), type).registerStat();
    }

    private static StatBase basic(String key, IStatType type) {
        return new StatBasic(key, new ChatComponentTranslation(key), type).initIndependentStat().registerStat();
    }

    public static void func_151178_a() {
    }

    /** What {@link #mcc$fill} put into the lists the last time. */
    private static final java.util.Set<StatBase> PER_OBJECT = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /**
     * The figures per block and item under their numbers, as 1.7.10 made them once everything was registered: a mod whose block harvests itself counts with
     * {@code player.addStat(StatList.mineBlockStatArray[Block.getIdFromBlock(this)], 1)}. They count in the modern statistics of the block or item. Asked for
     * again when the numbers change; what a mod put into a place itself stays.
     */
    public static synchronized void mcc$fill() {
        allStats.removeIf(PER_OBJECT::contains);
        itemStats.removeIf(PER_OBJECT::contains);
        objectMineStats.removeIf(PER_OBJECT::contains);
        oneShotStats.values().removeIf(PER_OBJECT::contains);
        for (StatBase[] array : new StatBase[][] {mineBlockStatArray, objectCraftStats, objectUseStats, objectBreakStats}) {
            for (int i = 0; i < array.length; i++) if (array[i] != null && PER_OBJECT.contains(array[i])) array[i] = null;
        }
        PER_OBJECT.clear();
        for (Object o : legacyconnector.v1_7_10.net.minecraft.block.Block.blockRegistry) {
            if (!(o instanceof legacyconnector.v1_7_10.net.minecraft.block.Block block) || !block.getEnableStats()) continue;
            var item = legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(block);
            if (item == null) continue;
            StatBase stat = mcc$add(mineBlockStatArray, legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(block), "stat.mineBlock", item,
                    () -> new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(block),
                    () -> org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block, 0) instanceof net.minecraft.world.level.block.state.BlockState s && !s.isAir()
                            ? net.minecraft.stats.Stats.BLOCK_MINED.get(s.getBlock()) : null);
            if (stat != null) objectMineStats.add(stat);
        }
        mcc$merge(mineBlockStatArray);
        for (Object o : legacyconnector.v1_7_10.net.minecraft.item.Item.itemRegistry) {
            if (!(o instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item)) continue;
            int id = legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(item);
            StatBase used = mcc$perItem(objectUseStats, id, "stat.useItem", item, net.minecraft.stats.Stats.ITEM_USED);
            if (used != null && !(item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock)) itemStats.add(used);
            // 1.7.10 gave a "crafted" figure to what a recipe or furnace makes; recipes come later here, so every item has its own
            mcc$perItem(objectCraftStats, id, "stat.craftItem", item, net.minecraft.stats.Stats.ITEM_CRAFTED);
            if (item.isDamageable()) mcc$perItem(objectBreakStats, id, "stat.breakItem", item, net.minecraft.stats.Stats.ITEM_BROKEN);
        }
        mcc$merge(objectUseStats);
        mcc$merge(objectBreakStats);
        mcc$merge(objectCraftStats);
    }

    private static StatBase mcc$perItem(StatBase[] to, int id, String key, legacyconnector.v1_7_10.net.minecraft.item.Item item,
            net.minecraft.stats.StatType<net.minecraft.world.item.Item> type) {
        return mcc$add(to, id, key, item, () -> new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item), () -> {
            var modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item));
            return modern.isEmpty() ? null : type.get(modern.getItem());
        });
    }

    private static StatBase mcc$add(StatBase[] to, int id, String key, legacyconnector.v1_7_10.net.minecraft.item.Item item,
            java.util.function.Supplier<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> shown, java.util.function.Supplier<net.minecraft.stats.Stat<?>> modern) {
        if (id < 0 || id >= to.length || to[id] != null) return null;
        StatBase stat = new StatCrafting(key + "." + id, () -> new ChatComponentTranslation(key, shown.get().func_151000_E()), item).mcc$bind(modern);
        to[id] = stat;
        PER_OBJECT.add(stat);
        allStats.add(stat);
        oneShotStats.put(stat.statId, stat);
        return stat;
    }

    /** Blocks of two states count as one: the first of each pair takes the second's figure (or gives it its own). */
    private static void mcc$merge(StatBase[] stats) {
        legacyconnector.v1_7_10.net.minecraft.block.Block[][] pairs = {
                {Blocks.water, Blocks.flowing_water}, {Blocks.lava, Blocks.flowing_lava}, {Blocks.lit_pumpkin, Blocks.pumpkin}, {Blocks.lit_furnace, Blocks.furnace},
                {Blocks.lit_redstone_ore, Blocks.redstone_ore}, {Blocks.powered_repeater, Blocks.unpowered_repeater}, {Blocks.powered_comparator, Blocks.unpowered_comparator},
                {Blocks.redstone_torch, Blocks.unlit_redstone_torch}, {Blocks.lit_redstone_lamp, Blocks.redstone_lamp}, {Blocks.red_mushroom, Blocks.brown_mushroom},
                {Blocks.double_stone_slab, Blocks.stone_slab}, {Blocks.double_wooden_slab, Blocks.wooden_slab}, {Blocks.grass, Blocks.dirt}, {Blocks.farmland, Blocks.dirt}};
        for (var pair : pairs) {
            int a = legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(pair[0]), b = legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(pair[1]);
            if (a < 0 || b < 0 || a >= stats.length || b >= stats.length) continue;
            if (stats[a] != null && stats[b] == null) {
                stats[b] = stats[a];
            } else {
                StatBase gone = stats[a];
                if (gone != null && gone != stats[b]) {
                    allStats.removeIf(s -> s == gone);
                    objectMineStats.removeIf(s -> s == gone);
                    generalStats.removeIf(s -> s == gone);
                }
                stats[a] = stats[b];
            }
        }
    }

    public static StatBase getOneShotStat(String id) {
        return oneShotStats.get(id);
    }
}
