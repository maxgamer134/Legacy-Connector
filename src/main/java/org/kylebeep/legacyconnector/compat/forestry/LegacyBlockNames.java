package org.kylebeep.legacyconnector.compat.forestry;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.kylebeep.legacyconnector.compat.forestry.machines.ForestryMachines;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OriginalBlocks1710;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaEquivalents;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo;

/**
 * Forestry 4's blocks ({@code GameRegistry.findBlock("Forestry", "factory")}, metadata 1 the carpenter) as the Forestry CE blocks that replaced them: one
 * legacy block a name, its metadata told apart as Forestry 4's registries numbered them. Placing one sets CE's block, and CE's block reads back as it.
 * <p>
 * Left out: the woods and the candle, whose kind was in the tile entity and the stack's tag, farm blocks (their brick too), and what CE does not have
 * (mail). A metadata value without a CE block stands for the first one its name has, as with the items ({@link LegacyItemNames}).
 */
final class LegacyBlockNames {
    private LegacyBlockNames() {}

    /** Forestry 4 name to CE paths by metadata (null: none). A block of another namespace is placed, but goes on reading as itself. */
    static final Map<String, String[]> NAMES = new LinkedHashMap<>();

    /** Machines Forestry CE dropped, which this mod has ({@link ForestryMachines}). */
    private static final String OWN = "legacyconnector:";

    /**
     * The blocks without a tile entity, and the hives ({@link OldHives}); an original world's become the CE ones. Of the other names only this mod's own
     * machines are placed there, which read what Forestry 4's saved; what CE's machines cannot take over is kept as it was.
     */
    private static final java.util.Set<String> PLAIN = java.util.Set.of("soil", "resources", "resourceStorage", "beehives");

    private static void name(String legacy, String... modernByMeta) {
        NAMES.put(legacy, modernByMeta);
    }

    static {
        name("core", "analyzer", "escritoire");
        // two names place this chest; a placed one reads as the first, and this was the name of the chest block
        name("apicultureChest", "apiarists_chest");
        name("apiculture", "apiary", "apiarists_chest", "bee_house");
        name("arboriculture", "arborists_chest");
        name("lepidopterology", "lepidopterists_chest");
        name("alveary", "alveary_block", "alveary_block", "alveary_swarmer", "alveary_fan", "alveary_heater", "alveary_hygroregulator",
                "alveary_stabilizer", "alveary_sieve"); // 1: the entrance, a look of the plain block now
        name("beehives", null, "forest_hive", "meadows_hive", "modest_hive", "tropical_hive", "ender_hive", "wintry_hive", "marshy_hive", "swarm_hive");
        name("factory", "bottler", "carpenter", "centrifuge", "fermenter", "moistener", "squeezer", "still", "rainmaker");
        name("factory2", "thermionic_fabricator", OWN + ForestryMachines.RAIN_TANK, "worktable");
        name("engine", OWN + ForestryMachines.ELECTRICAL_ENGINE, "peat_engine", "biogas_engine", OWN + ForestryMachines.BIO_GENERATOR, "clockwork_engine");
        // the lower two bits are the kind, the upper two the maturity of bog earth, which is peat at 3
        name("soil", "humus", "bog_earth#0", null, null, null, "bog_earth#1", null, null, null, "bog_earth#2", null, null, null, "bog_earth#3");
        name("resources", "apatite_ore", "minecraft:copper_ore", "tin_ore");
        name("resourceStorage", "apatite_block", "minecraft:copper_block", "tin_block", "bronze_block");
    }

    /** Registers every name that has a CE block; returns how many. Runs once, after the modern registries are filled. */
    static int install() {
        return install(id -> BuiltInRegistries.BLOCK.getOptional(id).orElse(null));
    }

    static int install(Function<ResourceLocation, net.minecraft.world.level.block.Block> modern) {
        int done = 0;
        for (var e : NAMES.entrySet()) {
            BlockState[] places = new BlockState[16];
            BlockState[] reads = new BlockState[16];
            BlockState first = null;
            for (int meta = 0; meta < e.getValue().length; meta++) {
                String path = e.getValue()[meta];
                BlockState state = path == null ? null : state(path, modern);
                if (state == null) continue;
                if (first == null) first = state;
                places[meta] = state;
                if (path.indexOf(':') < 0) reads[meta] = state;
            }
            if (first == null) continue;
            install("Forestry:" + e.getKey(), first, places, reads);
            done++;
        }
        OriginalBlocks1710.originalTile(OldHives.TILE, new OldHives());
        return done;
    }

    private static BlockState state(String path, Function<ResourceLocation, net.minecraft.world.level.block.Block> modern) {
        int hash = path.indexOf('#');
        String id = hash < 0 ? path : path.substring(0, hash);
        var block = modern.apply(id.indexOf(':') < 0 ? ResourceLocation.fromNamespaceAndPath("forestry", id) : ResourceLocation.parse(id));
        if (block == null) return null;
        BlockState state = block.defaultBlockState();
        if (hash < 0 || !(block.getStateDefinition().getProperty("maturity") instanceof IntegerProperty maturity)) return state;
        int value = Integer.parseInt(path.substring(hash + 1));
        return maturity.getPossibleValues().contains(value) ? state.setValue(maturity, value) : null;
    }

    /** The kinds that are blocks of this mod: they are placed by the name, but read as themselves. */
    private static BlockState[] own(BlockState[] places, BlockState[] reads) {
        BlockState[] own = new BlockState[places.length];
        for (int meta = 0; meta < own.length; meta++) if (reads[meta] == null) own[meta] = places[meta];
        return own;
    }

    private static void install(String name, BlockState first, BlockState[] places, BlockState[] reads) {
        Block block = new Block(new VanillaInfo(name, -1, first.getBlock()));
        BlockBridge.aliasName(name, block);
        OriginalBlocks1710.originalForm(block, PLAIN.contains(name.substring(name.indexOf(':') + 1)) ? places : own(places, reads));
        VanillaEquivalents.standFor(block, places);
        VanillaEquivalents.readAs(block, reads);
        Item item = ItemBridge.fromBlock(block);
        if (item == null) return;
        item.setHasSubtypes(true);
        net.minecraft.world.item.Item[] kinds = new net.minecraft.world.item.Item[16];
        for (int meta = 0; meta < 16; meta++) if (places[meta] != null && places[meta].getBlock().asItem() != Items.AIR) kinds[meta] = places[meta].getBlock().asItem();
        ItemBridge.originalForm(item, OldStacks.form(name, kinds));
        Map<net.minecraft.world.item.Item, Integer> damages = new HashMap<>();
        for (int meta = 0; meta < 16; meta++) {
            if (reads[meta] != null && reads[meta].getBlock().asItem() != Items.AIR) damages.putIfAbsent(reads[meta].getBlock().asItem(), meta);
        }
        VanillaEquivalents.standFor(item, meta -> (meta >= 0 && meta < 16 && places[meta] != null ? places[meta] : first).getBlock().asItem(), damages);
        ItemBridge.standInAdded();
    }
}
