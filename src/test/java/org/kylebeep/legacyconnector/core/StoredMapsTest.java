package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapIndex;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** The maps old mods store and the game's own are one store, as up to 1.12.2, and no map of a world is lost for it. */
class StoredMapsTest {
    @TempDir
    Path dir;

    /** A mod's map of 1.12.2 with something of its own. */
    public static class New extends legacyconnector.v1_12_2.net.minecraft.world.storage.MapData {
        int towers;

        public New(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            towers = tag.getInteger("towers");
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound writeToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
            tag.setInteger("towers", towers);
            return super.writeToNBT(tag);
        }
    }

    /** The same for 1.7.10. */
    public static class Old extends legacyconnector.v1_7_10.net.minecraft.world.storage.MapData {
        int towers;

        public Old(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.readFromNBT(tag);
            towers = tag.getInteger("towers");
        }

        @Override
        public void writeToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("towers", towers);
        }
    }

    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    @BeforeEach
    void bothVersions() {
        LayerSavedData.installed = v -> true;
    }

    @AfterEach
    void finish() {
        LayerSavedData.installed = LegacyMods::hasFamily;
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private DimensionDataStorage storage() {
        return new DimensionDataStorage(dir.toFile(), net.minecraft.util.datafix.DataFixers.getDataFixer(), net.minecraft.core.RegistryAccess.EMPTY);
    }

    static void save(DimensionDataStorage storage) {
        storage.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    static legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage later(DimensionDataStorage s) {
        return legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage.mcc$view(s);
    }

    static legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage old(DimensionDataStorage s) {
        return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$storage(s);
    }

    /** ServerLevel.getMapData with its hook. */
    static MapItemSavedData game(DimensionDataStorage s, int number) {
        MapItemSavedData own = StoredMaps.game(s, "map_" + number);
        return own != null ? own : StoredMaps.find(s, number);
    }

    private static int next(DimensionDataStorage s) {
        return s.computeIfAbsent(MapIndex.factory(), MapIndex.FILE_NAME).getFreeAuxValueForMap().id();
    }

    private static String place(MapItemSavedData m) {
        return m == null ? "none" : m.centerX + " " + m.centerZ + " " + m.scale + " " + m.trackingPosition + " " + m.unlimitedTracking + " " + m.dimension.location().getPath();
    }

    static New laterMap(DimensionDataStorage s, int number, int x, int colour) {
        New map = new New("map_" + number);
        later(s).setData("map_" + number, map); // first stored, then filled in
        New.mcc$set$xCenter(map, x);
        New.mcc$set$zCenter(map, -77);
        New.mcc$set$scale(map, (byte) 2);
        New.mcc$set$dimension(map, -1);
        New.mcc$set$trackingPosition(map, true);
        New.mcc$set$unlimitedTracking(map, true);
        map.colors[130] = (byte) colour;
        map.towers = 3;
        map.markDirty();
        return map;
    }

    static Old oldMap(DimensionDataStorage s, int number, int x, int colour) {
        Old map = new Old("map_" + number);
        old(s).setData("map_" + number, map);
        Old.mcc$set$xCenter(map, x);
        Old.mcc$set$zCenter(map, -77);
        Old.mcc$set$scale(map, (byte) 2);
        Old.mcc$set$dimension(map, -1);
        map.colors[130] = (byte) colour;
        map.towers = 3;
        map.markDirty();
        return map;
    }

    static MapItemSavedData gameMap(DimensionDataStorage s, int number, int x, int colour) {
        MapItemSavedData map = new MapItemSavedData(x, 5, (byte) 1, true, false, false, Level.OVERWORLD);
        map.colors[130] = (byte) colour;
        StoredMaps.set(s, "map_" + number, map);
        return map;
    }

    @Test
    void theGameFindsWhatA1122ModStored() {
        var s = storage();
        New mine = laterMap(s, 4, 1001, 44);
        MapItemSavedData map = game(s, 4);
        assertEquals("1001 -77 2 true true the_nether", place(map));
        assertEquals(44, map.colors[130]);
        assertSame(map, game(s, 4));
        mine.colors[131] = 45;
        mine.updateMapData(3, 1);
        assertEquals(45, map.colors[131]);
        map.setColor(4, 1, (byte) 46);
        assertEquals(46, mine.colors[132]);
        New.mcc$set$xCenter(mine, 12);
        assertEquals(12, map.centerX);
        assertSame(mine, later(s).getOrLoadData(New.class, "map_4"));
    }

    @Test
    void theGameFindsWhatA1710ModStored() {
        var s = storage();
        Old mine = oldMap(s, 4, 1001, 44);
        MapItemSavedData map = game(s, 4);
        assertEquals("1001 -77 2 true false the_nether", place(map));
        assertEquals(44, map.colors[130]);
        mine.colors[131] = 45;
        mine.setColumnDirty(3, 1, 1);
        assertEquals(45, map.colors[131]);
        map.setColor(4, 1, (byte) 46);
        assertEquals(46, mine.colors[132]);
        assertSame(mine, old(s).loadData(Old.class, "map_4"));
    }

    /** A map of a mod's own item is the mod's alone: the game never asks for it. */
    @Test
    void aMapNobodyAsksForStaysTheMods() {
        var s = storage();
        New mine = laterMap(s, 4, 1001, 44);
        assertNull(StoredMaps.game(s, "map_4"));
        assertNull(mine.mcc$live);
        assertNull(game(s, 5));
        assertNull(game(s, -1));
    }

    /** After a save both files are there: the game's has today's picture, the mod's what the mod added. */
    @Test
    void theyAreOneMapAfterTheNextStart() {
        var s = storage();
        New mine = laterMap(s, 4, 1001, 44);
        Old old = oldMap(s, 5, 2002, 50);
        game(s, 4).setColor(9, 9, (byte) 60);
        game(s, 5).setColor(9, 9, (byte) 61);
        save(s);
        // the game paints on, the mod does not hear of it
        game(s, 4).setColor(10, 9, (byte) 62);
        game(s, 5).setColor(10, 9, (byte) 63);
        save(s);

        var again = storage();
        StoredMaps.prepare(again);
        StoredMaps.copies(again);
        MapItemSavedData map = game(again, 4), second = game(again, 5);
        New read = (New) later(again).getOrLoadData(New.class, "map_4");
        Old readOld = (Old) old(again).loadData(Old.class, "map_5");
        assertEquals("3 3", read.towers + " " + readOld.towers);
        assertSame(map, read.mcc$live);
        assertSame(second, readOld.mcc$live);
        assertEquals("44 60 62", read.colors[130] + " " + read.colors[9 + 9 * 128] + " " + read.colors[10 + 9 * 128]);
        assertEquals("50 61 63", readOld.colors[130] + " " + readOld.colors[9 + 9 * 128] + " " + readOld.colors[10 + 9 * 128]);
        assertEquals(6, next(again), "no copies: every map has its number once");
        assertNotSame(mine, read);
        assertNotSame(old, readOld);
    }

    /** A world an earlier build saved has the mods' maps in the layer's files only. */
    @Test
    void theMapsOfAnEarlierBuildAreFound() {
        var s = storage();
        laterMap(s, 4, 1001, 44);
        oldMap(s, 5, 2002, 50);
        save(s);
        var again = storage();
        StoredMaps.prepare(again);
        assertEquals("1001 -77 2 true true the_nether", place(game(again, 4)));
        assertEquals("2002 -77 2 true false the_nether", place(game(again, 5)));
        assertEquals("44 50", game(again, 4).colors[130] + " " + game(again, 5).colors[130]);
        New read = (New) later(again).getOrLoadData(New.class, "map_4");
        assertEquals(3, read.towers);
        assertSame(game(again, 4), read.mcc$live);
        assertEquals(6, next(again), "their numbers are taken");
    }

    /** An earlier build gave one number twice: the game's map keeps it, the mod goes on with its own, and that one is under a free number too. */
    @Test
    void twoMapsOfOneNumberAreBothKept() {
        var s = storage();
        laterMap(s, 4, 1001, 44);
        oldMap(s, 5, 2002, 50);
        gameMap(s, 4, 11, 70);
        gameMap(s, 5, 12, 71);
        save(s);
        for (int start = 0; start < 2; start++) {
            var again = storage();
            StoredMaps.prepare(again);
            StoredMaps.copies(again);
            assertEquals("11 12", game(again, 4).centerX + " " + game(again, 5).centerX);
            assertEquals("70 71", game(again, 4).colors[130] + " " + game(again, 5).colors[130]);
            New mine = (New) later(again).getOrLoadData(New.class, "map_4");
            Old old = (Old) old(again).loadData(Old.class, "map_5");
            assertEquals("1001 44 3", New.mcc$get$xCenter(mine) + " " + mine.colors[130] + " " + mine.towers);
            assertEquals("2002 50 3", Old.mcc$get$xCenter(old) + " " + old.colors[130] + " " + old.towers);
            later(again).setData("map_4", mine);
            assertEquals(11, game(again, 4).centerX, "the mod's goes on beside it");
            assertEquals("1001 44", game(again, 6).centerX + " " + game(again, 6).colors[130]);
            assertEquals("2002 50", game(again, 7).centerX + " " + game(again, 7).colors[130]);
            assertNull(game(again, 8), "copied once");
            save(again);
        }
    }

    /** Up to 1.12.2 a mod's new data replaced what had its name. Here the map that was there stays in the world. */
    @Test
    void aMapStoredOverOneOfTheGames() {
        var s = storage();
        next(s);
        gameMap(s, 0, 11, 70);
        New mine = new New("map_0");
        New.mcc$set$xCenter(mine, 500);
        later(s).setData("map_0", mine);
        assertEquals(500, game(s, 0).centerX);
        assertSame(game(s, 0), mine.mcc$live);
        assertEquals("11 70", game(s, 1).centerX + " " + game(s, 1).colors[130]);
        // and once more by the same mod: that is its own map, which it replaces
        New second = new New("map_0");
        New.mcc$set$xCenter(second, 600);
        later(s).setData("map_0", second);
        assertEquals(600, game(s, 0).centerX);
        assertNull(game(s, 2));
    }

    @Test
    void aModGetsTheGamesMap() {
        var s = storage();
        MapItemSavedData map = gameMap(s, 7, 300, 20);
        var later = (legacyconnector.v1_12_2.net.minecraft.world.storage.MapData) later(s)
                .getOrLoadData(legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.class, "map_7");
        var old = (legacyconnector.v1_7_10.net.minecraft.world.storage.MapData) old(s)
                .loadData(legacyconnector.v1_7_10.net.minecraft.world.storage.MapData.class, "map_7");
        assertEquals("300 5 1 20", New.mcc$get$xCenter(later) + " " + New.mcc$get$zCenter(later) + " " + New.mcc$get$scale(later) + " " + later.colors[130]);
        assertEquals("300 5 1 20", Old.mcc$get$xCenter(old) + " " + Old.mcc$get$zCenter(old) + " " + Old.mcc$get$scale(old) + " " + old.colors[130]);
        assertSame(later, later(s).getOrLoadData(legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.class, "map_7"));
        map.setDirty(false);
        later.markDirty();
        assertTrue(map.isDirty(), "it is saved");
        map.setDirty(false);
        old.markDirty();
        assertTrue(map.isDirty(), "it is saved");
        assertNull(later(s).getOrLoadData(New.class, "map_8"));
        assertNull(old(s).loadData(Old.class, "map_8"));
    }

    /** A mod marks the map as changed, or gives it a new picture: those who hold it are sent what changed. */
    @Test
    void whatAModPaintsIsSent() {
        var s = storage();
        MapItemSavedData map = gameMap(s, 7, 300, 20);
        map.getHoldingPlayer(null);
        assertNotNull(map.getUpdatePacket(new MapId(7), null), "the whole map first");
        var held = (legacyconnector.v1_12_2.net.minecraft.world.storage.MapData) later(s)
                .getOrLoadData(legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.class, "map_7");
        held.markDirty();
        map.getUpdatePacket(new MapId(7), null);
        held.colors[5 + 6 * 128] = 33;
        held.colors[2 + 9 * 128] = 34;
        held.markDirty();
        var sent = ((ClientboundMapItemDataPacket) map.getUpdatePacket(new MapId(7), null)).colorPatch().orElseThrow();
        assertEquals("2 6 4 4", sent.startX() + " " + sent.startY() + " " + sent.width() + " " + sent.height());
        assertEquals(33, sent.mapColors()[3]);

        byte[] picture = new byte[16384];
        picture[0] = 9;
        held.colors = picture;
        held.markDirty();
        assertSame(picture, map.colors);

        var old = (legacyconnector.v1_7_10.net.minecraft.world.storage.MapData) old(s)
                .loadData(legacyconnector.v1_7_10.net.minecraft.world.storage.MapData.class, "map_7");
        old.markDirty();
        map.getUpdatePacket(new MapId(7), null);
        old.colors[1 + 2 * 128] = 35;
        old.setColumnDirty(1, 2, 2);
        sent = ((ClientboundMapItemDataPacket) map.getUpdatePacket(new MapId(7), null)).colorPatch().orElseThrow();
        assertEquals("1 2 1 1 35", sent.startX() + " " + sent.startY() + " " + sent.width() + " " + sent.height() + " " + sent.mapColors()[0]);
    }

    /** What the game marks the mod sees, and what the mod marks or takes off is so on the map. */
    @Test
    void theMarkersAreTheMaps() {
        var s = storage();
        MapItemSavedData map = gameMap(s, 7, 300, 20);
        map.addDecoration(MapDecorationTypes.TARGET_X, null, "+", 310, 5, 180, null);
        var later = (legacyconnector.v1_12_2.net.minecraft.world.storage.MapData) later(s)
                .getOrLoadData(legacyconnector.v1_12_2.net.minecraft.world.storage.MapData.class, "map_7");
        var old = (legacyconnector.v1_7_10.net.minecraft.world.storage.MapData) old(s)
                .loadData(legacyconnector.v1_7_10.net.minecraft.world.storage.MapData.class, "map_7");
        assertSame(legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration.Type.TARGET_X, later.mapDecorations.get("+").getType());
        assertEquals(10, later.mapDecorations.get("+").getX());
        assertEquals(4, ((legacyconnector.v1_7_10.net.minecraft.world.storage.MapData.MapCoord) old.playersVisibleOnMap.get("+")).iconSize);

        var tower = new legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration(
                legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration.Type.RED_MARKER, (byte) 3, (byte) 4, (byte) 5);
        later.mapDecorations.put("tower", tower);
        assertSame(tower, later.mapDecorations.get("tower"));
        assertEquals(new net.minecraft.world.level.saveddata.maps.MapDecoration(MapDecorationTypes.RED_MARKER, (byte) 3, (byte) 4, (byte) 5, Optional.empty()),
                map.decorations.get("tower"));
        assertEquals(2, old.playersVisibleOnMap.size());
        old.playersVisibleOnMap.put("camp", old.new MapCoord((byte) 3, (byte) 1, (byte) 2, (byte) 0));
        assertSame(MapDecorationTypes.BLUE_MARKER, map.decorations.get("camp").type());
        later.mapDecorations.entrySet().removeIf(e -> e.getKey().equals("+"));
        old.playersVisibleOnMap.remove("tower");
        assertEquals("[camp]", map.decorations.keySet().toString());
        later.mapDecorations.clear();
        assertTrue(map.decorations.isEmpty());
        assertEquals(0, map.trackedDecorationCount);
    }

    /** Markers a mod put before the game asked are on the map the game gets. */
    @Test
    void theMarkersComeAlong() {
        var s = storage();
        laterMap(s, 4, 1001, 44).mapDecorations.put("tower", new legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration(
                legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration.Type.RED_MARKER, (byte) 3, (byte) 4, (byte) 5));
        Old old = oldMap(s, 5, 2002, 50);
        old.playersVisibleOnMap.put("camp", old.new MapCoord((byte) 3, (byte) 1, (byte) 2, (byte) 0));
        assertSame(MapDecorationTypes.RED_MARKER, game(s, 4).decorations.get("tower").type());
        assertSame(MapDecorationTypes.BLUE_MARKER, game(s, 5).decorations.get("camp").type());
    }

    private void original(String file, CompoundTag data) throws Exception {
        CompoundTag root = new CompoundTag();
        root.put("data", data);
        NbtIo.writeCompressed(root, dir.resolve(file));
    }

    private static CompoundTag originalMap(int x) {
        CompoundTag map = new CompoundTag();
        map.putInt("dimension", 0);
        map.putInt("xCenter", x);
        map.putInt("zCenter", 64);
        map.putByte("scale", (byte) 3);
        map.putShort("width", (short) 128);
        map.putShort("height", (short) 128);
        byte[] colours = new byte[16384];
        colours[130] = 21;
        map.putByteArray("colors", colours);
        map.putBoolean("trackingPosition", true);
        map.putBoolean("unlimitedTracking", false);
        map.putInt("towers", 8);
        return map;
    }

    /** In a world of the original game one file was the game's and the mods'; what a mod's class added is in it. */
    @Test
    void theMapsOfAnOriginalWorld() throws Exception {
        original("map_3.dat", originalMap(64));
        original("map_4.dat", originalMap(128));
        original("map_5.dat", originalMap(192));
        var s = storage();
        StoredMaps.prepare(s);
        assertEquals("64 64 3 true false overworld", place(game(s, 3)));
        assertEquals(21, game(s, 3).colors[130]);
        New mine = (New) later(s).getOrLoadData(New.class, "map_4");
        Old old = (Old) old(s).loadData(Old.class, "map_5");
        assertEquals("128 21 8", New.mcc$get$xCenter(mine) + " " + mine.colors[130] + " " + mine.towers);
        assertEquals("192 21 8", Old.mcc$get$xCenter(old) + " " + old.colors[130] + " " + old.towers);
        game(s, 4).setColor(0, 0, (byte) 5);
        save(s);
        var again = storage();
        StoredMaps.prepare(again);
        New read = (New) later(again).getOrLoadData(New.class, "map_4");
        assertEquals("5 21 8", read.colors[0] + " " + read.colors[130] + " " + read.towers);
        assertEquals(8, ((Old) old(again).loadData(Old.class, "map_5")).towers);
        // the game asked for this one first and has written it since; what the mod added is not lost
        New first = (New) later(again).getOrLoadData(New.class, "map_3");
        assertEquals("64 21 8", New.mcc$get$xCenter(first) + " " + first.colors[130] + " " + first.towers);
        assertEquals(6, next(again));
    }

    /** 1.7.10 wrote less into a map's file, and the dimension as a byte. */
    @Test
    void aMapOf1710sOwn() throws Exception {
        CompoundTag map = originalMap(64);
        for (String key : new String[] {"trackingPosition", "unlimitedTracking", "towers"}) map.remove(key);
        map.putByte("dimension", (byte) -1);
        original("map_0.dat", map);
        var s = storage();
        StoredMaps.prepare(s);
        assertEquals("64 64 3 true false the_nether", place(game(s, 0)));
        assertEquals(21, game(s, 0).colors[130]);
        save(s);
        assertEquals("64 64 3 true false the_nether", place(game(storage(), 0)));
        assertFalse(Files.exists(dir.resolve("legacyconnector_original_map_0.dat")), "nothing of a mod's in it");
    }

    /** The original's counters are in a form the game does not read: it would give the numbers from 0 out again, and write over the file. */
    @Test
    void theCountersOfAnOriginalWorldGoOn() throws Exception {
        CompoundTag counts = new CompoundTag();
        counts.putShort("map", (short) 5);
        counts.putShort("backpack", (short) 4);
        try (var out = new java.io.DataOutputStream(Files.newOutputStream(dir.resolve("idcounts.dat")))) {
            NbtIo.write(counts, out);
        }
        byte[] before = Files.readAllBytes(dir.resolve("idcounts.dat"));
        var s = storage();
        StoredMaps.prepare(s);
        assertEquals(6, next(s));
        assertEquals(7, later(s).getUniqueDataId("map"));
        assertEquals(8, next(s));
        save(s);
        assertArrayEquals(before, Files.readAllBytes(dir.resolve(SavedDataFiles.ORIGINAL_COUNTS)));
        // a mod that asks for the first time only now
        var again = storage();
        StoredMaps.prepare(again);
        assertEquals(5, old(again).getUniqueDataId("backpack"));
        assertEquals(9, next(again));
    }

    /**
     * The game replaces the original's file at the first start. Builds up to 0.6.3 know no copy of it and look for a mod's counters only in the layer's file:
     * these are written at that start too, or the next backpack would get the number of an old one there.
     */
    @Test
    void anEarlierBuildCountsOnAsWell() throws Exception {
        for (String[] versions : new String[][] {{"1.12.2", "1.7.10"}, {"1.12.2"}, {"1.7.10"}}) {
            LayerSavedData.installed = java.util.List.of(versions)::contains;
            Files.deleteIfExists(dir.resolve("legacy_idcounts.dat"));
            Files.deleteIfExists(dir.resolve(SavedDataFiles.ORIGINAL_COUNTS));
            CompoundTag counts = new CompoundTag();
            counts.putShort("map", (short) 5);
            counts.putShort("backpack", (short) 4);
            try (var out = new java.io.DataOutputStream(Files.newOutputStream(dir.resolve("idcounts.dat")))) {
                NbtIo.write(counts, out);
            }
            var s = storage();
            StoredMaps.prepare(s); // and no mod asks for a number
            save(s);
            Files.delete(dir.resolve(SavedDataFiles.ORIGINAL_COUNTS));
            CompoundTag file = NbtIo.readCompressed(dir.resolve("legacy_idcounts.dat"), net.minecraft.nbt.NbtAccounter.unlimitedHeap()).getCompound("data");
            assertEquals(versions[0], file.getString(LayerSavedData.OWNER));
            assertEquals("5 4", file.getCompound("data").getInt("map") + " " + file.getCompound("data").getInt("backpack"));
            assertEquals(versions.length - 1, file.getCompound(LayerSavedData.OTHERS).size());
            var again = storage();
            for (String version : versions) {
                assertEquals(5, version.equals("1.12.2") ? later(again).getUniqueDataId("backpack") : old(again).getUniqueDataId("backpack"), version);
            }
            save(again);
            // a counter that went on is not set back
            var third = storage();
            StoredMaps.prepare(third);
            for (String version : versions) {
                assertEquals(6, version.equals("1.12.2") ? later(third).getUniqueDataId("backpack") : old(third).getUniqueDataId("backpack"), version);
            }
            save(third);
        }
    }

    @Test
    void aFreshWorldCountsFromZero() {
        var s = storage();
        StoredMaps.prepare(s);
        assertEquals(0, next(s));
        save(s);
        assertFalse(Files.exists(dir.resolve("legacy_idcounts.dat")), "no mod counted");
        var again = storage();
        StoredMaps.prepare(again);
        assertEquals(1, next(again));
    }

    @Test
    void theNamesOfMaps() {
        int[] numbers = {StoredMaps.number("map_0"), StoredMaps.number("map_17"), StoredMaps.number("map_2147483647"), StoredMaps.number("map_2147483648"), StoredMaps.number("map_"),
                StoredMaps.number("map_-1"), StoredMaps.number("map_01"), StoredMaps.number("magicmap_3"), StoredMaps.number("map_1a"), StoredMaps.number(null)};
        assertArrayEquals(new int[] {0, 17, Integer.MAX_VALUE, -1, -1, -1, -1, -1, -1, -1}, numbers);
    }
}
