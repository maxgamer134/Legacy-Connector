package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.ChunkGeneratorEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.kylebeep.legacyconnector.core.worldgen.OwnSurface;
import org.kylebeep.legacyconnector.core.worldgen.SimMods;
import org.kylebeep.legacyconnector.core.worldgen.WorldSim;

/** The 1.12.2 mods' side of the world simulator: {@code ReplaceBiomeBlocks} handlers and {@code genTerrainBlocks} through the calls the game makes. */
public final class SimOld1122 implements WorldSim.Old {
    private final SimMods mods;
    private final List<String> biomes;
    private final Map<String, Biome> made = new HashMap<>();
    private Biome biome;
    private boolean pass;

    public SimOld1122(List<Path> jars) throws Exception {
        mods = new SimMods(jars);
        mods.setup(jars.get(0).toAbsolutePath().getParent(), "");
        biomes = mods.below("legacyconnector/v1_12_2/net/minecraft/world/biome/Biome");
        MinecraftForge.EVENT_BUS.register(this);
    }

    private record Bound(Method method, Object on) {}

    private List<Bound> handlers;

    /** Only the handlers of this event: the mods' other handlers of the same objects are for a running game. */
    @SubscribeEvent
    public void surface(ChunkGeneratorEvent.ReplaceBiomeBlocks e) throws Throwable {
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
        for (var h : mods.handlers("L" + ChunkGeneratorEvent.ReplaceBiomeBlocks.class.getName().replace('.', '/') + ";")) {
            try {
                var type = Class.forName(h.owner(), true, mods.loader);
                var method = type.getDeclaredMethod(h.method(), ChunkGeneratorEvent.ReplaceBiomeBlocks.class);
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
                biome = (Biome) mods.make(Class.forName(name, true, mods.loader), 180 + made.size());
                made.put(name, biome);
                mods.keep(biome);
            }
            pass = LegacyBiomes1122.hasOwnSurface(biome);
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
        return new World(level) {
            @Override
            public long getSeed() {
                return area.seed;
            }

            @Override
            public Biome getBiome(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
                return getBiomeForCoordsBody(pos);
            }

            @Override
            public Biome getBiomeForCoordsBody(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
                if (area.mine(pos.getX(), pos.getZ())) return biome;
                var there = BiomeBridge1122.legacy(area.vanilla(pos.getX(), pos.getZ()).unwrapKey().orElseThrow().identifier());
                return there != null ? there : legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS;
            }
        };
    }

    @Override
    public boolean before(ProtoChunk chunk, WorldSim.Area area) {
        return TerrainEvents1122.postSurface(world(area), chunk, chunk.getPos().x, chunk.getPos().z, null);
    }

    @Override
    public void after(ProtoChunk chunk, WorldSim.Area area) {
        if (!pass) return;
        var pos = new BlockPos.MutableBlockPos();
        LegacyBiomes1122.ownSurface(biome, world(area), area.seed, chunk.getPos().x, chunk.getPos().z, new OwnSurface.Ground() {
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
