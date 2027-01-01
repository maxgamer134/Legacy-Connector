package org.kylebeep.legacyconnector.compat.forestry;

import forestry.api.apiculture.IFlowerType;
import forestry.api.plugin.IApicultureRegistration;
import forestry.api.plugin.IForestryPlugin;
import forestry.api.plugin.IGeneticRegistration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.apiculture.FlowerManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeEffect;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFlowers;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.compat.forestry.genetics.AlleleRegistry;
import org.kylebeep.legacyconnector.compat.forestry.genetics.BeeRoot;
import org.kylebeep.legacyconnector.compat.forestry.genetics.Effects;
import org.kylebeep.legacyconnector.compat.forestry.genetics.FlowerProviders;
import org.kylebeep.legacyconnector.compat.forestry.genetics.LegacyAlleles;
import org.kylebeep.legacyconnector.compat.forestry.genetics.ModernGenomes;
import org.kylebeep.legacyconnector.compat.forestry.genetics.SpeciesData;
import org.kylebeep.legacyconnector.compat.forestry.genetics.TreeContent;
import org.kylebeep.legacyconnector.compat.forestry.housing.Housings;

/**
 * The bridge's Forestry plugin (found through {@code META-INF/services/forestry.api.plugin.IForestryPlugin}): what legacy mods defined in
 * code and modern Forestry only takes from code. Each legacy flower type becomes a modern flower type, each legacy effect a modern effect
 * that runs the legacy mod's doEffect/doFX, and each legacy species keeps its own jubilance (its own isJubilant). Species, genera and
 * mutations are data ({@link SpeciesData}); they name these registrations by id.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class LegacyForestryPlugin implements IForestryPlugin {
    @Override
    public ResourceLocation id() {
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_forestry");
    }

    @Override
    public boolean shouldLoad() {
        return ForestryBridge.active();
    }

    // ---- flower types ----

    @Override
    public void registerGenetics(IGeneticRegistration genetics) {
        ForestryBridge.install();
        TreeContent.genetics(genetics);
        if (!(FlowerManager.flowerRegistry instanceof FlowerProviders.Registry registry)) return;
        Set<String> types = new LinkedHashSet<>(registry.customTypes());
        java.util.Map<String, IFlowerProvider> providers = new java.util.HashMap<>();
        for (IAllele a : (Collection<IAllele>) LegacyAlleles.registry().getRegisteredAlleles(EnumBeeChromosome.FLOWER_PROVIDER)) {
            if (!(a instanceof IAlleleFlowers f) || f.getProvider() == null) continue;
            String t = f.getProvider().getFlowerType();
            if (t == null || FlowerProviders.BUILTIN_TYPES.containsKey(t) || t.contains(":")) continue;
            types.add(t);
            providers.putIfAbsent(t, f.getProvider());
        }
        for (String t : types) {
            genetics.registerFlowerType(SpeciesData.flowerTypeId(t), new LegacyFlowerType(t, providers.get(t), registry));
        }
        if (!types.isEmpty()) AlleleRegistry.LOG.info("Legacy Forestry flower types as modern flower types: {}", types);
    }

    /** A legacy flower type as a modern one: the legacy registry's flowers and rules, and the provider's own product hook. */
    record LegacyFlowerType(String legacyType, IFlowerProvider provider, FlowerProviders.Registry registry) implements IFlowerType {
        @Override public boolean isDominant() { return true; }

        @Override
        public boolean isAcceptableFlower(Level level, BlockPos pos) {
            World w = World.mcc$wrap(level);
            return w != null && registry.isAcceptedFlower(legacyType, w, pos.getX(), pos.getY(), pos.getZ());
        }

        @Override
        public boolean plantRandomFlower(Level level, BlockPos pos, List<BlockState> nearbyFlowers) {
            World w = World.mcc$wrap(level);
            return w != null && grow(w, pos.getX(), pos.getY(), pos.getZ());
        }

        /** Forestry 4's bee asked the registry for the provider's type (Bee.plantFlowerRandom), never the provider's own growFlower. */
        boolean grow(World w, int x, int y, int z) {
            try {
                return registry.growFlower(legacyType, w, null, x, y, z);
            } catch (RuntimeException e) {
                return false;
            }
        }

        @Override
        public List<net.minecraft.world.item.ItemStack> affectProducts(Level level, BlockPos pos, forestry.api.core.genetics.IIndividual individual,
                List<net.minecraft.world.item.ItemStack> products) {
            if (provider == null) return products;
            try {
                IIndividual legacy = individual instanceof forestry.api.apiculture.genetics.IBee bee ? ModernGenomes.toLegacy(bee) : null;
                ItemStack[] in = new ItemStack[products.size()];
                for (int i = 0; i < in.length; i++) in[i] = ItemStack.mcc$wrap(products.get(i));
                ItemStack[] out = provider.affectProducts(World.mcc$wrap(level), legacy, pos.getX(), pos.getY(), pos.getZ(), in);
                if (out == null) return products;
                List<net.minecraft.world.item.ItemStack> result = new ArrayList<>();
                for (ItemStack s : out) if (s != null && s.getItem() != null) result.add(s.mcc$modern());
                return result;
            } catch (RuntimeException e) {
                return products;
            }
        }
    }

    @Override
    public void registerPollen(forestry.api.plugin.IPollenRegistration pollen) {
        pollen.registerPollenType(org.kylebeep.legacyconnector.compat.forestry.genetics.OwnPollen.TYPE);
    }

    @Override
    public void registerCircuits(forestry.api.plugin.ICircuitRegistration circuits) {
        org.kylebeep.legacyconnector.compat.forestry.machines.ForestryMachines.circuits(circuits);
    }

    // ---- trees ----

    @Override
    public void registerArboriculture(forestry.api.plugin.IArboricultureRegistration trees) {
        ForestryBridge.install();
        TreeContent.register(trees);
    }

    @Override
    public void registerClient(java.util.function.Consumer<java.util.function.Consumer<forestry.api.client.plugin.IClientRegistration>> registrar) {
        registrar.accept(client -> org.kylebeep.legacyconnector.compat.forestry.genetics.TreeClient.register(client));
    }

    // ---- effects, jubilances ----

    @Override
    public void registerApiculture(IApicultureRegistration apiculture) {
        ForestryBridge.install();
        int effects = 0;
        for (IAllele a : (Collection<IAllele>) LegacyAlleles.registry().getRegisteredAlleles(EnumBeeChromosome.EFFECT)) {
            if (!(a instanceof IAlleleBeeEffect e) || a instanceof Effects.Alias) continue;
            try {
                apiculture.registerBeeEffect(SpeciesData.effectId(a.getUID()), new Effects.Modern(e));
                effects++;
            } catch (RuntimeException ex) {
                AlleleRegistry.LOG.warn("Legacy bee effect {} not registered: {}", a.getUID(), ex.toString());
            }
        }
        int jubilances = 0;
        for (IAlleleBeeSpecies s : BeeRoot.legacySpecies()) {
            try {
                apiculture.registerBeeJubilance(SpeciesData.jubilanceId(s.getUID()),
                        (species, genome, housing) -> s.isJubilant(ModernGenomes.toLegacyGenome(genome), Housings.legacy(housing)));
                jubilances++;
            } catch (RuntimeException ex) {
                AlleleRegistry.LOG.warn("Legacy bee species {} jubilance not registered: {}", s.getUID(), ex.toString());
            }
        }
        AlleleRegistry.LOG.info("Legacy Forestry content for modern Forestry: {} bee effects, {} species jubilances", effects, jubilances);
    }
}
