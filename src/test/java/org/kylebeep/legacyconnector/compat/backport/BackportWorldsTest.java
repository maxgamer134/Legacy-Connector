package org.kylebeep.legacyconnector.compat.backport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.core.flags.Flags;

/** A chunk saved with the copies of a back-port mod, as the layer writes it, opened with the copies off. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class BackportWorldsTest {
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void game() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @BeforeEach
    void open() {
        Flags.BACKPORT_COPIES.set("etfuturum");
        BackportWorlds.opened(names("concrete", "door_spruce", "banner", "bee_nest", "barrel", "smoker", "stone_wall", "spruce_sign", "sign_spruce", "copper_ore", "shulker_box", "beacon", "glow_lichen", "cave_vine", "old_gravel"));
    }

    @AfterEach
    void close() {
        Flags.BACKPORT_COPIES.clear();
        BackportWorlds.opened(new CompoundTag());
    }

    private static CompoundTag names(String... blocks) {
        ListTag list = new ListTag(), items = new ListTag();
        for (String b : blocks) {
            CompoundTag e = new CompoundTag();
            e.putString("K", "etfuturum:" + b);
            list.add(e);
        }
        CompoundTag lime = new CompoundTag(); // a subtype under a readable name of its own
        lime.putString("K", "etfuturum:lime_concrete");
        lime.putString("N", "etfuturum:concrete");
        lime.putInt("M", 5);
        items.add(lime);
        CompoundTag kinds = new CompoundTag(), versions = new CompoundTag(), out = new CompoundTag();
        kinds.put("block", list);
        kinds.put("item", items);
        versions.put("1.7.10", kinds);
        out.put("names", versions);
        return out;
    }

    /** One section (Y 4: 64 to 79) of a chunk at 3, -2 whose cells are given as "x,y,z" to "name" or "name:meta"; everything else is stone. */
    private static CompoundTag chunk(Map<String, String> cells) {
        List<String> palette = new ArrayList<>(List.of("minecraft:stone"));
        int[] data = new int[4096];
        cells.forEach((at, what) -> {
            if (!palette.contains(what)) palette.add(what);
            String[] p = at.split(",");
            data[Integer.parseInt(p[1]) << 8 | Integer.parseInt(p[2]) << 4 | Integer.parseInt(p[0])] = palette.indexOf(what);
        });
        ListTag entries = new ListTag();
        for (String what : palette) {
            String[] p = what.split(":");
            CompoundTag e = new CompoundTag();
            e.putString("Name", p[0] + ":" + p[1]);
            if (p.length > 2) {
                CompoundTag meta = new CompoundTag();
                meta.putString("meta", p[2]);
                e.put("Properties", meta);
            }
            entries.add(e);
        }
        CompoundTag states = new CompoundTag(), section = new CompoundTag(), tag = new CompoundTag();
        states.put("palette", entries);
        if (palette.size() > 1) states.putLongArray("data", new SimpleBitStorage(Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1)), 4096, data).getRaw());
        section.put("block_states", states);
        section.putByte("Y", (byte) 4);
        ListTag sections = new ListTag();
        sections.add(section);
        tag.put("sections", sections);
        tag.putInt("xPos", 3);
        tag.putInt("zPos", -2);
        tag.putInt("yPos", -4);
        return tag;
    }

    private static CompoundTag tile(CompoundTag chunk, int x, int y, int z, CompoundTag legacy) {
        CompoundTag t = new CompoundTag();
        t.putString("id", BackportWorlds.TILE);
        t.putInt("x", 48 + x);
        t.putInt("y", 64 + y);
        t.putInt("z", -32 + z);
        t.put("legacy", legacy);
        ListTag all = org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "block_entities", Tag.TAG_COMPOUND);
        all.add(t);
        chunk.put("block_entities", all);
        return t;
    }

    /** The section as the game reads it. */
    private static PalettedContainer<BlockState> read(CompoundTag chunk) {
        return PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState())
                .parse(NbtOps.INSTANCE, org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "sections", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getCompoundOrEmpty("block_states")).getOrThrow();
    }

    private static void is(String expected, BlockState state) {
        String got = net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state);
        for (String part : expected.split("[\\[\\],]")) assertTrue(got.contains(part), got + " without " + part);
    }

    @Test
    void everySubtypeBecomesTheGamesBlockAndTheRestStays() {
        Map<String, String> cells = new HashMap<>();
        cells.put("0,0,0", "etfuturum:concrete:0");
        cells.put("1,0,0", "etfuturum:concrete_14"); // a subtype block without a property
        cells.put("2,0,0", "etfuturum:lime_concrete"); // one with a name of its own
        cells.put("3,0,0", "etfuturum:copper_ore_deepslate:0");
        cells.put("4,0,0", "minecraft:gold_block");
        cells.put("15,15,15", "etfuturum:concrete:15");
        CompoundTag chunk = chunk(cells);
        BackportWorlds.chunk(chunk, registries);
        var s = read(chunk);
        assertSame(Blocks.WHITE_CONCRETE, s.get(0, 0, 0).getBlock());
        assertSame(Blocks.RED_CONCRETE, s.get(1, 0, 0).getBlock());
        assertSame(Blocks.LIME_CONCRETE, s.get(2, 0, 0).getBlock());
        assertSame(Blocks.DEEPSLATE_COPPER_ORE, s.get(3, 0, 0).getBlock());
        assertSame(Blocks.GOLD_BLOCK, s.get(4, 0, 0).getBlock());
        assertSame(Blocks.BLACK_CONCRETE, s.get(15, 15, 15).getBlock());
        assertSame(Blocks.STONE, s.get(5, 5, 5).getBlock());
        assertTrue(chunk.getBooleanOr("shouldSave", false));
    }

    @Test
    void whatTheTableDoesNotHaveIsNotTouched() {
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:old_gravel:0", "1,0,0", "etfuturum:shulker_box:0", "2,0,0", "other:concrete:3"));
        CompoundTag before = chunk.copy();
        BackportWorlds.chunk(chunk, registries);
        assertEquals(before, chunk);
    }

    @Test
    void withTheKeyOffTheCopiesStay() {
        Flags.BACKPORT_COPIES.set("");
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:concrete:3"));
        CompoundTag before = chunk.copy();
        BackportWorlds.chunk(chunk, registries);
        assertEquals(before, chunk);
    }

    @Test
    void aDoorsHalvesShareWhatOneOfThemKept() {
        // lower: facing 2, open (4); upper: hinge on the right (1), powered (2)
        CompoundTag chunk = chunk(Map.of("2,3,4", "etfuturum:door_spruce:6", "2,4,4", "etfuturum:door_spruce:11"));
        BackportWorlds.chunk(chunk, registries);
        BlockState lower = read(chunk).get(2, 3, 4), upper = read(chunk).get(2, 4, 4);
        is("spruce_door[half=lower,open=true,hinge=right,powered=true]", lower);
        is("spruce_door[half=upper,open=true,hinge=right,powered=true]", upper);
        assertSame(lower.getValue(net.minecraft.world.level.block.DoorBlock.FACING), upper.getValue(net.minecraft.world.level.block.DoorBlock.FACING));
    }

    @Test
    void bannersTakeTheirColourAndWallFromTheTile() {
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:banner:9", "1,0,0", "etfuturum:banner:4", "2,0,0", "etfuturum:banner:2", "3,0,0", "etfuturum:banner:8"));
        CompoundTag standing = new CompoundTag(), wall = new CompoundTag(), white = new CompoundTag(), layer = new CompoundTag();
        standing.putInt("Base", 14);
        standing.putBoolean("IsStanding", true);
        layer.putString("Pattern", "cre");
        layer.putInt("Color", 15);
        ListTag layers = new ListTag();
        layers.add(layer);
        standing.put("Patterns", layers);
        wall.putInt("Base", 11);
        wall.putBoolean("IsStanding", false);
        white.putInt("Base", 0);
        white.putBoolean("IsStanding", false);
        tile(chunk, 0, 0, 0, standing);
        tile(chunk, 1, 0, 0, wall);
        tile(chunk, 2, 0, 0, white);
        tile(chunk, 3, 0, 0, white.copy());
        BackportWorlds.chunk(chunk, registries);
        is("red_banner[rotation=9]", read(chunk).get(0, 0, 0));
        is("blue_wall_banner[facing=west]", read(chunk).get(1, 0, 0));
        is("white_wall_banner[facing=north]", read(chunk).get(2, 0, 0));
        is("white_wall_banner[facing=south]", read(chunk).get(3, 0, 0));
        CompoundTag made = at(chunk, 48, 64, -32);
        assertEquals("minecraft:banner", made.getStringOr("id", ""));
        assertEquals("minecraft:creeper", org.kylebeep.legacyconnector.core.OldNbt.list(made, "patterns", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("pattern", ""));
        assertEquals("black", org.kylebeep.legacyconnector.core.OldNbt.list(made, "patterns", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("color", ""));
        for (String p : BackportTiles.PATTERNS.values()) {
            assertTrue(BackportWorldsTest.class.getResource("/data/minecraft/banner_pattern/" + p + ".json") != null, p);
        }
    }

    private static CompoundTag at(CompoundTag chunk, int x, int y, int z) {
        CompoundTag found = null;
        ListTag all = org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "block_entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < all.size(); i++) {
            CompoundTag t = all.getCompoundOrEmpty(i);
            if (t.getIntOr("x", 0) != x || t.getIntOr("y", 0) != y || t.getIntOr("z", 0) != z) continue;
            assertNull(found, "two block entities in one place");
            found = t;
        }
        return found;
    }

    private static CompoundTag stack(String legacy, String item, int count, int damage, int slot) {
        CompoundTag s = new CompoundTag();
        s.putString("mcc:legacy", legacy);
        s.putString("mcc:item", item);
        s.putShort("id", (short) 4711);
        s.putByte("Count", (byte) count);
        s.putShort("Damage", (short) damage);
        s.putByte("Slot", (byte) slot);
        return s;
    }

    @Test
    void containersKeepWhatIsInThem() {
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:barrel:1", "1,0,0", "etfuturum:smoker:3", "2,0,0", "etfuturum:barrel:1"));
        CompoundTag barrel = new CompoundTag(), smoker = new CompoundTag();
        ListTag items = new ListTag();
        items.add(stack("etfuturum:concrete", "etfuturum:concrete_5", 7, 5, 26));
        items.add(stack("minecraft:diamond", "minecraft:diamond", 3, 0, 0));
        barrel.put("Items", items);
        barrel.putString("CustomName", "Ores");
        smoker.putShort("BurnTime", (short) 80);
        smoker.putShort("CookTime", (short) 40);
        smoker.put("Items", new ListTag());
        tile(chunk, 0, 0, 0, barrel);
        tile(chunk, 1, 0, 0, smoker);
        BackportWorlds.chunk(chunk, registries);
        CompoundTag made = at(chunk, 48, 64, -32);
        assertEquals("minecraft:barrel", made.getStringOr("id", ""));
        assertEquals("\"Ores\"", made.getStringOr("CustomName", ""));
        ListTag now = org.kylebeep.legacyconnector.core.OldNbt.list(made, "Items", Tag.TAG_COMPOUND);
        assertEquals("minecraft:lime_concrete/7/26 minecraft:diamond/3/0", now.stream().map(t -> (CompoundTag) t)
                .map(t -> t.getStringOr("id", "") + "/" + t.getIntOr("count", 0) + "/" + t.getByteOr("Slot", (byte) 0)).reduce((a, b) -> a + " " + b).orElse(""));
        CompoundTag lit = at(chunk, 49, 64, -32);
        assertEquals("minecraft:smoker 80 40 100", lit.getStringOr("id", "") + " " + lit.getIntOr("BurnTime", 0) + " " + lit.getIntOr("CookTime", 0) + " " + lit.getIntOr("CookTimeTotal", 0));
        assertEquals("minecraft:barrel", at(chunk, 50, 64, -32).getStringOr("id", ""), "one without saved data gets the game's");
    }

    @Test
    void aHiveKeepsItsHoneyAndBeesAndABeaconItsEffect() {
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:bee_nest:1", "1,0,0", "etfuturum:beacon"));
        CompoundTag hive = new CompoundTag(), bee = new CompoundTag(), entity = new CompoundTag(), beacon = new CompoundTag();
        entity.putString("id", "etfuturum.bee");
        entity.putBoolean("HasNectar", true);
        entity.putFloat("HealF", 7);
        entity.putLong("UUIDMost", 5);
        bee.put("EntityData", entity);
        bee.putInt("TicksInHive", 12);
        bee.putInt("MinOccupationTicks", 600);
        ListTag bees = new ListTag();
        bees.add(bee);
        hive.put("Bees", bees);
        hive.putInt("honeyLevel", 3);
        beacon.putInt("Primary", 10);
        tile(chunk, 0, 0, 0, hive);
        tile(chunk, 1, 0, 0, beacon);
        BackportWorlds.chunk(chunk, registries);
        is("bee_nest[honey_level=3]", read(chunk).get(0, 0, 0));
        var occupants = net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant.LIST_CODEC.parse(NbtOps.INSTANCE, at(chunk, 48, 64, -32).get("bees")).getOrThrow();
        assertEquals(1, occupants.size());
        assertEquals("12 600 minecraft:bee true 7.0", occupants.get(0).ticksInHive() + " " + occupants.get(0).minTicksInHive() + " " + occupants.get(0).entityData().copyTag().getStringOr("id", "")
                + " " + occupants.get(0).entityData().copyTag().getBooleanOr("HasNectar", false) + " " + occupants.get(0).entityData().copyTag().getFloatOr("Health", 0.0F));
        assertEquals("minecraft:regeneration", at(chunk, 49, 64, -32).getStringOr("primary_effect", ""));
    }

    @Test
    void aLichenKeepsItsSidesAndAShearedVineStaysShort() {
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:glow_lichen:1", "1,0,0", "etfuturum:cave_vine:1", "2,0,0", "etfuturum:cave_vine"));
        CompoundTag lichen = new CompoundTag(), vine = new CompoundTag();
        lichen.putInt("State", 1 << 1 | 1 << 2 | 1 << 5); // up, north, east
        vine.putBoolean("TipSheared", true);
        tile(chunk, 0, 0, 0, lichen);
        tile(chunk, 1, 0, 0, vine);
        BackportWorlds.chunk(chunk, registries);
        is("glow_lichen[up=true,north=true,east=true,down=false,south=false,west=false]", read(chunk).get(0, 0, 0));
        is("cave_vines[berries=true,age=25]", read(chunk).get(1, 0, 0));
        is("cave_vines[berries=false,age=0]", read(chunk).get(2, 0, 0));
    }

    @Test
    void wallsAskTheirNeighboursAndTicksFollow() {
        CompoundTag chunk = chunk(Map.of("5,6,7", "etfuturum:stone_wall:1"));
        CompoundTag tick = new CompoundTag();
        tick.putString("i", "etfuturum:stone_wall");
        tick.putInt("x", 53);
        tick.putInt("y", 70);
        tick.putInt("z", -25);
        ListTag ticks = new ListTag();
        ticks.add(tick);
        chunk.put("block_ticks", ticks);
        BackportWorlds.chunk(chunk, registries);
        assertSame(Blocks.MOSSY_STONE_BRICK_WALL, read(chunk).get(5, 6, 7).getBlock());
        ListTag places = org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "PostProcessing", Tag.TAG_LIST);
        assertEquals(9, places.size());
        short packed = places.getListOrEmpty(8).getShortOr(0, (short) 0);
        assertEquals(new net.minecraft.core.BlockPos(53, 70, -25), net.minecraft.world.level.chunk.ProtoChunk.unpackOffsetCoordinates(packed, 4, new net.minecraft.world.level.ChunkPos(3, -2)));
        assertEquals("minecraft:mossy_stone_brick_wall", org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "block_ticks", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getStringOr("i", ""));
    }

    @Test
    void aFullPaletteAndASingleOne() {
        Map<String, String> cells = new HashMap<>();
        for (int i = 0; i < 40; i++) cells.put(i % 16 + "," + i / 16 + ",0", "etfuturum:" + (i < 16 ? "concrete:" + i : i < 32 ? "banner:" + (i - 16) : "stone_wall:" + (i - 32) % 4));
        CompoundTag chunk = chunk(cells);
        BackportWorlds.chunk(chunk, registries);
        for (int i = 0; i < 16; i++) assertSame(BackportIds.stateOf("etfuturum:concrete", i), read(chunk).get(i, 0, 0));
        Map<String, String> all = new HashMap<>();
        for (int i = 0; i < 4096; i++) all.put((i & 15) + "," + (i >> 8) + "," + (i >> 4 & 15), "etfuturum:concrete:" + 5);
        CompoundTag solid = chunk(all);
        BackportWorlds.chunk(solid, registries);
        assertFalse(org.kylebeep.legacyconnector.core.OldNbt.list(solid, "sections", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getCompoundOrEmpty("block_states").contains("data"));
        assertSame(Blocks.LIME_CONCRETE, read(solid).get(9, 9, 9).getBlock());
    }

    /** The first save lists only what is registered then; a chunk visited weeks later must still be read. */
    @Test
    void aChunkVisitedAfterTheFirstSaveIsStillConverted() {
        CompoundTag saved = new CompoundTag();
        BackportWorlds.saved(saved);
        BackportWorlds.opened(new CompoundTag());
        assertTrue(BackportWorlds.learnedIds().isEmpty());
        BackportWorlds.opened(saved);
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:lime_concrete", "1,0,0", "etfuturum:concrete:3"));
        BackportWorlds.chunk(chunk, registries);
        assertSame(Blocks.LIME_CONCRETE, read(chunk).get(0, 0, 0).getBlock());
        assertSame(Blocks.LIGHT_BLUE_CONCRETE, read(chunk).get(1, 0, 0).getBlock());
    }

    @Test
    void aSubtypeBlockWithANameOfItsOwnIsConverted() {
        CompoundTag saved = names("leaves", "anvil"), member = new CompoundTag();
        member.putString("K", "etfuturum:mangrove_leaves"); // no item has this id
        member.putString("N", "etfuturum:leaves");
        member.putInt("M", 4);
        org.kylebeep.legacyconnector.core.OldNbt.list(saved.getCompoundOrEmpty("names").getCompoundOrEmpty("1.7.10"), "block", Tag.TAG_COMPOUND).add(member);
        BackportWorlds.opened(saved);
        CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:mangrove_leaves:12", "1,0,0", "etfuturum:mangrove_leaves"));
        BackportWorlds.chunk(chunk, registries);
        assertSame(Blocks.MANGROVE_LEAVES, read(chunk).get(0, 0, 0).getBlock());
        assertSame(Blocks.MANGROVE_LEAVES, read(chunk).get(1, 0, 0).getBlock());
    }

    @Test
    void aWorldWhoseListLacksASubtypeBlockIsReadThroughTheLearnedNames() throws Exception {
        var set = org.kylebeep.legacyconnector.core.LearnedNames.class.getDeclaredMethod("useForTests", Map.class);
        var reset = org.kylebeep.legacyconnector.core.LearnedNames.class.getDeclaredMethod("resetForTests");
        set.setAccessible(true);
        reset.setAccessible(true);
        set.invoke(null, Map.of("etfuturum\tleaves_5", "leaves_cherry_leaves", "etfuturum\tanvil_4", "anvil_very_damaged", "other\tleaves_4", "mangrove_leaves"));
        try {
            BackportWorlds.opened(names("leaves", "anvil"));
            CompoundTag chunk = chunk(Map.of("0,0,0", "etfuturum:leaves_cherry_leaves:13", "1,0,0", "etfuturum:anvil_very_damaged:6"));
            BackportWorlds.chunk(chunk, registries);
            assertSame(Blocks.CHERRY_LEAVES, read(chunk).get(0, 0, 0).getBlock());
            assertSame(Blocks.CHIPPED_ANVIL, read(chunk).get(1, 0, 0).getBlock());
        } finally {
            reset.invoke(null);
        }
    }

    @Test
    void aPlainShulkerBoxIsTheGamesAndAMetalOneStays() {
        BackportWorlds.opened(names("shulker_box"));
        CompoundTag chunk = chunk(Map.of("1,1,1", "etfuturum:shulker_box", "2,1,1", "etfuturum:shulker_box", "3,1,1", "etfuturum:shulker_box"));
        CompoundTag plain = new CompoundTag(), iron = new CompoundTag();
        plain.putByte("Color", (byte) 4);
        plain.putByte("Facing", (byte) 3);
        plain.putString("CustomName", "Tools");
        ListTag items = new ListTag();
        items.add(stack("minecraft:diamond", "minecraft:diamond", 5, 0, 26));
        plain.put("Items", items);
        iron.putByte("Type", (byte) 1);
        iron.putByte("Color", (byte) 4);
        tile(chunk, 1, 1, 1, plain);
        tile(chunk, 2, 1, 1, iron);
        BackportWorlds.chunk(chunk, registries);
        // the metal one and one without a tile entity keep the mod's block (one the offline game does not have: something else stands in for reading)
        int kept = 0;
        for (Tag p : org.kylebeep.legacyconnector.core.OldNbt.list(org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "sections", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getCompoundOrEmpty("block_states"), "palette", Tag.TAG_COMPOUND)) {
            if (!((CompoundTag) p).getStringOr("Name", "").equals("etfuturum:shulker_box")) continue;
            ((CompoundTag) p).putString("Name", "minecraft:sponge");
            kept++;
        }
        assertEquals(1, kept);
        PalettedContainer<BlockState> now = read(chunk);
        is("minecraft:light_blue_shulker_box[facing=south]", now.get(1, 1, 1));
        assertTrue(now.get(2, 1, 1).is(Blocks.SPONGE) && now.get(3, 1, 1).is(Blocks.SPONGE));
        CompoundTag box = at(chunk, 49, 65, -31), metal = at(chunk, 50, 65, -31);
        assertEquals("minecraft:shulker_box", box.getStringOr("id", ""));
        assertEquals("\"Tools\"", box.getStringOr("CustomName", ""));
        assertEquals(26, org.kylebeep.legacyconnector.core.OldNbt.list(box, "Items", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getByteOr("Slot", (byte) 0));
        assertEquals(5, org.kylebeep.legacyconnector.core.OldNbt.list(box, "Items", Tag.TAG_COMPOUND).getCompoundOrEmpty(0).getIntOr("count", 0));
        assertEquals(BackportWorlds.TILE, metal.getStringOr("id", ""));
        assertEquals(1, metal.getCompoundOrEmpty("legacy").getByteOr("Type", (byte) 0));
    }
}
