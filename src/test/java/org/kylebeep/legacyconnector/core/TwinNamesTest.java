package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201;

/** The deepslate forms of old ores follow every new name of their ore, as block and as item. */
class TwinNamesTest {
    static {
        org.kylebeep.legacyconnector.GameForTests.boot(); // before the registries below: the class may be the first of its process
    }

    private static final Registry<Block> BLOCKS = BuiltInRegistries.BLOCK;
    private static final Registry<Item> ITEMS = BuiltInRegistries.ITEM;
    private static final List<Registry<?>> BOTH = List.of(BLOCKS, ITEMS);

    /** Aliases the test put into the registries for good. */
    private final Map<Registry<?>, List<ResourceLocation>> before = new IdentityHashMap<>();
    /** What the mod says of a name that is gone. */
    private Map<String, String> answers = Map.of();
    /** The blocks and items the mod has: modern id, legacy name, metadata. */
    private final List<Object[]> has = new ArrayList<>();

    private final MissingContent.Lane lane = new MissingContent.Lane() {
        @Override
        public void collect(MissingContent.Names out) {
            for (Object[] e : has) for (var kind : List.of(MissingContent.Kind.BLOCK, MissingContent.Kind.ITEM)) out.add(kind, id((String) e[0]), (String) e[1], (int) e[2]);
        }

        @Override
        public void ask(List<MissingContent.Missing> missing) {
            for (var m : missing) m.target = answers.get(m.name);
        }

        @Override
        public ResourceLocation idOf(MissingContent.Kind kind, Object target, int meta) {
            return id((String) target);
        }
    };

    /** The ores of today: {@code ore} (its subtype 3 is {@code copper_ore}), {@code plain_ore} without a form. */
    private static org.kylebeep.legacyconnector.util.RegistryAsItWas blocks, items;

    @org.junit.jupiter.api.AfterAll
    static void takeOut() throws Exception {
        if (items != null) items.restore();
        if (blocks != null) blocks.restore();
    }

    @BeforeAll
    static void boot() throws Exception {
        MissingContentTest.bootstrapMinecraft();
        blocks = org.kylebeep.legacyconnector.util.RegistryAsItWas.open(BLOCKS);
        items = org.kylebeep.legacyconnector.util.RegistryAsItWas.open(ITEMS);
        for (String path : new String[] {"ore", "ore_deepslate", "copper_ore", "ore_deepslate_3", "plain_ore"}) {
            Registry.register(BLOCKS, id("twintest:" + path), new Block(BlockBehaviour.Properties.of()));
        }
        for (String path : new String[] {"ore", "ore_deepslate", "copper_ore", "copper_ore_deepslate", "plain_ore"}) {
            Registry.register(ITEMS, id("twintest:" + path), new Item(new Item.Properties()));
        }
    }

    @BeforeEach
    void start() {
        MissingContent.onServerStopped();
        MissingContent.resetNames();
        WorldQuestion.begin();
        for (var r : BOTH) before.put(r, List.copyOf(MissingMappings1201.aliasMap(r).keySet()));
        TwinNames.note("1.7.10", BLOCKS, id("twintest:ore_deepslate"), id("twintest:ore"));
        TwinNames.note("1.7.10", BLOCKS, id("twintest:ore_deepslate_3"), id("twintest:copper_ore"), id("twintest:ore"));
        TwinNames.note("1.7.10", ITEMS, id("twintest:ore_deepslate"), id("twintest:ore"));
        TwinNames.note("1.7.10", ITEMS, id("twintest:copper_ore_deepslate"), id("twintest:copper_ore"));
        has.add(new Object[] {"twintest:ore", "twintest:ore", 0});
        has.add(new Object[] {"twintest:copper_ore", "twintest:ore", 3});
    }

    @AfterEach
    void end() {
        MissingContent.onServerStopped();
        MissingContent.resetNames();
        WorldQuestion.begin();
        for (var r : BOTH) MissingMappings1201.aliasMap(r).keySet().retainAll(before.get(r));
        TwinNames.forget("1.7.10");
    }

    private static ResourceLocation id(String s) {
        return ResourceLocation.parse(s);
    }

    /** What the name finds, or null. */
    private static String now(Registry<?> registry, String name) {
        ResourceLocation to = registry.resolve(id(name));
        return registry.containsKey(to) ? to.toString() : null;
    }

    private static CompoundTag entry(String k, String other, String v, int meta) {
        CompoundTag t = new CompoundTag();
        t.putString("K", k);
        t.putString(other, v);
        if (meta != 0) t.putInt("M", meta);
        return t;
    }

