package org.kylebeep.legacyconnector.compat.forestry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.DoubleSupplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.forestry.api.apiculture.IHiveDrop;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveDescription;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveGen;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveGenHelper;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveRegistry;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen;

/**
 * Wild hives of legacy mods: Forestry 4's {@code HiveManager.hiveRegistry} and {@code genHelper}. A registered hive generates as Forestry 4's decorator
 * made it, on the populate event of a new chunk, with its own chance. It is not put into Forestry CE's list of hives: there the chance of every hive grows
 * with the length of the list, so each mod's hive would make CE's own more common. CE generates its own hives; drops a mod adds to one of them
 * ({@code addDrops("Forestry:forest", ...)}) are in {@link HiveDrops}.
 */
public final class Hives {
    private Hives() {}

    /** The hives Forestry 4 registered itself. */
    private static final List<String> FORESTRYS = List.of(IHiveRegistry.forest, IHiveRegistry.meadows, IHiveRegistry.desert, IHiveRegistry.jungle, IHiveRegistry.end,
            IHiveRegistry.snow, IHiveRegistry.swamp);

    public static final class Registry implements IHiveRegistry {
        private final Map<String, List<IHiveDrop>> drops = new ConcurrentHashMap<>();
        /** The hives of mods; chunks generate on other threads. */
        private final List<IHiveDescription> generated = new CopyOnWriteArrayList<>();
        private final DoubleSupplier amount;
        private Decorator decorator;

        /** {@code amount}: what the chance of every hive is multiplied with, Forestry's setting. */
        public Registry(DoubleSupplier amount) {
            this.amount = amount;
            for (String name : FORESTRYS) drops.put(name, new CopyOnWriteArrayList<>());
        }

        @Override
        public synchronized void registerHive(String name, IHiveDescription hive) {
            if (drops.containsKey(name)) throw new IllegalArgumentException("Hive already exists with name: " + name);
            if (hive == null) throw new IllegalArgumentException("Tried to create hive with null hive description");
            drops.put(name, new CopyOnWriteArrayList<>());
            generated.add(hive);
            if (decorator == null) MinecraftForge.EVENT_BUS.register(decorator = new Decorator(this));
        }

        @Override
        public void addDrops(String name, IHiveDrop[] more) {
            addDrops(name, Arrays.asList(more));
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void addDrops(String name, List more) {
            List<IHiveDrop> known = drops.get(name);
            if (known == null) throw new IllegalArgumentException("No hive registered with name: " + name);
            known.addAll(more);
        }

        /** What mods added to this hive. */
        List<IHiveDrop> drops(String name) {
            return drops.getOrDefault(name, List.of());
        }

        /** Takes the hives out of world generation (tests). */
        synchronized void close() {
            if (decorator != null) MinecraftForge.EVENT_BUS.unregister(decorator);
            decorator = null;
        }
    }

    /** Forestry 4's {@code HiveDecorator}. */
    public static final class Decorator {
        /** The name under which a mod could refuse the hives of a chunk. */
        private static final PopulateChunkEvent.Populate.EventType KIND =
                EnumHelper.addEnum(PopulateChunkEvent.Populate.EventType.class, "FORESTRY_HIVES", new Class<?>[0], new Object[0]);

        private final Registry registry;

        Decorator(Registry registry) {
            this.registry = registry;
        }

        @SubscribeEvent
        public void populate(PopulateChunkEvent.Post event) {
            double amount = registry.amount.getAsDouble();
            if (amount <= 0 || !TerrainGen.populate(event.chunkProvider, event.world, event.rand, event.chunkX, event.chunkZ, event.hasVillageGenerated, KIND)) return;
            List<IHiveDescription> hives = new ArrayList<>(registry.generated);
            Collections.shuffle(hives, event.rand);
            for (IHiveDescription hive : hives) if (generate(event.world, event.rand, event.chunkX << 4, event.chunkZ << 4, hive, amount)) return; // one a chunk
        }

        private static boolean generate(World world, Random rand, int x, int z, IHiveDescription hive, double amount) {
            if (hive.getGenChance() * amount < rand.nextFloat() * 100.0F) return false;
            var biome = world.getBiomeGenForCoords(x, z);
            if (!hive.isGoodBiome(biome) || !hive.isGoodHumidity(EnumHumidity.getFromValue(biome.rainfall))) return false;
            for (int tries = 0; tries < 4; tries++) if (place(world, x + rand.nextInt(16), z + rand.nextInt(16), hive)) return true;
            return false;
        }

        private static boolean place(World world, int x, int z, IHiveDescription hive) {
            IHiveGen gen = hive.getHiveGen();
            int y = gen.getYForHive(world, x, z);
            if (y < 0 || !gen.canReplace(world, x, y, z)) return false;
            var biome = world.getBiomeGenForCoords(x, z);
            if (!hive.isGoodTemperature(EnumTemperature.getFromValue(biome.getFloatTemperature(x, y, z))) || !gen.isValidLocation(world, x, y, z)) return false;
            Block block = hive.getBlock();
            if (!world.setBlock(x, y, z, block, hive.getMeta(), 2) || !Block.isEqualTo(block, world.getBlock(x, y, z))) return false;
            block.onBlockAdded(world, x, y, z);
            world.markBlockForUpdate(x, y, z);
            hive.postGen(world, x, y, z);
            return true;
        }
    }

    public static final class GenHelper implements IHiveGenHelper {
        private static final IHiveGen TREE = new Tree();

        @Override
        public IHiveGen ground(Block[] blocks) {
            return new Ground(blocks);
        }

        @Override
        public IHiveGen tree() {
            return TREE;
        }
    }

    private abstract static class Gen implements IHiveGen {
        @Override
        public boolean canReplace(World world, int x, int y, int z) {
            Material there = world.getBlock(x, y, z).getMaterial();
            return there.isReplaceable() && !there.isLiquid() || there == Material.air || there == Material.plants;
        }

        static boolean leaves(World world, int x, int y, int z) {
            return world.getBlock(x, y, z).isLeaves(world, x, y, z);
        }
    }

    /** On top of a block of the same material as one of these. */
    private static final class Ground extends Gen {
        private final Set<Material> materials = new HashSet<>();

        Ground(Block[] blocks) {
            for (Block block : blocks) materials.add(block.getMaterial());
        }

        @Override
        public boolean isValidLocation(World world, int x, int y, int z) {
            return materials.contains(world.getBlock(x, y - 1, z).getMaterial());
        }

        @Override
        public int getYForHive(World world, int x, int z) {
            int y = world.getHeightValue(x, z);
            while (y >= 0 && (leaves(world, x, y - 1, z) || canReplace(world, x, y - 1, z))) y--;
            return y;
        }
    }

    /** Hanging under the leaves of a tree. */
    private static final class Tree extends Gen {
        @Override
        public boolean isValidLocation(World world, int x, int y, int z) {
            return leaves(world, x, y + 1, z) && canReplace(world, x, y - 1, z);
        }

        @Override
        public int getYForHive(World world, int x, int z) {
            int y = world.getHeightValue(x, z) - 1;
            if (!leaves(world, x, y, z)) return -1;
            do y--; while (leaves(world, x, y, z));
            return y;
        }
    }
}
