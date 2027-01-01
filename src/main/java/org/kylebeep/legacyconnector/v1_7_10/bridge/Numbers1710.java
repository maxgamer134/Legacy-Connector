package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLModIdMappingEvent;
import org.kylebeep.legacyconnector.core.numbers.SavedNumbers;
import org.kylebeep.legacyconnector.core.numbers.WorldNumbers;

/** The world's numbers of 1.7.10 blocks and items (Forge's {@code GameData.injectWorldIDMap} and {@code revertToFrozen}). */
public final class Numbers1710 implements SavedNumbers.Lane {
    record Tables(WorldNumbers blocks, WorldNumbers items) {}

    /** The open world's tables, null for the numbers of the start. Replaced as a whole: chunk threads read numbers while a world opens. */
    static volatile Tables now;

    /** Up to 4095 blocks, up to 31999 items (GameData.MAX_BLOCK_ID, MAX_ITEM_ID); the records' numbers lie among the blocks'. */
    static final WorldNumbers.Space SPACE = new WorldNumbers.Space(BlockBridge.FIRST_MOD_ID, 4096, 32000, n -> n >= 2256 && n <= 2267);

    private final Consumer<FMLModIdMappingEvent> toMods;

    public Numbers1710(Consumer<FMLModIdMappingEvent> toMods) {
        this.toMods = toMods;
    }

    @Override
    public String version() {
        return "1.7.10";
    }

    @Override
    public Map<String, WorldNumbers> build(Map<String, WorldNumbers.Saved> saved, boolean older) {
        return build(BlockBridge.numbered(), ItemBridge.numbered(), saved, older);
    }

    /** A block and an item never share a number below 4096, unless the item is the block's. */
    static Map<String, WorldNumbers> build(List<WorldNumbers.Entry> blocks, List<WorldNumbers.Entry> items, Map<String, WorldNumbers.Saved> saved, boolean older) {
        WorldNumbers.Saved ofItems = saved.getOrDefault("item", WorldNumbers.Saved.NONE);
        java.util.Set<Integer> itemsLow = new java.util.HashSet<>(ofItems.numbers().values());
        WorldNumbers b = WorldNumbers.build(SPACE, blocks, saved.getOrDefault("block", WorldNumbers.Saved.NONE), older, itemsLow::contains);
        java.util.Set<Integer> blocksLow = new java.util.HashSet<>(b.saved().numbers().values());
        return Map.of("block", b, "item", WorldNumbers.build(SPACE, items, ofItems, older, blocksLow::contains));
    }

    @Override
    public void use(Map<String, WorldNumbers> tables, boolean tell) {
        now = tables == null ? null : new Tables(tables.get("block"), tables.get("item"));
        IdCache.invalidate();
        // Forge's own answer to its event, before the mods'
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.rebakeMap();
        legacyconnector.v1_7_10.net.minecraft.stats.StatList.mcc$fill();
        if (!tell) return;
        Map<String, Integer[]> moved = new HashMap<>();
        if (tables != null) {
            tables.get("block").moved().forEach((name, n) -> moved.put("\u0001" + name, new Integer[] {n[0], n[1]}));
            tables.get("item").moved().forEach((name, n) -> {
                if (!ItemBridge.hasItsBlocksNumber(name)) moved.put("\u0002" + name, new Integer[] {n[0], n[1]});
            });
            tables.get("block").moved().forEach((name, n) -> {
                if (ItemBridge.hasItsBlocksNumber(name)) moved.put("\u0002" + name, new Integer[] {n[0], n[1]});
            });
        }
        toMods.accept(new FMLModIdMappingEvent(moved));
    }
}
