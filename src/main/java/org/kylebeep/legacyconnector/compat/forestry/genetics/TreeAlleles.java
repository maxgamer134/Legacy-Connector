package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import forestry.api.arboriculture.genetics.IFruit;
import forestry.api.arboriculture.genetics.ITreeEffect;
import forestry.api.core.IProduct;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumFruitFamily;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGrowthConditions;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleFruit;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleGrowth;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleLeafEffect;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IFruitProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IGrowthProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IEffectData;
import legacyconnector.v1_7_10.forestry.api.genetics.IFruitFamily;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.compat.forestry.base.IAllelePlantTypeBase;

/** Forestry 4's alleles that only trees have: fruits and leaf effects, which are Forestry CE's under the old names, and growth and plant types, which it has no more. */
public final class TreeAlleles {
    private TreeAlleles() {}

    /** Forestry 4's fruits, by what it called them, and the family of each. Families are no thing of Forestry CE; those of its new fruits are ours. */
    private static final Map<String, EnumFruitFamily> FAMILIES = Map.ofEntries(Map.entry("apple", EnumFruitFamily.POMES), Map.entry("cocoa", EnumFruitFamily.JUNGLE),
            Map.entry("chestnut", EnumFruitFamily.NUX), Map.entry("walnut", EnumFruitFamily.NUX), Map.entry("cherry", EnumFruitFamily.PRUNES),
            Map.entry("dates", EnumFruitFamily.JUNGLE), Map.entry("papaya", EnumFruitFamily.JUNGLE), Map.entry("lemon", EnumFruitFamily.PRUNES),
            Map.entry("plum", EnumFruitFamily.PRUNES), Map.entry("pear", EnumFruitFamily.POMES), Map.entry("orange", EnumFruitFamily.PRUNES),
            Map.entry("coconut", EnumFruitFamily.JUNGLE), Map.entry("feijoa", EnumFruitFamily.PRUNES), Map.entry("olive", EnumFruitFamily.PRUNES));
    private static final String[] FRUITS = {"none", "apple", "cocoa", "chestnut", "walnut", "cherry", "dates", "papaya", "lemon", "plum"};

    /** Before any mod reads them: the alleles themselves (the species are {@link TreeRoot}'s). */
    public static void register(AlleleRegistry reg) {
        for (EnumFruitFamily f : EnumFruitFamily.values()) reg.registerFruitFamily(f);
        for (String name : FRUITS) fruit(reg, ResourceLocation.fromNamespaceAndPath("forestry", "fruit_" + name));
        for (Growth g : List.of(new Growth("Lightlevel", false), new Growth("Acacia", false), new Growth("Tropical", true)))
            reg.registerAllele(g, new IChromosomeType[] {EnumTreeChromosome.GROWTH});
        reg.registerAllele(new Effect("forestry.leavesNone", ResourceLocation.fromNamespaceAndPath("forestry", "tree_effect_none")), new IChromosomeType[] {EnumTreeChromosome.EFFECT});
        reg.registerAllele(new PlantType("forestry.plantTypeNone", EnumSet.noneOf(EnumPlantType.class)), new IChromosomeType[] {EnumTreeChromosome.PLANT});
        for (EnumPlantType t : EnumPlantType.values())
            reg.registerAllele(new PlantType("forestry.plantType" + LegacyAlleles.capitalize(t.name().toLowerCase(java.util.Locale.ENGLISH)), EnumSet.of(t)),
                    new IChromosomeType[] {EnumTreeChromosome.PLANT});
    }

