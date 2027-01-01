package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import legacyconnector.v1_12_2.net.minecraft.world.DimensionType;
import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.OriginalBlocks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldNotes1122;
import org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122;

/** What a 1.12.2 mod is told of a modern mod's dimension, and that its number is saved with the world. */
class ModernDimensionNumbersTest {
    private static final Path WORLD = Path.of("saves", "numbers");
    private final Predicate<String> installed = WorldNotes.installed;
    private final Predicate<Path> there = WorldNotes.there;
    private final Supplier<Set<ResourceLocation>> levels = DimensionManager.mcc$levels;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() {
        WorldNotes.installed = version -> true;
        WorldNotes.there = world -> true;
        WorldNotes.clear();
        WorldNotes.lane("1.12.2", new WorldNotes1122());
        WorldStateReset.serverStopped();
    }

    @AfterEach
    void end() {
        DimensionManager.mcc$levels = levels;
        WorldStateReset.serverStopped();
        WorldNotes.clear();
        WorldNotes.installed = installed;
        WorldNotes.there = there;
        DimensionManager.mcc$used(null);
    }

    private static void server(String... dimensions) {
        Set<ResourceLocation> keys = Stream.of(dimensions).map(ResourceLocation::parse).collect(Collectors.toSet());
        DimensionManager.mcc$levels = () -> keys;
    }

