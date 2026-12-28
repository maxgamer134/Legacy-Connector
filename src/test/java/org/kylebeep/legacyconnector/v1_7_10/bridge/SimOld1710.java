package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.ChunkProviderEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.kylebeep.legacyconnector.core.worldgen.OwnSurface;
import org.kylebeep.legacyconnector.core.worldgen.SimMods;
import org.kylebeep.legacyconnector.core.worldgen.WorldSim;

/** The 1.7.10 mods' side of the world simulator: {@code ReplaceBiomeBlocks} handlers and {@code genTerrainBlocks} through the calls the game makes. */
public final class SimOld1710 implements WorldSim.Old {
    private final SimMods mods;
    private final List<String> biomes;
    private final Map<String, BiomeGenBase> made = new HashMap<>();
    private BiomeGenBase biome;
    private boolean pass;

    public SimOld1710(List<Path> jars) throws Exception {
        mods = new SimMods(jars);
        // a mod asks how far the game has loaded: a world is only made when it has
        legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.mcc$setState(legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState.AVAILABLE);
        mods.setup(jars.get(0).toAbsolutePath().getParent(), new legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLPreInitializationEvent(
                (legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer) null));
        biomes = mods.below("legacyconnector/v1_7_10/net/minecraft/world/biome/BiomeGenBase");
        MinecraftForge.EVENT_BUS.register(this);
    }

    private record Bound(Method method, Object on) {}

    private List<Bound> handlers;

    /** Only the handlers of this event: the mods' other handlers of the same objects are for a running game. */
    @SubscribeEvent
    public void surface(ChunkProviderEvent.ReplaceBiomeBlocks e) throws Throwable {
        for (var h : handlers) {
            try {
                h.method.invoke(h.on, e);
            } catch (InvocationTargetException x) {
                throw x.getCause();
            }
        }
    }

    private void bind() {
        handlers = new ArrayList<>();
        for (var h : mods.handlers("L" + ChunkProviderEvent.ReplaceBiomeBlocks.class.getName().replace('.', '/') + ";")) {
            try {
                var type = Class.forName(h.owner(), true, mods.loader);
                var method = type.getDeclaredMethod(h.method(), ChunkProviderEvent.ReplaceBiomeBlocks.class);
                method.setAccessible(true);
                handlers.add(new Bound(method, h.isStatic() ? null : mods.make(type, 0)));
                System.out.println("SIM   handler " + h.owner() + "." + h.method());
            } catch (Throwable e) {
                System.out.println("SIM   handler " + h.owner() + "." + h.method() + " cannot be made: " + SimMods.root(e));
            }
        }
    }

    @Override
    public List<String> biomes() {
        return biomes;
    }

    @Override
    public boolean use(String name, WorldSim.Area area) {
        try {
            biome = made.get(name);
            if (biome == null) {
                biome = (BiomeGenBase) mods.make(Class.forName(name, true, mods.loader), 180 + made.size());
                made.put(name, biome);
                mods.keep(biome);
            }
            pass = LegacyBiomes.hasOwnSurface(biome);
            if (handlers == null) bind();
            return true;
        } catch (Throwable e) {
            System.out.println("SIM   " + name + " cannot be made: " + SimMods.root(e));
            return false;
        }
    }

    /** The world the mods ask: its seed and its biomes; there are no blocks to read yet. */
    private World world(WorldSim.Area area) {
        var level = (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0
                        : method.getReturnType() == long.class ? (Object) 0L : null);
        return world(area, level);
    }

    private World world(WorldSim.Area area, LevelAccessor level) {
        return new World(level) {
            private final WorldChunkManager manager = new WorldChunkManager.WorldView(this);

            @Override
            public long getSeed() {
                return area.seed;
            }

            @Override
            public WorldChunkManager getWorldChunkManager() {
                return manager;
            }

            @Override
            public BiomeGenBase getBiomeGenForCoords(int x, int z) {
                return getBiomeGenForCoordsBody(x, z);
            }

            @Override
            public BiomeGenBase getBiomeGenForCoordsBody(int x, int z) {
                if (area.mine(x, z)) return biome;
                var there = LegacyEntitySpawns.legacyBiome(area.vanilla(x, z).unwrapKey().orElseThrow().identifier());
                return there != null ? there : BiomeGenBase.plains;
            }
        };
    }

    private java.util.Map<String, Object> generators;
    private Method seeding;

    @Override
    public List<String> generate(LevelAccessor land, int chunkX, int chunkZ, WorldSim.Area area, String which) {
        if (generators == null) generators = mods.implementing("legacyconnector/v1_7_10/cpw/mods/fml/common/IWorldGenerator", which);
        for (var g : new ArrayList<>(generators.entrySet())) {
            try {
                if (seeding == null) {
                    seeding = WorldGenBridge.class.getDeclaredMethod("chunkSeed", long.class, int.class, int.class);
                    seeding.setAccessible(true);
                }
                var random = new java.util.Random((long) seeding.invoke(null, area.seed, chunkX, chunkZ));
                ((legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator) g.getValue()).generate(random, chunkX, chunkZ, world(area, land), null, null);
            } catch (Throwable e) {
                System.out.println("SIM   " + g.getKey() + " failed at " + chunkX + " " + chunkZ + ": " + SimMods.root(e));
                e.printStackTrace(System.out);
                generators.remove(g.getKey());
            }
        }
        return List.copyOf(generators.keySet());
    }

    @Override
    public boolean before(ProtoChunk chunk, WorldSim.Area area) {
        return TerrainEvents1710.postSurface(world(area), chunk, chunk.getPos().x, chunk.getPos().z, 256);
    }

    @Override
    public void after(ProtoChunk chunk, WorldSim.Area area) {
        if (!pass) return;
        var pos = new BlockPos.MutableBlockPos();
        LegacyBiomes.ownSurface(biome, world(area), area.seed, chunk.getPos().x, chunk.getPos().z, new OwnSurface.Ground() {
            @Override
            public int surface(int x, int z) {
                return chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15) + 1;
            }

            @Override
            public int floor(int x, int z) {
                return Math.min(surface(x, z), chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15) + 1);
            }

            @Override
            public boolean mine(int x, int z) {
                return area.mine(x, z);
            }

            @Override
            public BlockState get(int x, int y, int z) {
                return chunk.getBlockState(pos.set(x, y, z));
            }

            @Override
            public void set(int x, int y, int z, BlockState state) {
                chunk.setBlockState(pos.set(x, y, z), state, false ? 64 : 0);
            }
        });
    }
}