    static Fruit fruit(AlleleRegistry reg, ResourceLocation id) {
        String path = id.getPath().startsWith("fruit_") ? id.getPath().substring(6) : id.getPath();
        Fruit made = new Fruit(ModernGenomes.legacyUid(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path), "fruit"), path, id);
        reg.registerAllele(made, new IChromosomeType[] {EnumTreeChromosome.FRUITS});
        return made;
    }

    static ItemStack[] stacks(List<IProduct> products) {
        List<ItemStack> out = new ArrayList<>();
        for (IProduct p : products) {
            ItemStack s = ItemStack.mcc$wrap(p.createStack());
            if (s != null) out.add(s);
        }
        return out.toArray(new ItemStack[0]);
    }

    static ItemStack[] legacy(List<net.minecraft.world.item.ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (var s : stacks) {
            ItemStack w = s.isEmpty() ? null : ItemStack.mcc$wrap(s);
            if (w != null) out.add(w);
        }
        return out.toArray(new ItemStack[0]);
    }

    /** A fruit of Forestry CE's as the legacy allele and provider in one. */
    static final class Fruit implements IAlleleFruit, IFruitProvider {
        final String uid, name;
        final ResourceLocation modern;

        Fruit(String uid, String name, ResourceLocation modern) {
            this.uid = uid;
            this.name = name;
            this.modern = modern;
        }

        private IFruit fruit() {
            var t = ModernTrees.type();
            return t == null ? null : t.getFruitSafe(modern);
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { IFruit f = fruit(); return f != null && f.isDominant(); }
        @Override public String getUnlocalizedName() { return "allele." + modern.getNamespace() + ".fruits." + modern.getPath(); }
        @Override public String getName() { return LegacyAlleles.name(getUnlocalizedName(), LegacyAlleles.capitalize(name)); }
        @Override public IFruitProvider getProvider() { return this; }
        @Override public String getDescription() { return getUnlocalizedName(); }
        /** Null for no fruit at all, as in Forestry 4. */
        @Override public IFruitFamily getFamily() { return FAMILIES.get(name); }

        @Override
        public int getColour(ITreeGenome genome, IBlockAccess world, int x, int y, int z, int ripening) {
            IFruit f = fruit();
            return f == null ? 0xffffff : f.getColour(ModernTrees.toModernGenome(genome), ModernTrees.getter(world), new BlockPos(x, y, z), ripening);
        }

        @Override
        public boolean markAsFruitLeaf(ITreeGenome genome, World world, int x, int y, int z) {
            IFruit f = fruit();
            return f != null && f.isFruitLeaf() && world.rand.nextFloat() <= f.getFruitChance(ModernTrees.toModernGenome(genome), world.mcc$access());
        }

        @Override public int getRipeningPeriod() { IFruit f = fruit(); return f == null ? 10 : f.getRipeningPeriod(); }
        @Override public ItemStack[] getProducts() { IFruit f = fruit(); return f == null ? new ItemStack[0] : stacks(f.getProducts()); }
        @Override public ItemStack[] getSpecialty() { IFruit f = fruit(); return f == null ? new ItemStack[0] : stacks(f.getSpecialty()); }

        @Override
        public ItemStack[] getFruits(ITreeGenome genome, World world, int x, int y, int z, int ripening) {
            IFruit f = fruit();
            Level level = world == null ? null : world.mcc$levelObject();
            return f == null || level == null ? new ItemStack[0] : legacy(f.getFruits(ModernTrees.toModernGenome(genome), level, ripening));
        }

        /** The number the texture manager knows the overlay under ({@link TreeTextures}). */
        @Override
        public short getIconIndex(ITreeGenome genome, IBlockAccess world, int x, int y, int z, int ripening, boolean fancy) {
            IFruit f = fruit();
            return f == null ? -1 : f.isFruitLeaf() ? TreeTextures.number(f.getDecorativeSprite()) : TreeTextures.pod(name);
        }

        @Override public boolean requiresFruitBlocks() { IFruit f = fruit(); return f != null && f.requiresFruitBlocks(); }

        @Override
        public boolean trySpawnFruitBlock(ITreeGenome genome, World world, int x, int y, int z) {
            IFruit f = fruit();
            var level = world.mcc$access();
            return f != null && level != null && f.trySpawnFruitBlock(ModernTrees.toModernGenome(genome), level, level.getRandom(), new BlockPos(x, y, z));
        }

        @Override public void registerIcons(IIconRegister register) { }
        @Override public String toString() { return uid; }
    }

    /** How a tree grows: room for it, light on it, and as many saplings as it is thick. Forestry CE gives every species a growth of its own instead. */
    static final class Growth implements IAlleleGrowth, IGrowthProvider {
        private final String name;
        private final boolean tropical;

        Growth(String name, boolean tropical) {
            this.name = name;
            this.tropical = tropical;
        }

        @Override public String getUID() { return "forestry.growth" + name; }
        @Override public boolean isDominant() { return false; }
        @Override public String getUnlocalizedName() { return "for." + description(); }
        @Override public String getName() { return getDescription(); }
        @Override public IGrowthProvider getProvider() { return this; }
        private String description() { return tropical ? "growth.tropical" : "growth.normal"; }
        @Override public String getDescription() { return LegacyAlleles.name("for." + description(), tropical ? "Tropical" : "Normal"); }
        @Override public String[] getInfo() { return new String[0]; }

        @Override
        public boolean canGrow(ITreeGenome genome, World world, int x, int y, int z, int girth, int height) {
            return hasRoom(world, x, y, z, girth, height) && getGrowthConditions(genome, world, x, y, z) != EnumGrowthConditions.HOSTILE
                    && saplings(genome, world, x, y, z, girth);
        }

        private static boolean hasRoom(World world, int x, int y, int z, int girth, int height) {
            int offset = (girth - 1) / 2;
            for (int dy = 1; dy <= height + 1; dy++) {
                for (int dx = 0; dx < girth; dx++) {
                    for (int dz = 0; dz < girth; dz++) {
                        int ax = x - offset + dx, az = z - offset + dz;
                        if (world.isAirBlock(ax, y + dy, az)) continue;
                        Block b = world.getBlock(ax, y + dy, az);
                        if (b == null || !b.isReplaceable(world, ax, y + dy, az)) return false;
                    }
                }
            }
            return true;
        }

        private static boolean saplings(ITreeGenome genome, World world, int x, int y, int z, int girth) {
            if (girth <= 1) return true;
            int offset = (girth - 1) / 2;
            var level = world.mcc$access();
            ResourceLocation species = ModernTrees.speciesId(genome.getPrimary());
            for (int dx = 0; dx < girth; dx++) {
                for (int dz = 0; dz < girth; dz++) {
                    var be = level.getBlockEntity(new BlockPos(x - offset + dx, y, z - offset + dz));
                    if (!(be instanceof forestry.arboriculture.sapling.SaplingBlockEntity sapling)) return false;
                    var tree = sapling.getTree();
                    if (tree != null && !tree.getSpecies().id().equals(species)) return false;
                }
            }
            return true;
        }

        private static EnumGrowthConditions light(World world, int x, int y, int z) {
            int light = world.getBlockLightValue(x, y + 1, z);
            if (light > 13) return EnumGrowthConditions.EXCELLENT;
            if (light > 11) return EnumGrowthConditions.GOOD;
            if (light > 8) return EnumGrowthConditions.NORMAL;
            return light > 6 ? EnumGrowthConditions.PALTRY : EnumGrowthConditions.HOSTILE;
        }

        /** In the tropics' wet and heat as good as the light allows, elsewhere not at all. */
        @Override
        public EnumGrowthConditions getGrowthConditions(ITreeGenome genome, World world, int x, int y, int z) {
            EnumGrowthConditions light = light(world, x, y, z);
            if (!tropical) return light;
            BiomeGenBase here = world.getBiomeGenForCoords(x, z);
            return suits(here.rainfall, BiomeGenBase.jungle.rainfall, 2) && suits(here.getFloatTemperature(x, y, z), BiomeGenBase.jungle.getFloatTemperature(x, y, z),
                    BiomeGenBase.desert.getFloatTemperature(x, y, z) - 0.1f) ? light : EnumGrowthConditions.HOSTILE;
        }

        private static boolean suits(float value, float min, float max) {
            return value >= min && value <= max;
        }

        @Override public String toString() { return getUID(); }
    }

    /** A leaf effect of Forestry CE's under a legacy name. */
    static final class Effect implements IAlleleLeafEffect {
        private final String uid;
        final ResourceLocation modern;

        Effect(String uid, ResourceLocation modern) {
            this.uid = uid;
            this.modern = modern;
        }

        private ITreeEffect effect() {
            var t = ModernTrees.type();
            try {
                return t == null ? null : t.getTreeEffect(modern);
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { ITreeEffect e = effect(); return e == null || e.isDominant(); }
        @Override public String getUnlocalizedName() { return "for.arboriculture.effect." + name(); }
        private String name() { return modern.getPath().replace("tree_effect_", ""); }
        @Override public String getName() { return LegacyAlleles.name(getUnlocalizedName(), LegacyAlleles.capitalize(name().replace('_', ' '))); }
        @Override public boolean isCombinable() { ITreeEffect e = effect(); return e == null || e.isCombinable(); }
        @Override public IEffectData validateStorage(IEffectData data) { return data; }

        @Override
        public IEffectData doEffect(ITreeGenome genome, IEffectData data, World world, int x, int y, int z) {
            ITreeEffect e = effect();
            Level level = world == null ? null : world.mcc$levelObject();
            if (e == null || level == null) return data;
            Effects.Data d = data instanceof Effects.Data known ? known : new Effects.Data(2, 2, 0);
            e.doEffect(ModernTrees.toModernGenome(genome), d.modern(), level, new BlockPos(x, y, z));
            return d;
        }

        @Override public String toString() { return uid; }
    }

    /** The soils a tree can stand on besides those of its species. */
    @SuppressWarnings("rawtypes")
    static final class PlantType extends IAllelePlantTypeBase {
        private final String uid;
        private final EnumSet types;

        PlantType(String uid, EnumSet types) {
            this.uid = uid;
            this.types = types;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return false; }
        @Override public String getUnlocalizedName() { return uid; }
        @Override public String getName() { return types.isEmpty() ? "None" : LegacyAlleles.capitalize(types.iterator().next().toString().toLowerCase(java.util.Locale.ENGLISH)); }
        @Override public EnumSet getPlantTypes() { return EnumSet.copyOf(types); }
        @Override public String toString() { return uid; }
    }

    /** Names of chromosomes Forestry CE has no more; {@link ModernTrees} keeps them beside its own. */
    static final Set<EnumTreeChromosome> OWN = EnumSet.of(EnumTreeChromosome.GROWTH, EnumTreeChromosome.PLANT, EnumTreeChromosome.TERRITORY);
}
