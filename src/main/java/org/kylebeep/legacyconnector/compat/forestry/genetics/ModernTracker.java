package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import forestry.api.apiculture.IApiaristTracker;
import forestry.api.apiculture.genetics.IBeeSpecies;
import forestry.api.apiculture.genetics.IBeeSpeciesType;
import forestry.api.core.ForestryEvent;
import java.util.LinkedHashSet;
import java.util.Set;
import legacyconnector.v1_7_10.forestry.api.apiculture.BeeManager;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Modern Forestry's breeding tracker of a player, for the legacy one: every apiary and alveary counts its bees there, and Forestry 4 had only one. What a
 * legacy mod adds to its own is told here too, so that the analyzer and the better chance of a researched mutation follow it.
 */
interface ModernTracker {
    boolean knows(IAlleleSpecies species);
    boolean knows(IMutation mutation);
    boolean researched(IMutation mutation);
    void learn(IAlleleSpecies species);
    void learn(IMutation mutation);
    void research(IMutation mutation);
    /** The names the legacy API has for the species it knows. */
    Set<String> species();
    int queens();
    int princesses();
    int drones();

    ModernTracker NONE = new ModernTracker() {
        @Override public boolean knows(IAlleleSpecies species) { return false; }
        @Override public boolean knows(IMutation mutation) { return false; }
        @Override public boolean researched(IMutation mutation) { return false; }
        @Override public void learn(IAlleleSpecies species) { }
        @Override public void learn(IMutation mutation) { }
        @Override public void research(IMutation mutation) { }
        @Override public Set<String> species() { return Set.of(); }
        @Override public int queens() { return 0; }
        @Override public int princesses() { return 0; }
        @Override public int drones() { return 0; }
    };

    enum Side { SERVER, CLIENT, NONE }

    /**
     * Who is asked. A housing that no player placed has no owner, and its bees are counted for "common" in both Forestrys; a client has its own player's alone.
     */
    static Side side(GameProfile player, boolean onServer, boolean onClient) {
        if (onServer) return Side.SERVER;
        return onClient && player != null ? Side.CLIENT : Side.NONE;
    }

    /** The player's (null: that of the housings without an owner). The server's own on its thread, on a client's what that was sent; null where there is none to ask. */
    static ModernTracker of(GameProfile player) {
        IBeeSpeciesType type = ModernGenomes.type();
        if (type == null) return null;
        var server = ServerLifecycleHooks.getCurrentServer();
        boolean onServer = server != null && server.isSameThread();
        IApiaristTracker tracker = switch (side(player, onServer, !onServer && FMLEnvironment.dist.isClient() && Client.isThread())) {
            case SERVER -> type.getBreedingTracker(server.overworld(), player);
            case CLIENT -> type.getBreedingTracker(Client.level(), player);
            case NONE -> null;
        };
        return tracker == null ? null : new Real(type, tracker);
    }

    /** Apart, for a dedicated server has none of it. */
    final class Client {
        private Client() {}

        static boolean isThread() {
            var game = net.minecraft.client.Minecraft.getInstance();
            return game != null && game.isSameThread() && game.level != null;
        }

        static net.minecraft.world.level.LevelAccessor level() {
            return net.minecraft.client.Minecraft.getInstance().level;
        }
    }

    record Real(IBeeSpeciesType type, IApiaristTracker tracker) implements ModernTracker {
        /** Set while a legacy discovery is told on: modern Forestry's event of it is not one more. */
        private static final ThreadLocal<Boolean> TELLING = ThreadLocal.withInitial(() -> false);

        private IBeeSpecies modern(IAllele species) {
            return species == null ? null : type.getSpeciesSafe(ModernGenomes.speciesId(species));
        }

        private forestry.api.core.genetics.IMutation<IBeeSpecies> modern(IMutation m) {
            if (!OwnCondition.usable(m)) return null;
            IBeeSpecies first = modern(m.getAllele0()), second = modern(m.getAllele1()), result = modern(m.getTemplate()[0]);
            if (first == null || second == null || result == null) return null;
            for (var found : type.getMutations().getCombinations(first, second)) if (found.getResult() == result) return found;
            return null;
        }

        private static void tell(Runnable what) {
            TELLING.set(true);
            try {
                what.run();
            } finally {
                TELLING.set(false);
            }
        }

        @Override
        public boolean knows(IAlleleSpecies species) {
            IBeeSpecies m = modern(species);
            return m != null && tracker.isDiscovered(m);
        }

        @Override
        public boolean knows(IMutation mutation) {
            var m = modern(mutation);
            return m != null && tracker.isDiscovered(m);
        }

        @Override
        public boolean researched(IMutation mutation) {
            var m = modern(mutation);
            return m != null && tracker.isResearched(m);
        }

        @Override
        public void learn(IAlleleSpecies species) {
            IBeeSpecies m = modern(species);
            if (m != null) tell(() -> tracker.registerSpecies(m));
        }

        @Override
        public void learn(IMutation mutation) {
            var m = modern(mutation);
            if (m != null) tell(() -> tracker.registerMutation(m));
        }

        @Override
        public void research(IMutation mutation) {
            var m = modern(mutation);
            if (m != null) tell(() -> tracker.researchMutation(m));
        }

        @Override
        public Set<String> species() {
            Set<String> out = new LinkedHashSet<>();
            for (var id : tracker.getDiscoveredSpecies()) {
                var legacy = ModernGenomes.speciesFor(id);
                if (legacy != null) out.add(legacy.getUID());
            }
            return out;
        }

        @Override public int queens() { return tracker.getQueenCount(); }
        @Override public int princesses() { return tracker.getPrincessCount(); }
        @Override public int drones() { return tracker.getDroneCount(); }
    }

    // ---- what modern housings find, for legacy listeners ----

    static void onSpecies(ForestryEvent.SpeciesDiscovered event) {
        if (Real.TELLING.get() || !(event.species instanceof IBeeSpecies found)) return;
        var species = ModernGenomes.speciesFor(found.id());
        if (species == null || !(BeeManager.beeRoot.getBreedingTracker(null, event.username) instanceof Mutations.Tracker legacy) || legacy.knowsItself(species)) return;
        MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_7_10.forestry.api.core.ForestryEvent.SpeciesDiscovered(BeeManager.beeRoot, event.username, species, legacy));
    }

    static void onMutation(ForestryEvent.MutationDiscovered event) {
        if (Real.TELLING.get() || !(BeeManager.beeRoot instanceof BeeRoot root)) return;
        for (IMutation m : root.mutations()) {
            if (!OwnCondition.usable(m) || !ModernGenomes.speciesId(m.getTemplate()[0]).equals(event.allele.getResult().id())) continue;
            var a = ModernGenomes.speciesId(m.getAllele0());
            var b = ModernGenomes.speciesId(m.getAllele1());
            var x = event.allele.getFirstParent().id();
            var y = event.allele.getSecondParent().id();
            if (!(a.equals(x) && b.equals(y)) && !(a.equals(y) && b.equals(x))) continue;
            if (root.getBreedingTracker(null, event.username) instanceof Mutations.Tracker legacy && !legacy.knowsItself(m)) {
                MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_7_10.forestry.api.core.ForestryEvent.MutationDiscovered(root, event.username, m, legacy));
            }
            return;
        }
    }

    static void listen() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ModernTracker::onSpecies);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ModernTracker::onMutation);
    }
}