    private static CompoundTag world(ListTag blocks, ListTag items, ListTag twinBlocks, ListTag twinItems) {
        CompoundTag root = new CompoundTag(), names = new CompoundTag(), kinds = new CompoundTag();
        kinds.put("block", blocks);
        kinds.put("item", items);
        if (twinBlocks != null) {
            CompoundTag twins = new CompoundTag();
            twins.put("block", twinBlocks);
            twins.put("item", twinItems);
            kinds.put("twins", twins);
        }
        names.put("1.7.10", kinds);
        root.put("names", names);
        return root;
    }

    private static ListTag list(CompoundTag... entries) {
        ListTag l = new ListTag();
        l.addAll(List.of(entries));
        return l;
    }

    private void read(CompoundTag saved) {
        WorldQuestion.begin();
        MissingContent.read(saved, Map.of("1.7.10", lane));
    }

    @Test
    void aDroppedPrefixIsDroppedFromTheFormsToo() {
        BLOCKS.addAlias(id("twintest:tile.ore"), id("twintest:ore"));
        BLOCKS.addAlias(id("twintest:tile.ore_3"), id("twintest:copper_ore"));
        ITEMS.addAlias(id("twintest:tile.ore"), id("twintest:ore"));
        ITEMS.addAlias(id("twintest:tile.ore_3"), id("twintest:copper_ore"));
        TwinNames.aliasFormer();
        assertEquals("twintest:ore_deepslate", now(BLOCKS, "twintest:tile.ore_deepslate"));
        assertEquals("twintest:ore_deepslate_3", now(BLOCKS, "twintest:tile.ore_deepslate_3"));
        assertEquals("twintest:ore_deepslate", now(ITEMS, "twintest:tile.ore_deepslate"));
        assertEquals("twintest:copper_ore_deepslate", now(ITEMS, "twintest:tile.ore_3_deepslate"));
    }

    @Test
    void aSubtypeRenamedAtAServerStart() {
        ITEMS.addAlias(id("twintest:first_ore"), id("twintest:copper_ore"));
        TwinNames.aliasFormer(ITEMS, id("twintest:first_ore"));
        assertEquals("twintest:copper_ore_deepslate", now(ITEMS, "twintest:first_ore_deepslate"));
    }

    @Test
    void theModRenamesItsOre() {
        answers = Map.of("twintest:rock", "twintest:ore");
        ListTag ore = list(entry("twintest:rock", "N", "twintest:rock", 0));
        read(world(ore, ore.copy(), null, null)); // of a build without the list
        for (var r : BOTH) assertEquals("twintest:ore_deepslate", now(r, "twintest:rock_deepslate"));
        assertEquals("twintest:ore_deepslate_3", now(BLOCKS, "twintest:rock_deepslate_3"));
        CompoundTag saved = MissingContent.write(Map.of("1.7.10", lane)).copy();
        MissingContent.onServerStopped();
        for (var r : BOTH) assertNull(now(r, "twintest:rock_deepslate"), "gone with the world");
        answers = Map.of();
        read(saved);
        for (var r : BOTH) assertEquals("twintest:ore_deepslate", now(r, "twintest:rock_deepslate"), "and there at the next opening");
    }

    @Test
    void theLayerCallsASubtypeSomethingElse() {
        // the world's list of blocks alone tells that this was subtype 3 of "rock"
        ListTag ores = list(entry("twintest:rock", "N", "twintest:ore", 0), entry("twintest:rock_red_ore", "N", "twintest:ore", 3));
        read(world(ores, ores.copy(), null, null));
        assertEquals("twintest:ore_deepslate_3", now(BLOCKS, "twintest:rock_deepslate_3"));
        assertEquals("twintest:ore_deepslate", now(BLOCKS, "twintest:rock_deepslate"));
        assertEquals("twintest:copper_ore_deepslate", now(ITEMS, "twintest:rock_red_ore_deepslate"));
    }

    @Test
    void anotherModsOreHasItsOwnFormOrNone() {
        answers = Map.of("twintest:rock", "minecraft:iron_ore", "twintest:rock_two_ore", "twintest:plain_ore");
        ListTag ores = list(entry("twintest:rock", "N", "twintest:rock", 0), entry("twintest:rock_two_ore", "N", "twintest:rock_two_ore", 0));
        read(world(ores, ores.copy(), null, null));
        for (var r : BOTH) {
            assertEquals("minecraft:deepslate_iron_ore", now(r, "twintest:rock_deepslate"));
            assertEquals("twintest:plain_ore", now(r, "twintest:rock_two_ore_deepslate"));
        }
    }

