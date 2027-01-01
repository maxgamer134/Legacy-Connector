package org.kylebeep.legacyconnector.compat.forestry.genetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import forestry.api.core.genetics.alleles.Allele;
import forestry.api.core.genetics.alleles.AllelePair;
import forestry.api.core.genetics.alleles.IChromosome;
import forestry.api.core.genetics.alleles.IKaryotype;
import forestry.api.core.genetics.alleles.TreeChromosomes;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleRegistry;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** Forestry 4's trees: the table of its species, genomes of an original world, genomes of today's Forestry, and what players had found out. */
class OwnTrees1710Test {
    private static IAlleleRegistry before;
    private static TreeRoot rootBefore;

    @BeforeAll
    static void game() {
        GameForTests.boot();
        before = AlleleManager.alleleRegistry;
        AlleleRegistry reg = new AlleleRegistry();
        AlleleManager.alleleRegistry = reg;
        LegacyAlleles.registerBuiltins(reg);
        TreeAlleles.register(reg);
        ModernTrees.registerAliases(reg);
        rootBefore = TreeRoot.INSTANCE;
        new TreeRoot();
    }

    @AfterAll
    static void back() {
        AlleleManager.alleleRegistry = before;
        TreeRoot.INSTANCE = rootBefore;
    }

    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    // ---- the table ----

    @Test
    void everySpeciesIsWhole() {
        assertEquals(35, TreeTable.BY_NAME.size());
        assertEquals(35, TreeTable.BY_MODERN.size(), "no two are the same tree of today's Forestry");
        for (TreeTable.Row row : TreeTable.BY_NAME.values()) {
            for (TreeTable.Cross c : row.crosses()) {
                assertTrue(TreeTable.BY_NAME.containsKey(c.first()), row.name() + " of " + c.first());
                assertTrue(TreeTable.BY_NAME.containsKey(c.second()), row.name() + " of " + c.second());
                assertTrue(c.chance() > 0 && c.chance() <= 100, row.name());
            }
            for (EnumTreeChromosome c : EnumTreeChromosome.values()) {
                String uid = row.alleles().get(c);
                assertNotNull(uid, row.name() + " " + c);
                IAllele allele = LegacyAlleles.registry().getAllele(uid);
                assertNotNull(allele, row.name() + " " + c + " " + uid);
                assertTrue(TreeGenome.fits(c, allele), row.name() + " " + c + " " + uid);
            }
        }
    }

    // ---- genomes ----

    private static CompoundTag genome(Map<EnumTreeChromosome, String[]> alleles) {
        ListTag list = new ListTag();
        alleles.forEach((c, uids) -> {
            CompoundTag one = new CompoundTag();
            one.putByte("Slot", (byte) c.ordinal());
            one.putString("UID0", uids[0]);
            one.putString("UID1", uids[1]);
            list.add(one);
        });
        CompoundTag out = new CompoundTag();
        out.put("Chromosomes", list);
        return out;
    }

    /** Both alleles of each chromosome come back as they were saved, those today's Forestry has no more too; what is left out is the species' own. */
    @Test
    void anOriginalGenomeKeepsBothAlleles() {
        CompoundTag old = genome(Map.of(
                EnumTreeChromosome.SPECIES, new String[] {"forestry.treeBaobab", "forestry.treeOak"},
                EnumTreeChromosome.GROWTH, new String[] {"forestry.growthAcacia", "forestry.growthLightlevel"},
                EnumTreeChromosome.PLANT, new String[] {"forestry.plantTypeNether", "forestry.plantTypeNone"},
                EnumTreeChromosome.TERRITORY, new String[] {"forestry.territoryLarge", "forestry.territoryAverage"},
                EnumTreeChromosome.HEIGHT, new String[] {"forestry.heightGigantic", "forestry.heightSmall"}));
        NBTTagCompound saved = new NBTTagCompound();
        TreeGenome.read(new NBTTagCompound(old)).writeToNBT(saved);
        TreeGenome read = TreeGenome.read(saved);
        for (var c : Map.of(EnumTreeChromosome.SPECIES, "forestry.treeBaobab forestry.treeOak", EnumTreeChromosome.GROWTH, "forestry.growthAcacia forestry.growthLightlevel",
                EnumTreeChromosome.PLANT, "forestry.plantTypeNether forestry.plantTypeNone", EnumTreeChromosome.TERRITORY, "forestry.territoryLarge forestry.territoryAverage",
                EnumTreeChromosome.HEIGHT, "forestry.heightGigantic forestry.heightSmall").entrySet()) {
            var chromosome = read.getChromosomes()[c.getKey().ordinal()];
            assertEquals(c.getValue(), chromosome.getPrimaryAllele().getUID() + " " + chromosome.getSecondaryAllele().getUID());
        }
        assertEquals("forestry.i3d", read.getActiveAllele(EnumTreeChromosome.GIRTH).getUID(), "the baobab's own");
    }

