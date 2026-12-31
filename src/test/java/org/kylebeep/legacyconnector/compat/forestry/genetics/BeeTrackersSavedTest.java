package org.kylebeep.legacyconnector.compat.forestry.genetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** What a player found out about bees is in the world's files, beside those today's Forestry keeps under the same names. */
class BeeTrackersSavedTest {
    private static final GameProfile PLAYER = new GameProfile(new UUID(1, 2), "Player");
    private static final String FILE = "ApiaristTracker." + new UUID(1, 2);
    @TempDir
    Path world;
    private Path data;

    @org.junit.jupiter.api.BeforeEach
    void folder() throws Exception {
        data = Files.createDirectories(world.resolve("data"));
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private static IAlleleSpecies species(String uid) {
        return (IAlleleSpecies) Proxy.newProxyInstance(IAlleleSpecies.class.getClassLoader(), new Class<?>[] {IAlleleSpecies.class},
                (p, m, a) -> m.getName().equals("getUID") ? uid : null);
    }

    private static IMutation mutation(String a, String b, String to) {
        return (IMutation) Proxy.newProxyInstance(IMutation.class.getClassLoader(), new Class<?>[] {IMutation.class}, (p, m, args) -> switch (m.getName()) {
            case "getAllele0" -> species(a);
            case "getAllele1" -> species(b);
            case "getTemplate" -> new IAllele[] {species(to)};
            default -> null;
        });
    }

    private static IIndividual bee(String primary, String secondary) {
        var genome = (IGenome) Proxy.newProxyInstance(IGenome.class.getClassLoader(), new Class<?>[] {IGenome.class}, (p, m, a) -> switch (m.getName()) {
            case "getPrimary" -> species(primary);
            case "getSecondary" -> species(secondary);
            default -> null;
        });
        return (IIndividual) Proxy.newProxyInstance(IIndividual.class.getClassLoader(), new Class<?>[] {IIndividual.class},
                (p, m, a) -> m.getName().equals("getGenome") ? genome : null);
    }

    /** Today's Forestry keeps lists, in a file of the old name. */
    private static final class Modern extends net.minecraft.world.level.saveddata.SavedData {
        private final java.util.Set<String> species = new java.util.TreeSet<>();

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            var list = new net.minecraft.nbt.ListTag();
            for (String s : species) list.add(net.minecraft.nbt.StringTag.valueOf(s));
            tag.put("SD", list);
            return tag;
        }

        static Modern of(DimensionDataStorage files) {
            return files.computeIfAbsent(new Factory<>(Modern::new, (tag, registries) -> {
                Modern read = new Modern();
                for (var s : tag.getList("SD", 8)) read.species.add(s.getAsString());
                return read;
            }), FILE);
        }
    }