    @Test
    void theFormsAreInTheSavedNamesAndNotAmongTheMods() {
        CompoundTag kinds = MissingContent.write(Map.of("1.7.10", lane)).getCompound("names").getCompound("1.7.10");
        assertEquals(list(entry("twintest:ore_deepslate", "B", "twintest:ore", 0), entry("twintest:ore_deepslate_3", "B", "twintest:copper_ore", 0)),
                kinds.getCompound("twins").get("block"));
        assertEquals(list(entry("twintest:ore_deepslate", "B", "twintest:ore", 0), entry("twintest:copper_ore_deepslate", "B", "twintest:copper_ore", 0)),
                kinds.getCompound("twins").get("item"));
        for (String kind : new String[] {"block", "item"}) assertEquals(2, kinds.getList(kind, 10).size(), "0.6.3 reads these two lists");
        CompoundTag saved = new CompoundTag();
        saved.put("names", new CompoundTag());
        saved.getCompound("names").put("1.7.10", kinds);
        assertNull(SavedNames.problem(saved));
        assertTrue(SavedNames.unknown(saved).isEmpty());
        read(saved);
        assertNull(WorldQuestion.take(), "nothing is missing");
    }

    @Test
    void aFormThisBuildDoesNotMakeIsItsOre() {
        ListTag ore = list(entry("twintest:plain_ore", "N", "twintest:plain", 0)), form = list(entry("twintest:plain_ore_deepslate", "B", "twintest:plain_ore", 0));
        read(world(ore, ore.copy(), form, form.copy()));
        for (var r : BOTH) assertEquals("twintest:plain_ore", now(r, "twintest:plain_ore_deepslate"));
        assertNull(WorldQuestion.take());
    }

    @Test
    void aFormWithoutItsOreIsAskedAbout() {
        ListTag form = list(entry("twintest:lost_deepslate", "B", "twintest:lost", 0));
        read(world(new ListTag(), new ListTag(), form, new ListTag()));
        assertTrue(WorldQuestion.take() != null, "it is not silently air");
        ListTag ore = list(entry("twintest:lost", "N", "twintest:lost", 0));
        read(world(ore, new ListTag(), form, new ListTag()));
        assertTrue(WorldQuestion.take() != null, "the question about the ore");
        assertFalse(BLOCKS.containsKey(id("twintest:lost_deepslate")));
    }

    @Test
    void theItemListOfEarlierBuildsHadTheFormsAsSubtypes() {
        answers = Map.of("twintest:rock", "twintest:ore");
        ListTag items = list(entry("twintest:rock", "N", "twintest:rock", 0), entry("twintest:rock_deepslate", "N", "twintest:rock", 0),
                entry("twintest:plain_ore", "N", "twintest:plain", 0), entry("twintest:plain_ore_deepslate", "N", "twintest:plain", 0));
        read(world(new ListTag(), items, null, null));
        assertEquals("twintest:ore_deepslate", now(ITEMS, "twintest:rock_deepslate"), "not the plain ore");
        assertEquals("twintest:plain_ore", now(ITEMS, "twintest:plain_ore_deepslate"));
        assertNull(WorldQuestion.take());
    }

    @Test
    void whatAModSaysOfSuchANameComesFirst() {
        ResourceLocation blocks = BLOCKS.key().location();
        assertTrue(MissingMappings1201.alias(blocks, BLOCKS, id("twintest:rock"), id("twintest:ore")));
        assertEquals("twintest:ore_deepslate", now(BLOCKS, "twintest:rock_deepslate"));
        assertTrue(MissingMappings1201.alias(blocks, BLOCKS, id("twintest:rock_deepslate"), id("twintest:plain_ore")));
        assertEquals("twintest:plain_ore", now(BLOCKS, "twintest:rock_deepslate"));
        MissingMappings1201.clear();
        assertNull(now(BLOCKS, "twintest:rock_deepslate"));
    }

    /** A search through all noted names for each new one took minutes at this number; a map takes a fraction of a second. */
    @Test
    void manyNamesAreNotedWithoutASearch() {
        try {
            org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> {
                for (int i = 0; i < 200_000; i++) TwinNames.note("many", BLOCKS, id("twintest:many" + i + "_deepslate"), id("twintest:many" + i));
            });
        } finally {
            TwinNames.forget("many");
        }
    }

    /** The first note of a name stays: a later one with another ore does not replace it. */
    @Test
    void aNameIsNotedOnce() {
        try {
            TwinNames.note("once", BLOCKS, id("twintest:ore_deepslate"), id("twintest:copper_ore"), id("twintest:ore"));
            assertTrue(TwinNames.saved("once").isEmpty());
            assertEquals(id("twintest:ore_deepslate"), TwinNames.twinOf(BLOCKS, id("twintest:ore")));
        } finally {
            TwinNames.forget("once");
        }
    }
}