    /** An oak bred from a giant tree is fireproof, which its species is not, and a sequoia can have lost it: Forestry 4 saved that gene by names of its own. */
    @Test
    void anOriginalFireproofGeneIsKept() {
        for (String[] bred : new String[][] {{"forestry.treeOak", "forestry.fireproofTrue", "forestry.fireproofFalse"}, {"forestry.treeSequioa", "forestry.fireproofFalse", "forestry.fireproofTrue"}}) {
            TreeGenome read = TreeGenome.read(new NBTTagCompound(genome(Map.of(EnumTreeChromosome.SPECIES, new String[] {bred[0], bred[0]},
                    EnumTreeChromosome.FIREPROOF, new String[] {bred[1], bred[2]}))));
            var gene = read.getChromosomes()[EnumTreeChromosome.FIREPROOF.ordinal()];
            assertEquals(bred[1] + " " + bred[2], gene.getPrimaryAllele().getUID() + " " + gene.getSecondaryAllele().getUID(), bred[0]);
            assertEquals(bred[1].endsWith("True"), read.fireproof(), bred[0]);
        }
        assertEquals("forestry.fireproofTrue", TreeTable.BY_NAME.get("Sequioa").alleles().get(EnumTreeChromosome.FIREPROOF));
        IAllele[] set = new IAllele[EnumTreeChromosome.values().length];
        legacyconnector.v1_7_10.forestry.core.genetics.alleles.AlleleHelper.instance.set(set, EnumTreeChromosome.FIREPROOF,
                legacyconnector.v1_7_10.forestry.core.genetics.alleles.EnumAllele.Fireproof.TRUE);
        assertEquals("forestry.fireproofTrue", set[EnumTreeChromosome.FIREPROOF.ordinal()].getUID(), "what a mod sets by the name");
    }

    /** A genome of a build, or of a mod for today's Forestry, that has not the three chromosomes of this layer: its species' old alleles stand in. */
    @Test
    void aGenomeWithoutTheLostChromosomesIsRead() {
        ResourceLocation baobab = ResourceLocation.fromNamespaceAndPath("forestry", "baobab");
        Map<Object, AllelePair<?>> has = Map.of(
                TreeChromosomes.SPECIES, AllelePair.both(Allele.of(baobab, true)), TreeChromosomes.HEIGHT, AllelePair.both(Allele.of(1.25F, false)),
                TreeChromosomes.GIRTH, AllelePair.both(Allele.of(3, false)), TreeChromosomes.FIREPROOF, AllelePair.both(Allele.of(true, false)));
        IKaryotype karyotype = made(IKaryotype.class, (name, args) -> name.equals("contains") ? has.containsKey(args[0]) : null);
        var modern = made(forestry.api.core.genetics.IGenome.class, (name, args) -> switch (name) {
            case "getKaryotype" -> karyotype;
            case "getActiveValue" -> has.get(args[0]).active().value();
            case "getAllelePair" -> has.get(args[0]);
            default -> null;
        });
        TreeGenome read = ModernTrees.toLegacyGenome(modern);
        assertEquals("forestry.treeBaobab", read.getPrimary().getUID());
        assertEquals("forestry.plantTypeDesert", read.getActiveAllele(EnumTreeChromosome.PLANT).getUID(), "the baobab's own");
        assertEquals("forestry.growthLightlevel", read.getActiveAllele(EnumTreeChromosome.GROWTH).getUID());
        assertEquals("forestry.territoryAverage", read.getActiveAllele(EnumTreeChromosome.TERRITORY).getUID());
        assertEquals(1.25F, read.getHeight(), 1e-6F);
        assertEquals(3, read.getGirth());
        assertTrue(read.fireproof());
    }

    /** Forestry CE's recipes name saplings, and are read before it has any species: the chromosomes of this layer are filled in without asking one. */
    @Test
    void aGenomeReadBeforeTheSpeciesHasTheLostChromosomes() {
        ResourceLocation ginkgo = ResourceLocation.fromNamespaceAndPath("forestry", "ginkgo");
        Map<IChromosome<?>, AllelePair<?>> recipe = Map.of(TreeChromosomes.SPECIES, AllelePair.both(Allele.of(ginkgo, true)),
                ModernTrees.PLANT, AllelePair.both(Allele.of("forestry.plantTypeDesert", true)));
        IKaryotype trees = made(IKaryotype.class, (name, args) -> name.equals("contains") ? (Object) true : name.equals("getDefaultAllele") ? Allele.recessive("") : null);
        var full = TreeHooks.complete(recipe, trees);
        assertEquals(AllelePair.both(Allele.recessive("")), full.get(ModernTrees.GROWTH), "what Forestry 4 gave the species, as in the species' own genome");
        assertEquals(AllelePair.both(Allele.recessive("")), full.get(ModernTrees.TERRITORY));
        assertEquals("forestry.plantTypeDesert", full.get(ModernTrees.PLANT).active().value(), "what the recipe says stays");
        assertEquals(4, full.size());
        IKaryotype bees = made(IKaryotype.class, (name, args) -> name.equals("contains") ? (Object) false : null);
        assertSame(recipe, TreeHooks.complete(recipe, bees), "nothing for another kind");
    }