    /** As in the game, where a tracker is asked for long before both are saved; whichever of the two comes first. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void todaysForestryKeepsItsOwnFile(boolean modernFirst) {
        var files = start();
        var maps = new MapStorage(files);
        var trackers = new BeeTrackers(() -> {}, () -> maps);
        Modern modern = modernFirst ? Modern.of(files) : null;
        trackers.of(PLAYER).registerSpecies(species("forestry.speciesForest"));
        if (modern == null) modern = Modern.of(files);
        modern.species.add("forestry:bee_meadows");
        modern.setDirty();
        files.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        WorldStateReset.serverStopped();

        SavedDataFiles.adoptShared(world);
        var after = start();
        var again = new MapStorage(after);
        assertEquals(java.util.Set.of("forestry:bee_meadows"), Modern.of(after).species);
        var known = new BeeTrackers(() -> {}, () -> again).of(PLAYER);
        assertEquals(1, known.getSpeciesBred());
        assertTrue(known.isDiscovered(species("forestry.speciesForest")));
    }

    /** A start of the game with this world. */
    private DimensionDataStorage start() {
        return new DimensionDataStorage(data.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
    }

    @Test
    void discoveriesAreThereAfterARestart() {
        var files = start();
        var maps = new MapStorage(files);
        var tracker = new BeeTrackers(() -> {}, () -> maps).of(PLAYER);
        tracker.registerSpecies(species("forest"));
        tracker.registerSpecies(species("forest"));
        tracker.registerMutation(mutation("forest", "meadows", "common"));
        tracker.researchMutation(mutation("forest", "common", "cultivated"));
        tracker.registerQueen(null);
        files.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        WorldStateReset.serverStopped();

        var again = new MapStorage(start());
        var known = new BeeTrackers(() -> {}, () -> again).of(PLAYER);
        assertTrue(known.isDiscovered(species("forest")));
        assertFalse(known.isDiscovered(species("meadows")));
        assertEquals(1, known.getSpeciesBred());
        assertEquals(1, known.getQueenCount());
        assertTrue(known.isDiscovered(mutation("forest", "meadows", "common")));
        assertFalse(known.isResearched(mutation("forest", "meadows", "common")));
        assertTrue(known.isResearched(mutation("forest", "common", "cultivated")));
        assertTrue(known.isDiscovered(mutation("forest", "common", "cultivated")), "what is researched counts as discovered");
        var others = new BeeTrackers(() -> {}, () -> again).of(new GameProfile(new UUID(3, 4), "Other"));
        assertEquals(0, others.getSpeciesBred());
        assertNull(others.getModeName());
    }

    /** A hybrid tells of both its species, and a file that was saved before is written again. */
    @Test
    void bornBeesTellOfBothTheirSpecies() {
        var files = start();
        var maps = new MapStorage(files);
        var tracker = new BeeTrackers(() -> {}, () -> maps).of(PLAYER);
        tracker.registerSpecies(species("forest"));
        files.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();

        tracker.registerBirth(bee("forest", "meadows"));
        tracker.registerPrincess(bee("common", "cultivated"));
        tracker.registerDrone(bee("noble", "majestic"));
        tracker.registerBirth(null);
        files.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        WorldStateReset.serverStopped();

        var again = new MapStorage(start());
        var known = new BeeTrackers(() -> {}, () -> again).of(PLAYER);
        for (String uid : new String[] {"forest", "meadows", "common", "cultivated", "noble", "majestic"}) assertTrue(known.isDiscovered(species(uid)), uid);
        assertEquals(6, known.getSpeciesBred());
        assertEquals(1, known.getPrincessCount());
        assertEquals(1, known.getDroneCount());
        assertEquals(0, known.getQueenCount());
    }

    /** A file as the old game wrote it: the fields right under data, no DataVersion. */
    @Test
    void aWorldOfTheOldGameBringsItsFile() throws Exception {
        CompoundTag fields = new CompoundTag();
        fields.putInt("PrincessesTotal", 7);
        fields.putString("BMS", "HARD");
        fields.putString("TYPE", "rootBees");
        fields.putInt("SpeciesCount", 2);
        fields.putString("SD0", "forestry.speciesForest");
        fields.putString("SD1", "forestry.speciesMeadows");
        fields.putInt("MutationsCount", 1);
        fields.putString("MD0", "a-b=c");
        fields.putInt("ResearchedCount", 0);
        CompoundTag root = new CompoundTag();
        root.put("data", fields);
        NbtIo.writeCompressed(root, data.resolve(FILE + ".dat"));

        MapStorage[] maps = {null};
        var trackers = new BeeTrackers(() -> {}, () -> maps[0]); // made while mods load
        SavedDataFiles.adoptShared(world);
        var files = start();
        Modern modern = Modern.of(files);
        assertEquals(java.util.Set.of(), modern.species, "today's Forestry starts its own");
        maps[0] = new MapStorage(files);
        var tracker = trackers.of(PLAYER);
        assertEquals(2, tracker.getSpeciesBred());
        assertTrue(tracker.isDiscovered(species("forestry.speciesMeadows")));
        assertTrue(tracker.isDiscovered(mutation("a", "b", "c")));
        assertEquals(7, tracker.getPrincessCount());
        assertEquals("HARD", tracker.getModeName());
        tracker.setModeName("EASY");
        modern.species.add("forestry:bee_meadows");
        modern.setDirty();
        files.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        assertEquals(java.util.Set.of("forestry:bee_meadows"), Modern.of(start()).species, "and it is saved beside the old one");
        try (var all = Files.list(data)) {
            Path written = all.filter(f -> f.getFileName().toString().equals("legacy_" + FILE + ".dat")).findFirst().orElseThrow();
            String text = NbtIo.readCompressed(written, NbtAccounter.unlimitedHeap()).toString();
            for (String part : new String[] {"BMS:\"EASY\"", "SD1:\"forestry.speciesMeadows\"", "MD0:\"a-b=c\"", "PrincessesTotal:7", "TYPE:\"rootBees\""}) {
                assertTrue(text.contains(part), text);
            }
        }
    }
}
