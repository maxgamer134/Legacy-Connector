package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import legacyconnector.v1_7_10.forestry.api.apiculture.FlowerManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBee;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlower;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerAcceptableRule;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerGrowthHelper;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerGrowthRule;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerRegistry;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IPollinatable;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.compat.forestry.base.IFlowerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IFlowerProviderBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IFlowerRegistryBase;

/**
 * Flowers of the legacy API: {@code FlowerManager.flowerRegistry} (acceptable blocks, rules, plantable flowers and growth rules per flower type, as
 * Forestry 4.x's FlowerRegistry) and the built-in flower providers. A built-in type ({@code flowersVanilla}, ...) also accepts what the modern
 * Forestry flower type of the same name accepts, so legacy code agrees with modern bees about flowers; a mod's own type becomes a modern flower
 * type through {@code LegacyForestryPlugin} (backed by this registry).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class FlowerProviders {
    private FlowerProviders() {}

    /** Legacy built-in flower type name -> modern Forestry flower type id. */
    public static final Map<String, String> BUILTIN_TYPES = Map.of("flowersVanilla", "forestry:flower_type_vanilla", "flowersNether",
            "forestry:flower_type_nether", "flowersCacti", "forestry:flower_type_cacti", "flowersMushrooms", "forestry:flower_type_mushrooms", "flowersEnd",
            "forestry:flower_type_end", "flowersJungle", "forestry:flower_type_jungle", "flowersSnow", "forestry:flower_type_snow", "flowersWheat",
            "forestry:flower_type_wheat", "flowersGourd", "forestry:flower_type_gourd");

    /** A built-in Forestry 4.x flower provider (FlowerProvider): its type, description key, and growing through the registry. */
    public static final class Builtin extends IFlowerProviderBase {
        private final String type, description;

        public Builtin(String type, String description) {
            this.type = type;
            this.description = description;
        }

        @Override public String getFlowerType() { return type; }
        @Override public String getDescription() { return StatCollector.translateToLocal(description); }
        @Override public boolean isAcceptedPollinatable(World world, IPollinatable p) { return p != null && !p.getPlantType().isEmpty(); }
        @Override public ItemStack[] affectProducts(World w, IIndividual i, int x, int y, int z, ItemStack[] products) { return products; }
        @Override public Set getFlowers() { return registry().getAcceptableFlowers(type); }
        @Override public boolean growFlower(World w, IIndividual i, int x, int y, int z) { return registry().growFlower(type, w, i, x, y, z); }
    }

    static Registry registry() {
        return (Registry) FlowerManager.flowerRegistry;
    }

    /** A flower block (and meta, -1 for any) with its planting weight. */
    public static final class Flower extends IFlowerBase {
        final Block block;
        final int meta;
        double weight;
        final boolean plantable;

        Flower(Block block, int meta, double weight, boolean plantable) {
            this.block = block;
            this.meta = meta;
            this.weight = weight;
            this.plantable = plantable;
        }

        @Override public Block getBlock() { return block; }
        @Override public int getMeta() { return meta; }
        @Override public double getWeight() { return weight; }
        @Override public void setWeight(double w) { weight = w; }
        @Override public boolean isPlantable() { return plantable; }

        @Override
        public int compareTo(Object o) {
            return o instanceof IFlower f ? Double.compare(weight, f.getWeight()) : 0;
        }

        boolean matches(Block b, int m) {
            return block == b && (meta < 0 || meta == 32767 || meta == m);
        }
    }

    public static final class Registry extends IFlowerRegistryBase implements IFlowerGrowthHelper {
        private final Map<String, List<Flower>> accepted = new LinkedHashMap<>();
        private final Map<String, List<Flower>> plantable = new LinkedHashMap<>();
        private final Map<String, List<IFlowerAcceptableRule>> rules = new LinkedHashMap<>();
        private final Map<String, List<IFlowerGrowthRule>> growth = new LinkedHashMap<>();

        public Registry() {
            for (String t : BUILTIN_TYPES.keySet()) accepted.computeIfAbsent(t, k -> new ArrayList<>());
        }

        @Override
        public void registerGrowthRule(IFlowerGrowthRule rule, String[] types) {
            for (String t : types) growth.computeIfAbsent(t, k -> new ArrayList<>()).add(rule);
        }

        @Override
        public void registerAcceptableFlower(Block block, String[] types) {
            registerAcceptableFlower(block, -1, types);
        }

        @Override
        public void registerAcceptableFlower(Block block, int meta, String[] types) {
            if (block == null) return;
            for (String t : types) accepted.computeIfAbsent(t, k -> new ArrayList<>()).add(new Flower(block, meta, 0, false));
        }

        @Override
        public void registerAcceptableFlowerRule(IFlowerAcceptableRule rule, String[] types) {
            for (String t : types) rules.computeIfAbsent(t, k -> new ArrayList<>()).add(rule);
        }

        @Override
        public void registerPlantableFlower(Block block, int meta, double weight, String[] types) {
            if (block == null) return;
            for (String t : types) {
                plantable.computeIfAbsent(t, k -> new ArrayList<>()).add(new Flower(block, meta, weight, true));
                accepted.computeIfAbsent(t, k -> new ArrayList<>()).add(new Flower(block, meta, weight, true));
            }
        }

        /** Whether the legacy registrations (blocks, rules) accept the block at x,y,z for this type; the modern type is not asked. */
        public boolean isAcceptedLegacy(String type, World world, int x, int y, int z) {
            Block b = world.getBlock(x, y, z);
            int m = world.getBlockMetadata(x, y, z);
            for (Flower f : accepted.getOrDefault(type, List.of())) if (f.matches(b, m)) return true;
            for (IFlowerAcceptableRule r : rules.getOrDefault(type, List.of())) if (r.isAcceptableFlower(type, world, x, y, z)) return true;
            return false;
        }

        @Override
        public boolean isAcceptedFlower(String type, World world, int x, int y, int z) {
            if (type == null || world == null) return false;
            if (isAcceptedLegacy(type, world, x, y, z)) return true;
            String modern = BUILTIN_TYPES.get(type);
            return modern != null && ModernGenomes.modernFlowerAccepts(modern, world, x, y, z);
        }

        /**
         * The rules of the type in turn, as Forestry 4's: each with its newer method, or with the older one where that fails (a rule built before there was the
         * newer). A mod's own type grows by its rules only.
         */
        @Override
        public boolean growFlower(String type, World world, IIndividual individual, int x, int y, int z) {
            for (IFlowerGrowthRule r : growth.getOrDefault(type, List.of())) {
                boolean grown;
                try {
                    grown = r.growFlower((IFlowerGrowthHelper) this, type, world, x, y, z);
                } catch (RuntimeException | LinkageError e) {
                    grown = r.growFlower(this, type, world, individual, x, y, z);
                }
                if (grown) return true;
            }
            if (!BUILTIN_TYPES.containsKey(type)) return false;
            IFlower f = getRandomPlantableFlower(type, world.rand);
            if (f != null && world.isAirBlock(x, y, z) && f.getBlock().canBlockStay(world, x, y, z)) {
                return world.setBlock(x, y, z, f.getBlock(), Math.max(0, f.getMeta()), 3);
            }
            String modern = BUILTIN_TYPES.get(type);
            return modern != null && ModernGenomes.modernFlowerPlant(modern, world, x, y, z);
        }

        /** For the rules: one of the type's plantable flowers, by weight, whatever is there. */
        @Override
        public boolean plantRandomFlower(String type, World world, int x, int y, int z) {
            IFlower f = getRandomPlantableFlower(type, world.rand);
            return f != null && world.setBlock(x, y, z, f.getBlock(), Math.max(0, f.getMeta()), 2);
        }

        @Override
        public ChunkCoordinates getAcceptedFlowerCoordinates(IBeeHousing housing, IBee bee, String type) {
            if (housing == null || bee == null) return null;
            ChunkCoordinates c = housing.getCoordinates();
            int[] t = bee.getGenome().getTerritory();
            World w = housing.getWorld();
            for (int dx = -t[0] / 2; dx <= t[0] / 2; dx++)
                for (int dy = -t[1] / 2; dy <= t[1] / 2; dy++)
                    for (int dz = -t[2] / 2; dz <= t[2] / 2; dz++) {
                        if (isAcceptedFlower(type, w, c.posX + dx, c.posY + dy, c.posZ + dz)) return new ChunkCoordinates(c.posX + dx, c.posY + dy, c.posZ + dz);
                    }
            return null;
        }

        @Override
        public IFlower getRandomPlantableFlower(String type, Random rand) {
            List<Flower> list = plantable.getOrDefault(type, List.of());
            double total = 0;
            for (Flower f : list) total += f.weight;
            if (total <= 0) return null;
            double r = rand.nextDouble() * total;
            for (Flower f : list) {
                r -= f.weight;
                if (r <= 0) return f;
            }
            return list.get(list.size() - 1);
        }

        @Override
        public Collection getFlowerTypes() {
            Set<String> all = new HashSet<>(accepted.keySet());
            all.addAll(rules.keySet());
            all.addAll(plantable.keySet());
            all.addAll(growth.keySet());
            return all;
        }

        @Override
        public Set getAcceptableFlowers(String type) {
            return new HashSet<>(accepted.getOrDefault(type, List.of()));
        }

        /** Every flower type a legacy mod defined (not built in): these become modern flower types. */
        public Collection<String> customTypes() {
            List<String> out = new ArrayList<>();
            for (Object t : getFlowerTypes()) if (!BUILTIN_TYPES.containsKey(t)) out.add((String) t);
            return out;
        }
    }
}
