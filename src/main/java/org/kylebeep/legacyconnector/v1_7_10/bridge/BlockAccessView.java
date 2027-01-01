package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;

/**
 * Read-only legacy view over a modern {@link BlockGetter} (render regions, collision lookups). Falls back to the
 * full {@link World} view when the getter is a level.
 */
public final class BlockAccessView implements IBlockAccess {
    /** A view of another class that reads through one of these. */
    public interface Over {
        IBlockAccess mcc$view();
    }

    /** The view behind {@code access}, or {@code access} itself. */
    static IBlockAccess behind(IBlockAccess access) {
        return access instanceof Over over ? over.mcc$view() : access;
    }

    private final BlockGetter getter;
    /** Added to every x / z the legacy code passes in (see {@link #shifted}); 0 normally. */
    private final int dx, dz;

    private BlockAccessView(BlockGetter getter) {
        this(getter, 0, 0);
    }

    private BlockAccessView(BlockGetter getter, int dx, int dz) {
        this.getter = getter;
        this.dx = dx;
        this.dz = dz;
    }

    public static IBlockAccess of(BlockGetter getter) {
        return getter instanceof LevelAccessor level ? World.mcc$wrap(level) : new BlockAccessView(getter);
    }

    /**
     * A view over a render region whose legacy coordinates are the real ones minus (dx, dz): block renderers run near the
     * origin and read the blocks around the real position. Legacy renderers do their position math in float (vanilla's
     * {@code (float) x + 0.375F}, ChromatiCraft's {@code Tessellator.addTranslation((float) x, ...)}), which at a Sable /
     * Create Aeronautics plot (~20 million blocks out, where a float steps by 2) moves and flattens their geometry.
     * Null for a level (the full World view, which legacy code may cast, is not shifted).
     */
    public static BlockAccessView shifted(BlockGetter getter, int dx, int dz) {
        return getter instanceof LevelAccessor ? null : new BlockAccessView(getter, dx, dz);
    }

    private BlockPos at(int x, int y, int z) {
        return new BlockPos(x + dx, y, z + dz);
    }

    public static int tint(BlockGetter getter, int x, int y, int z, int kind) {
        if (!(getter instanceof net.minecraft.world.level.BlockAndTintGetter tinted)) return 0xFFFFFF;
        var resolver = resolver(kind, net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT);
        return tinted.getBlockTint(new BlockPos(x, y, z), resolver) & 0xFFFFFF;
    }

    /** The client's level keeps a colour cache for each of the game's own resolvers and fails for any other, so the client asks with those; both give the same colours. */
    static net.minecraft.world.level.ColorResolver resolver(int kind, boolean client) {
        if (client) return ClientAccess.resolver(kind);
        return kind == 0 ? net.minecraft.world.level.biome.Biome::getGrassColor : (biome, x, z) -> biome.getFoliageColor();
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase getBiomeGenForCoords(int x, int z) {
        net.minecraft.world.level.LevelReader reader = getter instanceof net.minecraft.world.level.LevelReader r ? r : ClientAccess.level();
        if (reader == null) return legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        try {
            // 1.7.10 biomes are per column: read the column's biome at its surface like World.getBiomeGenForCoords does (a mod's biome
            // lives at the surface, while sea level is inside terrain or a cave biome there: Thaumcraft's Tainted Land soil turned green)
            int bx = x + dx, bz = z + dz;
            int by = reader.hasChunk(bx >> 4, bz >> 4) ? reader.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, bx, bz) : reader.getSeaLevel();
            var key = reader.getNoiseBiome(bx >> 2, by >> 2, bz >> 2).unwrapKey().map(k -> k.location()).orElse(null);
            var legacy = LegacyEntitySpawns.legacyBiome(key);
            return legacy != null ? legacy : legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        } catch (RuntimeException e) {
            return legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        }
    }

    /** Isolated so the dedicated server never loads client classes. */
    private static final class ClientAccess {
        static net.minecraft.world.level.ColorResolver resolver(int kind) {
            return kind == 0 ? net.minecraft.client.renderer.BiomeColors.GRASS_COLOR_RESOLVER : net.minecraft.client.renderer.BiomeColors.FOLIAGE_COLOR_RESOLVER;
        }

        static net.minecraft.world.level.LevelReader level() {
            return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && net.minecraft.client.Minecraft.getInstance() != null
                    ? net.minecraft.client.Minecraft.getInstance().level : null;
        }
    }

    @Override
    public int mcc$blockTint(int x, int y, int z, int kind) {
        return tint(getter, x + dx, y, z + dz, kind);
    }