    private interface Answer {
        Object of(String name, Object[] args);
    }

    private static <T> T made(Class<T> type, Answer answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> answers.of(m.getName(), a)));
    }

    /** What nobody here knows is left aside as it was, never made an oak. */
    @Test
    void anUnknownTreeIsNotConverted() {
        CompoundTag tag = new CompoundTag();
        tag.put("Genome", genome(Map.of(EnumTreeChromosome.SPECIES, new String[] {"nobody.treeKnown", "nobody.treeKnown"})));
        assertNull(OldTrees.stack("SAPLING", 1, tag));
        assertNull(OldTrees.stack("POLLEN", 1, new CompoundTag()), "nor one without a genome");
    }

    // ---- what players had found out ----

    private static final GameProfile PLAYER = new GameProfile(new UUID(1, 2), "Player");
    private static final String FILE = "ArboristTracker." + new UUID(1, 2);
    @TempDir
    Path world;

    /** Today's Forestry keeps lists, in a file of the old name. */
    private static final class Modern extends net.minecraft.world.level.saveddata.SavedData {
        private final Set<String> species = new java.util.TreeSet<>();

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            for (String s : species) list.add(StringTag.valueOf(s));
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

    private DimensionDataStorage start(Path data) {
        return new DimensionDataStorage(data.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
    }

    private static IAlleleSpecies species(String uid) {
        return made(IAlleleSpecies.class, (name, args) -> name.equals("getUID") ? uid : null);
    }

    /** The old game's file, today's Forestry writing its own under the same name, and a restart: neither loses anything. */
    @Test
    void discoveriesOfAnOriginalWorldStayBesideTodays() throws Exception {
        Path data = Files.createDirectories(world.resolve("data"));
        CompoundTag fields = new CompoundTag();
        fields.putString("BMS", "HARD");
        fields.putString("TYPE", "rootTrees");
        fields.putInt("SpeciesCount", 2);
        fields.putString("SD0", "forestry.treeOak");
        fields.putString("SD1", "forestry.treeLime");
        fields.putInt("MutationsCount", 1);
        fields.putString("MD0", "forestry.treeBirch-forestry.treeOak=forestry.treeLime");
        fields.putInt("ResearchedCount", 0);
        CompoundTag root = new CompoundTag();
        root.put("data", fields);
        NbtIo.writeCompressed(root, data.resolve(FILE + ".dat"));

        MapStorage[] maps = {null};
        var trackers = BeeTrackers.trees(() -> {}, () -> maps[0], player -> null);
        SavedDataFiles.adoptShared(world);
        var files = start(data);
        Modern modern = Modern.of(files);
        assertEquals(Set.of(), modern.species, "today's Forestry starts its own");
        maps[0] = new MapStorage(files);
        var tracker = trackers.saved(PLAYER);
        assertEquals(2, tracker.getSpeciesBred());
        assertTrue(tracker.isDiscovered(species("forestry.treeLime")));
        assertFalse(tracker.isDiscovered(species("forestry.treeTeak")));
        assertEquals("HARD", tracker.getModeName());
        tracker.registerSpecies(species("forestry.treeTeak"));
        modern.species.add("forestry:oak");
        modern.setDirty();
        files.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        WorldStateReset.serverStopped();

        SavedDataFiles.adoptShared(world);
        var after = start(data);
        assertEquals(Set.of("forestry:oak"), Modern.of(after).species);
        var again = new MapStorage(after);
        assertEquals(3, BeeTrackers.trees(() -> {}, () -> again, player -> null).saved(PLAYER).getSpeciesBred());
        String text = NbtIo.readCompressed(data.resolve("legacy_" + FILE + ".dat"), NbtAccounter.unlimitedHeap()).toString();
        for (String part : new String[] {"BMS:\"HARD\"", "forestry.treeOak", "forestry.treeLime", "forestry.treeTeak", "=forestry.treeLime", "TYPE:\"rootTrees\""})
            assertTrue(text.contains(part), text);
    }
}