    private static int number(String dimension) {
        return DimensionManager.mcc$idOf(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimension)));
    }

    /** The player quits, the server saves and stops, and the world is opened again. */
    private static CompoundTag reopen(String... dimensions) {
        CompoundTag file = new CompoundTag();
        file.put("Data", new CompoundTag());
        WorldStateReset.clientLoggedOut();
        WorldNotes.onLevelWrite(file, WORLD, true);
        WorldStateReset.serverStopped();
        WorldNotes.clear();
        WorldNotes.onLevelRead(file.copy(), WORLD);
        server(dimensions);
        WorldNotes.onServerStarting();
        return file;
    }

    @Test
    void aNumberStaysWhenAnotherModIsAddedAndWhileItsModIsMissing() {
        server("mod:mars", "mod:moon");
        int mars = number("mod:mars"), moon = number("mod:moon");
        assertNotEquals(mars, moon);
        reopen("aaa:alpha", "mod:mars", "mod:moon");
        int alpha = number("aaa:alpha");
        assertEquals(mars, number("mod:mars"));
        assertEquals(moon, number("mod:moon"));
        reopen("aaa:alpha", "bbb:beta");
        assertFalse(Set.of(mars, moon, alpha).contains(number("bbb:beta")));
        assertFalse(DimensionManager.isDimensionRegistered(mars), "its mod is missing");
        reopen("aaa:alpha", "bbb:beta", "mod:mars");
        assertEquals(mars, number("mod:mars"));
        assertTrue(DimensionManager.isDimensionRegistered(mars));
    }

    private static final String[] PLANETS = {"space:dres", "space:duna", "space:eve", "space:ike", "space:moho", "space:mun", "space:tekto"};

    private static String[] with(String added) {
        return Stream.concat(Stream.of(added), Stream.of(PLANETS)).toArray(String[]::new);
    }

    private static List<Integer> planets() {
        return Stream.of(PLANETS).map(ModernDimensionNumbersTest::number).toList();
    }

    /** A modern mod with a row of dimensions, and one more mod whose dimension comes before them by name. */
    @Test
    void aDimensionBeforeTheOthersMovesNone() {
        server(PLANETS);
        List<Integer> before = planets();
        reopen(with("aether:the_aether"));
        assertEquals(before, planets());
        assertFalse(before.contains(number("aether:the_aether")));
    }

    /** No mod of 1.12.2 is there by itself, as with a library a modern mod stands in for: a number somebody was told is the world's all the same. */
    @Test
    void aNumberThatWasGivenIsKeptWithoutAnyOldModToo() {
        WorldNotes.installed = version -> false;
        server(PLANETS);
        List<Integer> before = planets();
        for (int start = 0; start < 2; start++) { // the second time it was read and not asked for in between
            reopen(with("aether:the_aether"));
            assertEquals(before, planets());
        }
        int aether = number("aether:the_aether");
        assertFalse(before.contains(aether));
        // and a 1.12.2 mod comes to the world
        reopen(with("aether:the_aether"));
        WorldNotes.installed = version -> true;
        reopen(with("aether:the_aether"));
        assertEquals(before, planets());
        assertEquals(aether, number("aether:the_aether"));
    }

    /** What belongs to the mods of 1.13 to 1.15 stays as it was read while none is installed. */
    @Test
    void theOtherVersionsNumbersAreNotTouched() {
        WorldNotes.installed = version -> false;
        CompoundTag file = new CompoundTag(), notes = new CompoundTag(), modern = new CompoundTag(), theirs = new CompoundTag();
        theirs.putInt("gone:place", 9);
        modern.put(WorldNotes.NUMBERED, theirs);
        notes.put("ModernDimensions", modern);
        file.put(WorldNotes.KEY, notes);
        WorldNotes.onLevelRead(file, WORLD);
        server(PLANETS);
        WorldNotes.onServerStarting();
        planets();
        assertEquals(theirs, reopen(PLANETS).getCompound(WorldNotes.KEY).getCompound("ModernDimensions").getCompound(WorldNotes.NUMBERED));
    }

    /** 1.7.10 mods are told a number made from the name: no other dimension can move it. */
    @Test
    void theNumbersOf1710DoNotDependOnOthers() {
        java.util.function.Supplier<List<Integer>> ids = () -> Stream.of(PLANETS).map(p -> legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.dimensionId(
                ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(p)))).toList();
        server(PLANETS);
        List<Integer> before = ids.get();
        reopen(with("aether:the_aether"));
        assertEquals(before, ids.get());
        assertEquals(PLANETS.length, Set.copyOf(before).size());
    }

    /** The mods' numbers differ from each other also in a world where nobody asked before it was saved. */
    @Test
    void theNumbersAreSavedWithoutAnybodyAskingForThem() {
        server("mod:mars");
        CompoundTag saved = reopen("mod:mars").getCompound(WorldNotes.KEY).getCompound("ModernDimensions").getCompound("1.12.2");
        assertEquals(Set.of("mod:mars"), saved.getAllKeys());
        assertEquals(number("mod:mars"), saved.getInt("mod:mars"));
    }

    @Test
    void aModernDimensionIsRegisteredForModsAndNoModsOwnForTheLayer() {
        Integer[] listed = DimensionManager.getStaticDimensionIDs();
        server("mod:mars");
        int mars = number("mod:mars");
        assertTrue(DimensionManager.isDimensionRegistered(mars));
        assertFalse(DimensionManager.isDimensionRegistered(mars + 1));
        assertTrue(DimensionManager.isDimensionRegistered(0));
        assertFalse(DimensionManager.mcc$ownRegistered(mars));
        assertTrue(DimensionManager.mcc$ownRegistered(-1));
        assertNull(new OriginalBlocks1122().dimensionKey(mars), "no key of a 1.12.2 mod's dimension, so no level is made for it");
        assertNull(Dimensions1122.idOf(ResourceLocation.parse("mod:mars")));
        assertFalse(Dimensions1122.modDimensions().containsKey(mars));
        assertArrayEquals(listed, DimensionManager.getStaticDimensionIDs());
        assertTrue(DimensionManager.getNextFreeDimId() != mars);
        DimensionManager.mcc$levels = () -> null;
        assertFalse(DimensionManager.isDimensionRegistered(mars), "no server");
    }

    /** A server elsewhere: this game starts over in between, with other dimensions counted already. */
    @Test
    void aClientUsesTheNumbersOfTheServerItJoins() {
        server("aaa:alpha", "mod:mars");
        number("aaa:alpha");
        reopen("mod:mars", "mod:moon"); // alpha's number stays taken, its mod is missing
        int mars = number("mod:mars"), moon = number("mod:moon");
        CompoundTag sent = WorldNotes.dimensionsToSend();
        assertEquals(Set.of("mod:mars", "mod:moon"), sent.getCompound("1.12.2").getAllKeys(), "only dimensions the server has");
        WorldStateReset.serverStopped();
        DimensionManager.mcc$levels = () -> null;
        WorldStateReset.clientLoggedOut();
        int counted = number("mod:moon");
        assertNotEquals(moon, counted, "counted here, before the server said anything");
        WorldNotes.onServersDimensions(sent);
        assertEquals(moon, number("mod:moon"));
        assertEquals(mars, number("mod:mars"));
        assertTrue(DimensionManager.isDimensionRegistered(moon));
        assertFalse(DimensionManager.mcc$ownRegistered(moon));
        assertFalse(Set.of(mars, moon).contains(number("mod:made_later")));
        WorldStateReset.clientLoggedOut();
        assertFalse(DimensionManager.isDimensionRegistered(moon), "left the server");
        assertEquals(counted, number("mod:moon"));
    }

    /** A world of this game left in between does not count on the server joined next. */
    @Test
    void theNumbersAWorldUsedAreForgottenWithIt() {
        DimensionManager.mcc$used(new int[] {2, 3});
        legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$used(new int[] {OLD});
        server("mod:mars");
        assertEquals(4, number("mod:mars"));
        WorldStateReset.clientLoggedOut();
        assertEquals(4, number("mod:mars"), "its server still saves it");
        WorldStateReset.serverStopped();
        DimensionManager.mcc$levels = () -> null;
        assertEquals(2, number("mod:mars"));
        assertFalse(java.util.Arrays.stream(legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.mcc$used()).anyMatch(id -> id == OLD));
    }

    private static final int OLD = 777;

    @Test
    void aModThatRegistersTheNumberGetsItAndKeepsIt() {
        server("mod:mars");
        int mars = number("mod:mars");
        DimensionManager.registerDimension(mars, DimensionType.NETHER);
        try {
            int other = number("mod:mars");
            assertNotEquals(mars, other);
            assertTrue(DimensionManager.mcc$ownRegistered(mars));
            assertTrue(DimensionManager.isDimensionRegistered(other));
            // the next start: the mod registers its dimension again only after the numbers were asked for
            DimensionManager.unregisterDimension(mars);
            reopen("aaa:alpha", "mod:mars");
            assertNotEquals(mars, number("aaa:alpha"));
            assertFalse(DimensionManager.isDimensionRegistered(mars), "free for its mod");
        } finally {
            if (DimensionManager.mcc$ownRegistered(mars)) DimensionManager.unregisterDimension(mars);
        }
    }
}
