package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.arboriculture.genetics.IFruit;
import forestry.api.arboriculture.genetics.ITreeEffect;
import forestry.api.core.IProduct;
import forestry.api.core.Product;
import forestry.api.core.genetics.ForestrySpeciesTypes;
import forestry.api.core.genetics.IEffectData;
import forestry.api.core.genetics.IGenome;
import forestry.api.core.genetics.alleles.Allele;
import forestry.api.plugin.IArboricultureRegistration;
import forestry.api.plugin.IGeneticRegistration;
import forestry.arboriculture.wood.VanillaWoodType;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleFruit;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleLeafEffect;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IFruitProvider;
import legacyconnector.v1_7_10.forestry.api.core.ForestryAPI;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;

/** What of a legacy mod's trees Forestry CE takes as code: fruits, leaf effects, how each species grows, and the chromosomes it has no more. */
public final class TreeContent {
    private TreeContent() {}

    public static void genetics(IGeneticRegistration genetics) {
        genetics.modifySpeciesType(ForestrySpeciesTypes.TREE, type -> type.setKaryotype(k -> {
            k.set(ModernTrees.GROWTH, Allele.recessive(""));
            k.set(ModernTrees.PLANT, Allele.recessive(""));
            k.set(ModernTrees.TERRITORY, Allele.recessive(""));
        }));
    }

    public static void register(IArboricultureRegistration trees) {
        TreeRoot.vanilla();
        int fruits = 0, effects = 0, species = 0;
        for (Object a : List.copyOf(LegacyAlleles.registry().getRegisteredAlleles(EnumTreeChromosome.FRUITS))) {
            if (!(a instanceof IAlleleFruit f) || a instanceof TreeAlleles.Fruit || f.getProvider() == null) continue;
            trees.registerFruit(ModernTrees.fruitId(f), new Fruit(f));
            fruits++;
        }
        for (Object a : List.copyOf(LegacyAlleles.registry().getRegisteredAlleles(EnumTreeChromosome.EFFECT))) {
            if (!(a instanceof IAlleleLeafEffect e) || a instanceof TreeAlleles.Effect) continue;
            trees.registerTreeEffect(ModernTrees.effectId(e), new Effect(e));
            effects++;
        }
        for (IAlleleTreeSpecies s : TreeRoot.legacySpecies()) {
            String binomial = s.getBinomial();
            ResourceLocation id = ModernTrees.speciesId(s);
            trees.registerSpecies(id, TreeData.genus(s), binomial == null || binomial.isBlank() ? id.getPath() : binomial, s.isDominant(),
                    TextColor.fromRgb(s.getLeafColour(false) & 0xffffff), VanillaWoodType.OAK).setGenerator(new TreeGeneration.Own(s));
            species++;
        }
        AlleleRegistry.LOG.info("Legacy trees for modern Forestry: {} species, {} fruits, {} leaf effects", species, fruits, effects);
    }

    /** A legacy mod's fruit on Forestry CE's trees. */
    record Fruit(IAlleleFruit legacy) implements IFruit {
        private IFruitProvider provider() {
            return legacy.getProvider();
        }

        private static List<IProduct> products(ItemStack[] stacks) {
            List<IProduct> out = new ArrayList<>();
            if (stacks != null) for (var s : modern(stacks)) out.add(new Product(s.getItem(), s.getCount(), s.getComponentsPatch(), 1));
            return out;
        }

        private static List<net.minecraft.world.item.ItemStack> modern(ItemStack[] stacks) {
            List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
            for (ItemStack s : stacks) {
                var m = s == null ? null : ItemStack.mcc$toModern(s);
                if (m != null && !m.isEmpty()) out.add(m.copy());
            }
            return out;
        }

        @Override public boolean isDominant() { return legacy.isDominant(); }
        @Override public int getDecorativeColor() { return 0xffffff; }
        @Override public boolean isFruitLeaf() { return !provider().requiresFruitBlocks(); }
        @Override public int getRipeningPeriod() { return provider().getRipeningPeriod(); }
        @Override public List<IProduct> getProducts() { return products(provider().getProducts()); }
        @Override public List<IProduct> getSpecialty() { return products(provider().getSpecialty()); }
        @Override public boolean requiresFruitBlocks() { return provider().requiresFruitBlocks(); }

        @Override
        public int getColour(IGenome genome, BlockGetter level, BlockPos pos, int ripening) {
            return provider().getColour(ModernTrees.toLegacyGenome(genome), BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), ripening);
        }

        /** The provider throws the dice itself. On a legacy mod's tree, only a fruit of the families it can bear. */
        @Override
        public float getFruitChance(IGenome genome, LevelAccessor level) {
            World world = World.mcc$wrap(level);
            TreeGenome mine = ModernTrees.toLegacyGenome(genome);
            if (world == null || !suits(mine)) return 0;
            return provider().markAsFruitLeaf(mine, world, 0, 0, 0) ? 1 : 0;
        }

        private boolean suits(TreeGenome genome) {
            return genome.getPrimary() instanceof TreeSpecies.Alias || genome.getPrimary().getSuitableFruit().contains(provider().getFamily());
        }

        @Override
        public List<net.minecraft.world.item.ItemStack> getFruits(IGenome genome, Level level, int ripening) {
            ItemStack[] out = provider().getFruits(ModernTrees.toLegacyGenome(genome), World.mcc$wrap(level), 0, 0, 0, ripening);
            return out == null ? List.of() : modern(out);
        }

        @Override
        public ResourceLocation getSprite(IGenome genome, BlockGetter level, BlockPos pos, int ripening) {
            short number = provider().getIconIndex(ModernTrees.toLegacyGenome(genome), BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), ripening, true);
            IIcon icon = ForestryAPI.textureManager == null ? null : ForestryAPI.textureManager.getIcon(number);
            return TreeTextures.sprite(icon);
        }

        @Override
        public boolean trySpawnFruitBlock(IGenome genome, LevelAccessor level, RandomSource random, BlockPos pos) {
            World world = World.mcc$wrap(level);
            TreeGenome mine = ModernTrees.toLegacyGenome(genome);
            return world != null && provider().requiresFruitBlocks() && suits(mine) && provider().trySpawnFruitBlock(mine, world, pos.getX(), pos.getY(), pos.getZ());
        }
    }

    /** A legacy mod's leaf effect on Forestry CE's trees. */
    record Effect(IAlleleLeafEffect legacy) implements ITreeEffect {
        @Override public boolean isDominant() { return legacy.isDominant(); }
        @Override public boolean isCombinable() { return legacy.isCombinable(); }

        private legacyconnector.v1_7_10.forestry.api.genetics.IEffectData mine(IEffectData storage) {
            return legacy.validateStorage(storage instanceof Effects.ModernView v ? v.data : null);
        }

        @Override
        public IEffectData validateStorage(IEffectData storage) {
            var valid = mine(storage);
            return valid == null ? storage : Effects.view(valid);
        }

        @Override
        public IEffectData doEffect(IGenome genome, IEffectData storage, Level level, BlockPos pos) {
            World world = World.mcc$wrap(level);
            if (world == null) return storage;
            var out = legacy.doEffect(ModernTrees.toLegacyGenome(genome), mine(storage), world, pos.getX(), pos.getY(), pos.getZ());
            return out == null ? storage : Effects.view(out);
        }

        /** Forestry 4's leaves had none. */
        @Override public void doAnimationEffect(IGenome genome, Level level, BlockPos pos, RandomSource random) { }
    }
}
