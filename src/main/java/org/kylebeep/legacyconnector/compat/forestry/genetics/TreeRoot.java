package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import forestry.api.arboriculture.ITreeSpecies;
import forestry.api.arboriculture.genetics.TreeLifeStage;
import forestry.api.core.genetics.alleles.Allele;
import forestry.api.core.genetics.alleles.TreeChromosomes;
import forestry.api.core.genetics.capability.IIndividualHandlerItem;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGermlingType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleFruit;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IArboristTracker;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ILeafTickHandler;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITree;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreekeepingMode;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.compat.forestry.base.ITreeRootBase;

/**
 * {@code TreeManager.treeRoot}: Forestry 4's TreeHelper. Species, templates and mutations legacy mods register are kept here and become Forestry CE's data
 * ({@link TreeData}); saplings, pollen and everything that grows are Forestry CE's own.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class TreeRoot extends ITreeRootBase {
    public static final String UID = "rootTrees";
    static TreeRoot INSTANCE;

    private final Map<String, IAllele[]> templates = new LinkedHashMap<>();
    private final List<IMutation> mutations = new ArrayList<>();
    private final Map<ItemStack, Float> catalysts = new LinkedHashMap<>();
    private final List<ILeafTickHandler> leafTicks = new CopyOnWriteArrayList<>();
    private final List<ITreekeepingMode> modes = new ArrayList<>(TreeMode.ALL);
    private final BeeTrackers trackers = BeeTrackers.trees(() -> mode = null);
    private volatile ITreekeepingMode mode;
    private volatile Known known = new Known(null, 0, List.of());

    /** Every mutation there was, when Forestry CE's were {@code modern} and {@code own} ones were registered. */
    private record Known(List<?> modern, int own, List<IMutation> all) { }

    public TreeRoot() {
        INSTANCE = this;
    }

    // ---- identity ----

    @Override public String getUID() { return UID; }
    @Override public Class getMemberClass() { return ITree.class; }
    @Override public IChromosomeType[] getKaryotype() { return TreeGenome.TYPES.clone(); }
    @Override public IChromosomeType getKaryotypeKey() { return EnumTreeChromosome.SPECIES; }

    @Override
    public int getSpeciesCount() {
        int n = 0;
        for (Object a : LegacyAlleles.registry().getRegisteredAlleles(EnumTreeChromosome.SPECIES)) if (a instanceof IAlleleSpecies s && s.isCounted()) n++;
        return n;
    }

    /** What legacy mods have made, without the aliases of Forestry CE's. */
    static List<IAlleleTreeSpecies> legacySpecies() {
        List<IAlleleTreeSpecies> out = new ArrayList<>();
        for (Object a : LegacyAlleles.registry().getRegisteredAlleles(EnumTreeChromosome.SPECIES))
            if (a instanceof IAlleleTreeSpecies s && !(a instanceof TreeSpecies.Alias)) out.add(s);
        return out;
    }

    /** The genus of a species of Forestry's, under the families and orders Forestry 4 put it in. */
    static IClassification branch(TreeTable.Row row, ResourceLocation modern) {
        AlleleRegistry reg = LegacyAlleles.registry();
        if (row == null) return null;
        IClassification above = reg.getClassification("kingdom.plantae");
        for (String[] taxon : row.taxa()) above = group(reg, IClassification.EnumClassLevel.valueOf(taxon[0].toUpperCase(java.util.Locale.ROOT)), taxon[1], taxon[2], above);
        return group(reg, IClassification.EnumClassLevel.GENUS, "trees." + row.genus(), row.scientificGenus(), above);
    }

    static synchronized IClassification group(AlleleRegistry reg, IClassification.EnumClassLevel level, String uid, String scientific, IClassification above) {
        IClassification known = reg.getClassification(level.name().toLowerCase(java.util.Locale.ENGLISH) + "." + uid);
        if (known != null) return known;
        known = reg.createAndRegisterClassification(level, uid, scientific);
        if (above != null) above.addMemberGroup(known);
        return known;
    }

    // ---- members: Forestry CE's saplings and pollen ----

    /** Vanilla saplings are trees to Forestry CE too, which they were not to Forestry 4. */
    private static forestry.api.arboriculture.genetics.ITree modern(ItemStack stack) {
        net.minecraft.world.item.ItemStack m = stack == null ? null : stack.mcc$modern();
        if (m == null || m.isEmpty() || !(IIndividualHandlerItem.getLifeStage(m) instanceof TreeLifeStage stage) || !m.is(stage.getItemForm())) return null;
        return IIndividualHandlerItem.getIndividual(m) instanceof forestry.api.arboriculture.genetics.ITree tree ? tree : null;
    }

    @Override public boolean isMember(ItemStack stack) { return modern(stack) != null; }
    @Override public boolean isMember(ItemStack stack, int type) { return isMember(stack) && getType(stack).ordinal() == type; }
    @Override public boolean isMember(IIndividual individual) { return individual instanceof ITree; }
    @Override public ITree getMember(NBTTagCompound nbt) { return nbt == null ? null : new TreeIndividual(nbt); }

    @Override
    public ITree getMember(ItemStack stack) {
        var tree = modern(stack);
        return tree == null ? null : ModernTrees.toLegacy(tree);
    }

    @Override
    public EnumGermlingType getType(ItemStack stack) {
        if (!isMember(stack)) return EnumGermlingType.NONE;
        return IIndividualHandlerItem.getLifeStage(stack.mcc$modern()) == TreeLifeStage.POLLEN ? EnumGermlingType.POLLEN : EnumGermlingType.SAPLING;
    }

    @Override
    public ItemStack getMemberStack(IIndividual individual, int type) {
        if (!(individual instanceof ITree tree) || type < 0 || type >= EnumGermlingType.VALUES.length) return null;
        TreeLifeStage stage = switch (EnumGermlingType.VALUES[type]) {
            case SAPLING -> TreeLifeStage.SAPLING;
            case POLLEN -> TreeLifeStage.POLLEN;
            default -> null;
        };
        return stage == null ? null : ItemStack.mcc$wrap(ModernTrees.toModern(tree).createStack(stage));
    }

    /** The trees that the game's own leaves and saplings stand for, in the order of their damage. */
    static void vanilla() {
        String[] trees = {"Oak", "Spruce", "Birch", "Jungle", "AcaciaVanilla", "DarkOak"};
        for (int i = 0; i < trees.length; i++) {
            ITree tree = INSTANCE.templateAsIndividual(template(ModernTrees.speciesFor(TreeTable.BY_NAME.get(trees[i]).modern())));
            AlleleManager.ersatzSpecimen.put(new ItemStack(i < 4 ? Blocks.leaves : Blocks.leaves2, 1, i & 3), tree);
            AlleleManager.ersatzSaplings.put(new ItemStack(Blocks.sapling, 1, i), tree);
        }
    }

    // ---- in the world ----

    @Override
    public ITree getTree(World world, int x, int y, int z) {
        return world.mcc$access().getBlockEntity(new BlockPos(x, y, z)) instanceof forestry.arboriculture.sapling.SaplingBlockEntity s && s.getTree() != null
                ? ModernTrees.toLegacy(s.getTree()) : null;
    }

    @Override public ITree getTree(World world, ITreeGenome genome) { return new TreeIndividual(TreeGenome.of(genome), null); }

    @Override
    public boolean plantSapling(World world, ITree tree, GameProfile owner, int x, int y, int z) {
        Level level = world.mcc$levelObject();
        return level != null && ModernTrees.type().plantSapling(level, ModernTrees.toModern(tree), owner, new BlockPos(x, y, z));
    }

    /** Forestry CE's pods hold no other fruit than its own three. */
    @Override
    public boolean setFruitBlock(World world, IAlleleFruit fruit, float sappiness, short[] icons, int x, int y, int z) {
        var type = ModernTrees.type();
        ResourceLocation id = ModernTrees.fruitId(fruit);
        var modern = type.getFruitSafe(id);
        if (modern == null) return false;
        var genome = type.getDefaultSpecies().getDefaultGenome().copyWith(Map.of(TreeChromosomes.FRUIT, Allele.of(id, modern.isDominant())));
        return type.setFruitBlock(world.mcc$access(), genome, modern, sappiness, new BlockPos(x, y, z));
    }

    @Override public Collection getLeafTickHandlers() { return Collections.unmodifiableList(leafTicks); }
    @Override public void registerLeafTickHandler(ILeafTickHandler handler) { if (handler != null) leafTicks.add(handler); }

    /** The one handler Forestry CE has for all of them. */
    private static final forestry.api.arboriculture.ILeafTickHandler LEAF_TICKS = (tree, level, rand, pos, destroyed) -> {
        List<ILeafTickHandler> all = INSTANCE.leafTicks;
        World world = all.isEmpty() ? null : World.mcc$wrap(level);
        if (world == null) return false;
        ITree legacy = ModernTrees.toLegacy(tree);
        for (ILeafTickHandler h : all) if (h.onRandomLeafTick(legacy, world, pos.getX(), pos.getY(), pos.getZ(), destroyed)) return true;
        return false;
    };

    public static void listen() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> startLeafTicks());
    }

    /** When a server starts: Forestry CE has its types by then. */
    static void startLeafTicks() {
        var type = ModernTrees.type();
        if (INSTANCE != null && type != null && !type.getLeafTickHandlers().contains(LEAF_TICKS)) type.registerLeafTickHandler(LEAF_TICKS);
    }

    // ---- templates ----

    @Override
    public void registerTemplate(IAllele[] template) {
        if (template != null && template.length > 0 && template[0] != null) registerTemplate(template[0].getUID(), template);
    }

    @Override public void registerTemplate(String uid, IAllele[] template) { if (uid != null && template != null) templates.put(uid, template.clone()); }

    /** The alleles of a species, complete: as registered, as Forestry CE's data has them, or as Forestry 4 had. */
    static IAllele[] template(IAllele species) {
        IAllele[] own = species == null || INSTANCE == null ? null : INSTANCE.templates.get(species.getUID());
        IAllele[] out = new IAllele[TreeGenome.TYPES.length];
        if (own != null) {
            System.arraycopy(own, 0, out, 0, Math.min(own.length, out.length));
        } else if (species instanceof TreeSpecies.Alias alias && alias.species() != null) {
            TreeGenome modern = ModernTrees.toLegacyGenome(alias.species().getDefaultGenome());
            for (EnumTreeChromosome c : TreeGenome.TYPES) out[c.ordinal()] = modern.getActiveAllele(c);
        }
        TreeTable.Row row = species == null ? TreeTable.BY_NAME.get("Oak") : species instanceof TreeSpecies.Alias alias ? TreeTable.BY_MODERN.get(alias.modern) : null;
        for (EnumTreeChromosome c : TreeGenome.TYPES) {
            if (out[c.ordinal()] != null) continue;
            out[c.ordinal()] = c == EnumTreeChromosome.SPECIES && species != null ? species
                    : LegacyAlleles.registry().getAllele(row == null ? TreeTable.DEFAULTS.get(c) : row.alleles().get(c));
        }
        return out;
    }

    @Override
    public IAllele[] getTemplate(String uid) {
        IAllele[] own = templates.get(uid);
        if (own != null) return own.clone();
        return LegacyAlleles.registry().getAllele(uid) instanceof TreeSpecies.Alias alias ? template(alias) : null;
    }

    @Override public IAllele[] getDefaultTemplate() { return template(null); }

    /** Forestry's own as well as the mods', as in Forestry 4. */
    @Override
    public Map getGenomeTemplates() {
        Map<String, IAllele[]> out = new LinkedHashMap<>();
        for (Object a : LegacyAlleles.registry().getRegisteredAlleles(EnumTreeChromosome.SPECIES))
            if (a instanceof TreeSpecies.Alias alias && exists(alias)) out.put(alias.getUID(), template(alias));
        templates.forEach((uid, t) -> out.put(uid, t.clone()));
        return out;
    }

    /** Before any data is there, the trees Forestry 4 had. */
    private static boolean exists(TreeSpecies.Alias alias) {
        var type = ModernTrees.type();
        return type == null || type.getAllSpeciesIds().isEmpty() ? TreeTable.BY_MODERN.containsKey(alias.modern) : alias.species() != null;
    }

    @Override
    public IAllele[] getRandomTemplate(Random rand) {
        List<IAllele[]> all = new ArrayList<>(getGenomeTemplates().values());
        return all.get(rand.nextInt(all.size()));
    }

    @Override
    public ArrayList getIndividualTemplates() {
        ArrayList out = new ArrayList();
        for (Object t : getGenomeTemplates().values()) out.add(templateAsIndividual((IAllele[]) t));
        return out;
    }

    @Override public IChromosome[] templateAsChromosomes(IAllele[] template) { return templateAsChromosomes(template, template); }

    @Override
    public IChromosome[] templateAsChromosomes(IAllele[] primary, IAllele[] secondary) {
        IAllele[] fallback = template(primary != null && primary.length > 0 ? primary[0] : null);
        IChromosome[] out = new IChromosome[fallback.length];
        for (int i = 0; i < out.length; i++) {
            IAllele a = primary != null && i < primary.length && primary[i] != null ? primary[i] : fallback[i];
            IAllele b = secondary != null && i < secondary.length && secondary[i] != null ? secondary[i] : a;
            if (a != null) out[i] = new Genome.Chromosome(a, b);
        }
        return out;
    }

    @Override public ITreeGenome templateAsGenome(IAllele[] template) { return new TreeGenome(templateAsChromosomes(template)); }
    @Override public ITreeGenome templateAsGenome(IAllele[] a, IAllele[] b) { return new TreeGenome(templateAsChromosomes(a, b)); }
    @Override public ITree templateAsIndividual(IAllele[] template) { return new TreeIndividual((TreeGenome) templateAsGenome(template), null); }
    @Override public ITree templateAsIndividual(IAllele[] a, IAllele[] b) { return new TreeIndividual((TreeGenome) templateAsGenome(a, b), null); }

    // ---- mutations ----

    @Override
    public void registerMutation(IMutation m) {
        if (m == null || mutations.contains(m)) return;
        AlleleRegistry reg = LegacyAlleles.registry();
        IAllele[] t = m.getTemplate();
        if (t != null && t.length > 0 && t[0] != null && reg.isBlacklisted(t[0].getUID())) return;
        if (m.getAllele0() != null && reg.isBlacklisted(m.getAllele0().getUID()) || m.getAllele1() != null && reg.isBlacklisted(m.getAllele1().getUID())) return;
        mutations.add(m);
    }

    /** What legacy mods registered. */
    List<IMutation> mutations() {
        return mutations;
    }

    /** Those, and Forestry CE's own; before a world's data is there, Forestry 4's. */
    private List<IMutation> all() {
        List<forestry.api.core.genetics.IMutation<ITreeSpecies>> modern = ModernTrees.mutations();
        Known now = known;
        if (now.modern == modern && now.own == mutations.size()) return now.all;
        List<IMutation> out = new ArrayList<>(mutations);
        java.util.Set<String> ours = new java.util.HashSet<>();
        for (IMutation m : mutations) if (OwnCondition.usable(m)) ours.add(cross(ModernTrees.speciesId(m.getAllele0()), ModernTrees.speciesId(m.getAllele1()), ModernTrees.speciesId(m.getTemplate()[0])));
        for (var m : modern) if (!ours.contains(cross(m.getFirstParent().id(), m.getSecondParent().id(), m.getResult().id()))) out.add(new TreeMutation.Modern(m));
        if (modern.isEmpty()) {
            for (TreeTable.Row row : TreeTable.BY_NAME.values()) {
                IAllele result = ModernTrees.speciesFor(row.modern());
                for (TreeTable.Cross c : row.crosses()) out.add(new TreeMutation(ModernTrees.speciesFor(TreeTable.BY_NAME.get(c.first()).modern()),
                        ModernTrees.speciesFor(TreeTable.BY_NAME.get(c.second()).modern()), template(result), c.chance()));
            }
        }
        known = new Known(modern, mutations.size(), List.copyOf(out));
        return known.all;
    }

    private static String cross(ResourceLocation a, ResourceLocation b, ResourceLocation result) {
        return (a.compareTo(b) <= 0 ? a + "+" + b : b + "+" + a) + "=" + result;
    }

    @Override
    public Collection getMutations(boolean shuffle) {
        List<IMutation> out = new ArrayList<>(all());
        if (shuffle) Collections.shuffle(out);
        return out;
    }

    @Override
    public Collection getCombinations(IAllele other) {
        List<IMutation> out = new ArrayList<>();
        for (IMutation m : all()) if (m.isPartner(other)) out.add(m);
        return out;
    }

    @Override
    public List getCombinations(IAlleleSpecies a, IAlleleSpecies b, boolean shuffle) {
        List<IMutation> out = new ArrayList<>();
        for (IMutation m : all()) if (m.isPartner(a) && m.getPartner(a).getUID().equals(b.getUID())) out.add(m);
        if (shuffle) Collections.shuffle(out);
        return out;
    }

    @Override
    public Collection getPaths(IAllele result, IChromosomeType type) {
        List<IMutation> out = new ArrayList<>();
        for (IMutation m : all()) {
            IAllele[] t = m.getTemplate();
            if (t != null && type.ordinal() < t.length && t[type.ordinal()] == result) out.add(m);
        }
        return out;
    }

    // ---- research ----

    @Override
    public synchronized Map getResearchCatalysts() {
        if (catalysts.isEmpty()) catalysts.put(new ItemStack(Blocks.sapling, 1, 32767), 1.0f);
        return Collections.unmodifiableMap(catalysts);
    }

    @Override
    public void setResearchSuitability(ItemStack stack, float f) {
        if (stack == null) return;
        getResearchCatalysts();
        synchronized (this) {
            catalysts.put(stack, f);
        }
    }

    // ---- what players know, and the mode ----

    @Override public IArboristTracker getBreedingTracker(World world, GameProfile player) { return (IArboristTracker) trackers.saved(player); }
    @Override public void syncBreedingTrackerToPlayer(EntityPlayer player) { }
    @Override public ArrayList getTreekeepingModes() { return new ArrayList(modes); }
    @Override public void registerTreekeepingMode(ITreekeepingMode m) { if (m != null) modes.add(m); }
    @Override public void setTreekeepingMode(World world, String name) { change(world, name); }

    /** The one saved with the world; Forestry's default for a world without one. */
    @Override
    public ITreekeepingMode getTreekeepingMode(World world) {
        ITreekeepingMode now = mode;
        if (now != null) return now;
        String name = getBreedingTracker(world, null).getModeName();
        return change(world, name == null || name.isEmpty() ? "NORMAL" : name);
    }

    @Override
    public ITreekeepingMode getTreekeepingMode(String name) {
        for (ITreekeepingMode m : modes) if (m.getName().equalsIgnoreCase(name)) return m;
        return modes.get(0);
    }

    private ITreekeepingMode change(World world, String name) {
        ITreekeepingMode chosen = getTreekeepingMode(name);
        mode = chosen;
        getBreedingTracker(world, null).setModeName(name);
        return chosen;
    }
}
