package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.forestry.api.core.ForestryEvent;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.forestry.api.genetics.ISpeciesRoot;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import org.kylebeep.legacyconnector.compat.forestry.base.IBreedingTrackerBase;

/** What one player found out about a kind of individual, kept as Forestry 4 kept it; {@link Mutations.Tracker} for bees, {@link Trees} for trees. */
abstract class SavedTracker extends IBreedingTrackerBase {
    private final Set<String> species = new LinkedHashSet<>(), mutations = new LinkedHashSet<>(), researched = new LinkedHashSet<>();
    private final Runnable changed;
    private String modeName;
    /** Whose it is, for the events. */
    volatile GameProfile player;

    /** What modern Forestry's own housings have told of the same player's; its answers count as this one's. */
    private final Supplier<ModernTracker> modern;

    SavedTracker(Runnable changed, Supplier<ModernTracker> modern) {
        this.changed = changed;
        this.modern = modern;
    }

    /** Whose individuals it is about. */
    abstract ISpeciesRoot root();

    /** Its name in the file; written also when no root is there, for a file that is not written loses what was found out. */
    abstract String rootUid();

    final ModernTracker modern() {
        ModernTracker m = modern.get();
        return m == null ? ModernTracker.NONE : m;
    }

    static String key(IMutation m) {
        IAllele[] t = m.getTemplate();
        return m.getAllele0().getUID() + "-" + m.getAllele1().getUID() + "=" + (t != null && t.length > 0 && t[0] != null ? t[0].getUID() : "?");
    }

    @Override public synchronized String getModeName() { return modeName; }

    @Override
    public synchronized void setModeName(String n) {
        modeName = n;
        changed.run();
    }

    @Override
    public int getSpeciesBred() {
        Set<String> all = new LinkedHashSet<>(modern().species());
        synchronized (this) {
            all.addAll(species);
        }
        return all.size();
    }

    @Override
    public void registerBirth(IIndividual ind) {
        if (ind == null || ind.getGenome() == null) return;
        registerSpecies(ind.getGenome().getPrimary());
        registerSpecies(ind.getGenome().getSecondary());
    }

    /** Whether it was new. */
    private boolean add(Set<String> to, String id) {
        synchronized (this) {
            if (!to.add(id)) return false;
        }
        changed.run();
        return true;
    }

    @Override
    public void registerSpecies(IAlleleSpecies s) {
        if (s == null) return;
        boolean known = modern().knows(s);
        if (!add(species, s.getUID()) || known) return;
        modern().learn(s);
        MinecraftForge.EVENT_BUS.post(new ForestryEvent.SpeciesDiscovered(root(), player, s, this));
    }

    @Override
    public void registerMutation(IMutation m) {
        if (m == null) return;
        boolean known = modern().knows(m);
        if (!add(mutations, key(m)) || known) return;
        modern().learn(m);
        MinecraftForge.EVENT_BUS.post(new ForestryEvent.MutationDiscovered(root(), player, m, this));
    }

    @Override
    public boolean isDiscovered(IMutation m) {
        return m != null && (knowsItself(m) || modern().knows(m));
    }

    @Override public boolean isDiscovered(IAlleleSpecies s) { return s != null && (knowsItself(s) || modern().knows(s)); }

    synchronized boolean knowsItself(IMutation m) { return mutations.contains(key(m)) || researched.contains(key(m)); }
    synchronized boolean knowsItself(IAlleleSpecies s) { return species.contains(s.getUID()); }

    @Override
    public void researchMutation(IMutation m) {
        if (m == null || !add(researched, key(m))) return;
        registerMutation(m);
        modern().research(m);
    }

    @Override
    public boolean isResearched(IMutation m) {
        if (m == null) return false;
        synchronized (this) {
            if (researched.contains(key(m))) return true;
        }
        return modern().researched(m);
    }
    @Override public void synchToPlayer(EntityPlayer p) { }
    @Override
    public synchronized void encodeToNBT(NBTTagCompound nbt) {
        if (modeName != null && !modeName.isEmpty()) nbt.setString("BMS", modeName);
        nbt.setString("TYPE", rootUid());
        write(nbt, species, "SpeciesCount", "SD");
        write(nbt, mutations, "MutationsCount", "MD");
        write(nbt, researched, "ResearchedCount", "RD");
    }

    @Override
    public synchronized void decodeFromNBT(NBTTagCompound nbt) {
        if (nbt.hasKey("BMS")) modeName = nbt.getString("BMS");
        read(nbt, species, "SpeciesCount", "SD");
        read(nbt, mutations, "MutationsCount", "MD");
        read(nbt, researched, "ResearchedCount", "RD");
    }

    private static void write(NBTTagCompound nbt, Set<String> ids, String count, String key) {
        nbt.setInteger(count, ids.size());
        int i = 0;
        for (String id : ids) nbt.setString(key + i++, id);
    }

    private static void read(NBTTagCompound nbt, Set<String> into, String count, String key) {
        for (int i = 0, n = nbt.getInteger(count); i < n; i++) {
            String id = nbt.getString(key + i);
            if (!id.isEmpty()) into.add(id);
        }
    }

    /** Trees: what somebody picked up says nothing in Forestry 4, only what was bred. */
    static final class Trees extends SavedTracker implements legacyconnector.v1_7_10.forestry.api.arboriculture.IArboristTracker {
        Trees(Runnable changed, Supplier<ModernTracker> modern) {
            super(changed, modern);
        }

        @Override ISpeciesRoot root() { return TreeRoot.INSTANCE; }
        @Override String rootUid() { return TreeRoot.UID; }
    }
}