    @Override
    public Block getBlock(int x, int y, int z) {
        return BlockBridge.legacyBlock(getter.getBlockState(at(x, y, z)));
    }

    @Override
    public TileEntity getTileEntity(int x, int y, int z) {
        BlockPos pos = at(x, y, z);
        // shape queries during generation: a region warns for each block whose block entity is not created yet
        var be = getter instanceof net.minecraft.world.level.LevelAccessor level ? TileEntityBridge.blockEntityAt(level, pos) : getter.getBlockEntity(pos);
        if (be == null) {
            var holder = TileEntityBridge.renderViewOfHolder(getter.getBlockState(pos));
            if (holder != null) return holder;
        }
        if (be == null && !(getter instanceof net.minecraft.world.level.LevelAccessor)) return detached(pos);
        if (be instanceof LegacyBlockEntity l) return l.legacy();
        // a vanilla or another NeoForge mod's block entity (chest, barrel, hopper, machine): the same legacy view the world gives, so a renderer
        // that asks "is the neighbour an IInventory" (RedPower's tubes draw an arm for each) sees it as the server side does
        return be == null ? null : TileEntityBridge.renderViewOf(be, pos);
    }

    /** Detached tile entities handed to block renderers, by position and state (bounded: cleared when it grows). */
    private static final java.util.Map<BlockPos, java.util.Map.Entry<net.minecraft.world.level.block.state.BlockState, TileEntity>> DETACHED =
            new java.util.concurrent.ConcurrentHashMap<>();

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(DETACHED::clear);
        // and a change of dimension, which is no logout: the tile entities hold the client world they were made in
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            if (level.isClientSide()) DETACHED.clear();
        });
    }

    /**
     * 1.7.10's World.getTileEntity made the tile entity of a block that should have one and had none (Chunk.getTileEntity created it), so
     * a block renderer never saw null there. A render region (vanilla's or Sodium's snapshot) cannot create one: a block placed without
     * its tile entity (a generation write that lost it) answered null, and Mariculture's oyster renderer failed on it. The renderer gets a
     * fresh tile entity of the block, never added to the world, as 1.7.10 would have created it at that moment.
     */
    private TileEntity detached(BlockPos pos) {
        var state = getter.getBlockState(pos);
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost host) || !state.hasBlockEntity()) return null;
        BlockPos key = pos.immutable();
        LevelAccessor level = org.kylebeep.legacyconnector.core.LightViews.ownLevel(getter);
        if (level == null && ClientAccess.level() instanceof LevelAccessor client) level = client;
        var world = level == null ? null : World.mcc$wrap(level);
        var known = DETACHED.get(key);
        if (known != null && known.getKey() == state && known.getValue().worldObj == world) return known.getValue();
        TileEntity te = detached(host, key, state, world);
        if (te == null) return null;
        if (DETACHED.size() > 512) DETACHED.clear();
        DETACHED.put(key, java.util.Map.entry(state, te));
        return te;
    }

    /** A tile entity of the block made in {@code world}, which its new holder does not know: without it the holder makes none. */
    public static TileEntity detached(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyEntityHost host, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, World world) {
        TileEntity te;
        try {
            if (!(host.newBlockEntity(pos, state) instanceof LegacyBlockEntity l)) return null;
            l.mcc$viewOnly = true;
            te = l.legacy(world);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        if (te != null && te.worldObj == null) te.worldObj = world;
        return te;
    }

    /**
     * The world's packed light at a position, as 1.7.10 gave it to block renderers: sky and block light of the cell (0 inside an opaque
     * block), the block light raised to {@code min}. A render region (vanilla's or Sodium's) holds the light engine's values; the view
     * used to answer full sky light and no block light everywhere, so a renderer's {@code max(world, 160)} glow (Thaumcraft's infused
     * stone overlays) came out as plain sky light and never glowed in the dark. Getters without light keep that answer.
     */
    @Override
    public int getLightBrightnessForSkyBlocks(int x, int y, int z, int min) {
        if (!(getter instanceof net.minecraft.world.level.BlockAndTintGetter lit)) return 15 << 20 | Math.max(min, 0) << 4;
        int sky, block;
        try {
            BlockPos p = at(x, y, z);
            sky = lit.getBrightness(net.minecraft.world.level.LightLayer.SKY, p);
            block = lit.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p);
        } catch (RuntimeException e) {
            return 15 << 20 | Math.max(min, 0) << 4;
        }
        int packed = sky << 20 | Math.max(min, block) << 4;
        if (block > min) noteWorldLight(packed);
        // the view stands for 1.7.10's render cache (ChunkCache) here: the last thing of its method is a coremod place; light a hook raises is a glow
        return CoremodSitesBlockRender.LIGHT_MIXED.listed() ? CoremodSitesBlockRender.light(this, x, y, z, packed) : packed;
    }

    /**
     * Whether {@code light} is no more than the world gives at that place: its sky and block light, or what the block there gives off itself. A
     * block that answers a brighter one, or a coremod hook that raised it, glows.
     */
    public static boolean mcc$isLightOf(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int light) {
        Block there = world.getBlock(x, y, z);
        int own = there.getLightValue(world, x, y, z), packed;
        if (world instanceof BlockAccessView view && view.getter instanceof net.minecraft.world.level.BlockAndTintGetter lit) {
            BlockPos p = view.at(x, y, z);
            try {
                packed = lit.getBrightness(net.minecraft.world.level.LightLayer.SKY, p) << 20 | Math.max(own, lit.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p)) << 4;
            } catch (RuntimeException e) {
                return true; // no light to be had there: getLightBrightnessForSkyBlocks made one up
            }
        } else {
            packed = world.getLightBrightnessForSkyBlocks(x, y, z, own);
        }
        // a slab in the dark has the light of what is below it (Block.getMixedBrightnessForBlock)
        if (packed == 0 && there instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab) return light == 0 || mcc$isLightOf(world, x, y - 1, z, light);
        return light == packed;
    }

    /**
     * Brightness values this thread got from the world's light (not from a block's own emission) since {@link #mcc$clearWorldLights}: a
     * block renderer that passes one of them to {@code Tessellator.setBrightness} lights its faces as the world does, which the modern
     * pipeline does itself (with smooth lighting); only brightness a renderer raised above the world's is a glow to bake into its quads.
     */
    private static final ThreadLocal<int[]> WORLD_LIGHTS = ThreadLocal.withInitial(() -> new int[17]);

    private static void noteWorldLight(int packed) {
        int[] seen = WORLD_LIGHTS.get();
        int n = seen[0];
        for (int i = 1; i <= Math.min(n, 16); i++) if (seen[i] == packed) return;
        seen[1 + n % 16] = packed;
        seen[0] = n + 1;
    }

    public static void mcc$clearWorldLights() {
        WORLD_LIGHTS.get()[0] = 0;
    }

    /** Whether {@code packed} is a world light value this thread was given since the last {@link #mcc$clearWorldLights}. */
    public static boolean mcc$isWorldLight(int packed) {
        int[] seen = WORLD_LIGHTS.get();
        for (int i = 1; i <= Math.min(seen[0], 16); i++) if (seen[i] == packed) return true;
        return false;
    }

    @Override
    public int getBlockMetadata(int x, int y, int z) {
        return BlockBridge.legacyMeta(getter.getBlockState(at(x, y, z)));
    }

    @Override
    public int mcc$weakSignal(int x, int y, int z, int side) {
        BlockPos p = at(x, y, z);
        return getter.getBlockState(p).getSignal(getter, p, net.minecraft.core.Direction.from3DDataValue(side));
    }

    @Override
    public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
        BlockPos p = at(x, y, z);
        return getter.getBlockState(p).getDirectSignal(getter, p, net.minecraft.core.Direction.from3DDataValue(side));
    }

    @Override
    public boolean isAirBlock(int x, int y, int z) {
        var state = getter.getBlockState(at(x, y, z));
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter)) return state.isAir();
        return getBlock(x, y, z).isAir(this, x, y, z); // a mod's block says itself whether it is air
    }

    @Override
    public int getHeight() {
        return 256;
    }

    /** Whether the block here is a normal cube, and whether it fills its cell: for {@link AccessWorld}. */
    boolean normalCube(int x, int y, int z) {
        BlockPos p = at(x, y, z);
        return org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.normalCube(getter, p, getter.getBlockState(p));
    }

    boolean fullCube(int x, int y, int z) {
        BlockPos p = at(x, y, z);
        return getter.getBlockState(p).isCollisionShapeFullBlock(getter, p);
    }

    /** The getter's build range (render regions span the level's, -64..320 in the overworld), for {@link BuildHeight}. */
    int buildBottom() {
        return getter.getMinBuildHeight();
    }

    int buildTop() {
        return getter.getMaxBuildHeight();
    }

    @Override
    public boolean extendedLevelsInChunkCache() {
        return false;
    }

    @Override
    public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean defaultValue) {
        BlockPos p = at(x, y, z);
        Boolean game = Block.mcc$gameSideSolid(getBlock(x, y, z), this, x, y, z, side);
        if (game != null) return game;
        var d = side.mcc$modern();
        return d == null ? defaultValue : org.kylebeep.legacyconnector.core.SolidFaces.isSideSolid(getter.getBlockState(p), getter, p, d);
    }
}
