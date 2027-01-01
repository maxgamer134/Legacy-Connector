package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * 1.7.10 coremod places of block rendering ({@link CoremodSites} holds the catalog's first part): the render type of the vanilla cauldron and
 * trapdoor, the grass block's world icon, the water colour, the liquid's side check and icons in {@code RenderBlocks.renderBlockLiquid}, the
 * standard block of {@code RenderBlocks.renderBlockByRenderType}, and the packed light of 1.7.10's render cache ({@code ChunkCache}). Every place is
 * keyed by the 1.7.10 method; no mod is known here.
 *
 * <p>Where the place is in the shim (the legacy block classes, {@code RenderBlocks}, {@code ChunkCache}) or in the layer's stand-in for 1.7.10's
 * render cache ({@link BlockAccessView}), the shim calls the helper here; the modern water tint is a {@code ClientBlockRender*HookMixin}.
 *
 * <p>Threads: legacy hooks never run for the meshing of modern blocks. The helpers that sit inside 1.7.10's block rendering run only while a
 * legacy block renderer is captured (the layer's capture lock: one capture at a time, as 1.7.10's single chunk thread drew them; the hook is part of
 * the legacy call the renderer made) or on the render thread; elsewhere the game's own value stays. The modern water tint is asked by the section
 * meshers (vanilla's and Sodium's): it only reads a per-section cache, filled on the client thread with a time budget per frame; a section whose
 * colours a hook changed is meshed again once they are known.
 */
public final class CoremodSitesBlockRender {
    private CoremodSitesBlockRender() {}

    private static final Class<?> BLOCK = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
    private static final Class<?> ACCESS = legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class;
    private static final Class<?> ICON = legacyconnector.v1_7_10.net.minecraft.util.IIcon.class;
    private static final Class<?> RENDER_BLOCKS = legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.class;

    private static final boolean CLIENT = net.neoforged.fml.loading.FMLEnvironment.dist != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient();

    /** BlockCauldron.getRenderType, its constant 24: the hook answers the render type. No values. */
    public static final Site CAULDRON_RENDER_TYPE = CoremodSites.site("cauldron render type", new Class<?>[0],
            "net/minecraft/block/BlockCauldron.func_149645_b()I#const:24").returns(int.class);

    /** BlockTrapDoor.getRenderType, its constant 0: the hook answers the render type. Values: the block. */
    public static final Site TRAPDOOR_RENDER_TYPE = CoremodSites.site("trapdoor render type", new Class<?>[] {BLOCK},
            "net/minecraft/block/BlockTrapDoor.func_149645_b()I#const:0").returns(int.class);

    /** BlockGrass.getIcon(IBlockAccess, x, y, z, side), last thing: the hook answers the icon. Values: icon, block, world, x, y, z, side. */
    public static final Site GRASS_ICON = CoremodSites.site("grass world icon", new Class<?>[] {ICON, BLOCK, ACCESS, int.class, int.class, int.class, int.class},
            "net/minecraft/block/BlockGrass.func_149673_e(Lnet/minecraft/world/IBlockAccess;IIII)Lnet/minecraft/util/IIcon;#tail").returns(ICON);

    /**
     * RenderBlocks.renderStandardBlockWithColorMultiplier / WithAmbientOcclusion / WithAmbientOcclusionPartial, their {@code BlockGrass.getIconSideOverlay()}
     * calls (one per side face, @1-@4): the hook answers the tinted overlay drawn over a grass side. The shim draws all three through its standard block
     * renderer, so one place stands for them. Values: block, world, x, y, z.
     */
    public static final Site GRASS_SIDE = CoremodSites.site("grass side overlay icon", new Class<?>[] {BLOCK, ACCESS, int.class, int.class, int.class},
            "net/minecraft/client/renderer/RenderBlocks.func_147808_b(Lnet/minecraft/block/Block;IIIFFF)Z#replace:func_149990_e()Lnet/minecraft/util/IIcon;",
            "net/minecraft/client/renderer/RenderBlocks.func_147751_a(Lnet/minecraft/block/Block;IIIFFF)Z#replace:func_149990_e()Lnet/minecraft/util/IIcon;",
            "net/minecraft/client/renderer/RenderBlocks.func_147736_d(Lnet/minecraft/block/Block;IIIFFF)Z#replace:func_149990_e()Lnet/minecraft/util/IIcon;").returns(ICON);

    /** {@link #GRASS_SIDE}: the overlay icon after the hooks, or {@code overlay} (null answers keep it). */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon grassSideOverlay(legacyconnector.v1_7_10.net.minecraft.util.IIcon overlay,
            legacyconnector.v1_7_10.net.minecraft.block.Block block, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
        if (!GRASS_SIDE.listed() || !legacyRenderThread() || !GRASS_SIDE.active()) return overlay;
        Object[] a = GRASS_SIDE.answer(block, world, x, y, z);
        return a != null && a[0] instanceof legacyconnector.v1_7_10.net.minecraft.util.IIcon i ? i : overlay;
    }

    /** BlockLiquid.colorMultiplier, its biome look-up: the hook answers the water colour multiplier. Values: world, x, y, z. */
    public static final Site WATER_COLOR = CoremodSites.site("water colour", new Class<?>[] {ACCESS, int.class, int.class, int.class},
            "net/minecraft/block/BlockLiquid.func_149720_d(Lnet/minecraft/world/IBlockAccess;III)I#replace:func_72807_a(II)Lnet/minecraft/world/biome/BiomeGenBase;")
            .returns(int.class);

    /** BlockLiquid.shouldSideBeRendered, its call of Block.shouldSideBeRendered: the hook answers. Values: world, x, y, z (the neighbour), side, liquid block. */
    public static final Site LIQUID_SIDE = CoremodSites.site("liquid side shown", new Class<?>[] {ACCESS, int.class, int.class, int.class, int.class, BLOCK},
            "net/minecraft/block/BlockLiquid.func_149646_a(Lnet/minecraft/world/IBlockAccess;IIII)Z#replace:func_149646_a(Lnet/minecraft/world/IBlockAccess;IIII)Z")
            .returns(boolean.class);

    /**
     * RenderBlocks.renderBlockLiquid, its three getBlockIconFromSideAndMetadata calls (top, flowing top, sides): the hook answers the icon. Values:
     * renderer, block, side, metadata, x, y, z.
     */
    public static final Site LIQUID_ICON = CoremodSites.site("liquid icon", new Class<?>[] {RENDER_BLOCKS, BLOCK, int.class, int.class, int.class, int.class, int.class},
            "net/minecraft/client/renderer/RenderBlocks.func_147721_p(Lnet/minecraft/block/Block;III)Z#replace:func_147787_a(Lnet/minecraft/block/Block;II)Lnet/minecraft/util/IIcon;")
            .returns(ICON);

    /** RenderBlocks.renderBlockByRenderType, its renderStandardBlock call (render type 0): the hook draws the block in its stead. Values: renderer, block, x, y, z. */
    public static final Site STANDARD_BLOCK = CoremodSites.site("standard block drawn", new Class<?>[] {RENDER_BLOCKS, BLOCK, int.class, int.class, int.class},
            "net/minecraft/client/renderer/RenderBlocks.func_147805_b(Lnet/minecraft/block/Block;III)Z#replace:func_147784_q(Lnet/minecraft/block/Block;III)Z")
            .returns(boolean.class);

    /**
     * RenderBlocks.renderBlockByRenderType, right after the block's bounds are set and before its render type is looked at: a mixin's handler may draw the
     * block itself, whatever its type, and ends the method. Values: renderer, block, x, y, z, the render type (the method's local {@code l}).
     */
    public static final Site BLOCK_DRAWN = CoremodSites.site("block drawn whatever its type",
            new Class<?>[] {RENDER_BLOCKS, BLOCK, int.class, int.class, int.class, int.class},
            "net/minecraft/client/renderer/RenderBlocks.func_147805_b(Lnet/minecraft/block/Block;III)Z#after:func_147775_a(Lnet/minecraft/block/Block;)V")
            .returns(Object[].class);

    /** {@link #BLOCK_DRAWN}: what a handler returned the method with (whether something was drawn), or null when none took the block. */
    public static Boolean drawnInstead(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer, legacyconnector.v1_7_10.net.minecraft.block.Block block,
            int x, int y, int z, int renderType) {
        if (!BLOCK_DRAWN.listed() || !legacyRenderThread() || !BLOCK_DRAWN.active()) return null;
        Object[] a = BLOCK_DRAWN.result(renderer, block, x, y, z, renderType);
        return a == null ? null : Boolean.TRUE.equals(a[0]);
    }

    /**
     * RenderBlocks.renderBlockByRenderType, the last thing at each of its returns: the hook may draw more at the block's place (covers, parts beside the block's own)
     * and says whether it did. Values: renderer, block, x, y, z, whether anything is drawn. The shim's dispatcher runs the hook itself; this place is for the blocks
     * the layer draws without it.
     */
    public static final Site BLOCK_DRAWN_LAST = CoremodSites.site("block drawn, last thing",
            new Class<?>[] {RENDER_BLOCKS, BLOCK, int.class, int.class, int.class, boolean.class},
            "net/minecraft/client/renderer/RenderBlocks.func_147805_b(Lnet/minecraft/block/Block;III)Z#every-return").returns(boolean.class).besideShim();

    /** {@link #BLOCK_DRAWN_LAST}: whether a hook may draw something at this block (not when each starts by leaving blocks of other classes alone). */
    public static boolean drawsLast(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        return BLOCK_DRAWN_LAST.listed() && BLOCK_DRAWN_LAST.active() && BLOCK_DRAWN_LAST.mayAct(block);
    }

    /** {@link #BLOCK_DRAWN_LAST}, for a block {@link #drawsLast} let through: whether anything is drawn now. Only while a legacy renderer is captured. */
    public static boolean drawnLast(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer, legacyconnector.v1_7_10.net.minecraft.block.Block block,
            int x, int y, int z, boolean drawn) {
        return Boolean.TRUE.equals(BLOCK_DRAWN_LAST.modify(5, renderer, block, x, y, z, drawn));
    }

    /** ChunkCache.getLightBrightnessForSkyBlocks, last thing: the hook answers the packed light. Values: light, world, x, y, z, sky light, block light. */
    public static final Site LIGHT_MIXED = CoremodSites.site("render cache light", new Class<?>[] {int.class, ACCESS, int.class, int.class, int.class, int.class, int.class},
            "net/minecraft/world/ChunkCache.func_72802_i(IIII)I#tail").returns(int.class);

    /** Registers the places (class initialisation). */
    public static void touch() {}

    /** Whether legacy code may run here: inside a captured legacy block renderer or on the render thread (never for modern meshing). */
    private static boolean legacyRenderThread() {
        return CLIENT && (org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.capturing() || com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread());
    }

    // ---- shim places

    /** {@link #CAULDRON_RENDER_TYPE} / {@link #TRAPDOOR_RENDER_TYPE}: the render type a hook answers, or {@code type}. */
    public static int renderType(Site site, legacyconnector.v1_7_10.net.minecraft.block.Block block, int type) {
        if (!CLIENT || !site.active()) return type;
        Object[] a = site.answer(block);
        return a != null && a[0] instanceof Integer t ? t : type;
    }

    /** {@link #GRASS_ICON}: the icon after the hooks (null answers keep it). */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon grassIcon(legacyconnector.v1_7_10.net.minecraft.util.IIcon icon,
            legacyconnector.v1_7_10.net.minecraft.block.Block block, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int side) {
        if (!legacyRenderThread() || !GRASS_ICON.active()) return icon;
        return GRASS_ICON.modify(0, icon, block, world, x, y, z, side) instanceof legacyconnector.v1_7_10.net.minecraft.util.IIcon i ? i : icon;
    }

    /** {@link #WATER_COLOR} in the legacy path (a legacy water block's colour multiplier): the hook's answer, or {@code fallback}. */
    public static int waterMultiplier(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int fallback) {
        if (world == null || !legacyRenderThread() || !WATER_COLOR.active()) return fallback;
        Object[] a = WATER_COLOR.answer(world, x, y, z);
        return a != null && a[0] instanceof Integer c ? c : fallback;
    }

    /** {@link #LIQUID_SIDE}: the hook's answer for a liquid side, or null (then the game's check runs). */
    public static Boolean liquidSide(legacyconnector.v1_7_10.net.minecraft.block.Block liquid, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world,
            int x, int y, int z, int side) {
        if (world == null || !legacyRenderThread() || !LIQUID_SIDE.active()) return null;
        Object[] a = LIQUID_SIDE.answer(world, x, y, z, side, liquid);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #LIQUID_ICON}: the hook's icon of a liquid face, or null (then the metadata icon is used). */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon liquidIcon(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer,
            legacyconnector.v1_7_10.net.minecraft.block.Block block, int side, int meta, int x, int y, int z) {
        if (!legacyRenderThread() || !LIQUID_ICON.active()) return null;
        Object[] a = LIQUID_ICON.answer(renderer, block, side, meta, x, y, z);
        return a != null && a[0] instanceof legacyconnector.v1_7_10.net.minecraft.util.IIcon i ? i : null;
    }

    /** {@link #STANDARD_BLOCK}: the hook's answer when one drew the block, or null (then the renderer's standard block is drawn). */
    public static Boolean standardBlock(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderer,
            legacyconnector.v1_7_10.net.minecraft.block.Block block, int x, int y, int z) {
        if (!legacyRenderThread() || !STANDARD_BLOCK.active()) return null;
        Object[] a = STANDARD_BLOCK.answer(renderer, block, x, y, z);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    /** {@link #LIGHT_MIXED}: the packed light (sky << 20 | block << 4) after the hooks. */
    public static int light(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int packed) {
        if (!legacyRenderThread() || !LIGHT_MIXED.active()) return packed;
        return LIGHT_MIXED.modify(0, packed, world, x, y, z, packed >> 20 & 15, packed >> 4 & 15) instanceof Integer i ? i : packed;
    }

    // ---- the modern water tint (BiomeColors.getAverageWaterColor: vanilla's water, bubble column and cauldron colours, NeoForge's water fluid tint, Sodium's)

    /** A section whose water no hook changed. */
    private static final Object SAME = new Object();
    /** Per section (SectionPos long): {@link #SAME} or a long[4096] of (hook answer << 32 | 1.7.10 default) per block, 0 for "unchanged". */
    private static final ConcurrentHashMap<Long, Object> WATER = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Boolean> PENDING = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Long> QUEUE = new ConcurrentLinkedQueue<>();
    private static final AtomicBoolean SCHEDULED = new AtomicBoolean();
    private static final int MAX_SECTIONS = 1 << 16;
    /** Client-thread time per frame for posting the hooks of queued sections. */
    private static final long BUDGET_NANOS = 2_000_000L;
    private static volatile java.lang.ref.WeakReference<Object> waterLevel = new java.lang.ref.WeakReference<>(null);
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> resetWater(null));
    }
    private static int waterFailures;

    /**
     * {@link #WATER_COLOR} at the modern water tint. 1.7.10 multiplied its blue water texture by the colour; 1.21 tints a grey texture with the biome's
     * water colour. The hook's answer is taken relative to 1.7.10's own default (the average of the biome water multipliers around the block, which the
     * hook starts from): each channel of the modern colour is scaled by answer / default, so an unchanged answer keeps the modern colour and a changed
     * one changes it as much as it changed 1.7.10's. Called on mesher threads: only reads the cache.
     */
    public static int waterTint(net.minecraft.world.level.BlockAndTintGetter getter, net.minecraft.core.BlockPos pos, int modern) {
        if (pos == null || !ownWorld(getter) || !WATER_COLOR.active()) return modern;
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return modern;
        if (waterLevel.get() != level) resetWater(level);
        long section = net.minecraft.core.SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
        Object entry = WATER.get(section);
        if (entry == null) {
            request(section);
            return modern;
        }
        if (entry == SAME) return modern;
        long pair = ((long[]) entry)[(pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15];
        return pair == 0L ? modern : scaled(modern, (int) (pair >>> 32), (int) pair);
    }

    /** The client level or a render region of it (vanilla's section region, Sodium's level slice); other getters (previews, schematics) keep their colour. */
    private static boolean ownWorld(net.minecraft.world.level.BlockAndTintGetter getter) {
        return getter instanceof net.minecraft.client.multiplayer.ClientLevel || getter instanceof net.minecraft.client.renderer.chunk.RenderChunkRegion
                || getter != null && getter.getClass().getName().endsWith(".LevelSlice");
    }

    private static synchronized void resetWater(Object level) {
        if (level != null && waterLevel.get() == level) return;
        WATER.clear();
        PENDING.clear();
        QUEUE.clear();
        waterLevel = new java.lang.ref.WeakReference<>(level);
    }

    private static void request(long section) {
        if (PENDING.putIfAbsent(section, Boolean.TRUE) != null) return;
        QUEUE.add(section);
        if (SCHEDULED.compareAndSet(false, true)) net.minecraft.client.Minecraft.getInstance().execute(CoremodSitesBlockRender::drainWater);
    }

    /** Client thread: posts the hooks of queued sections within the budget, then schedules itself again for the rest. */
    private static void drainWater() {
        SCHEDULED.set(false);
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        net.minecraft.client.multiplayer.ClientLevel level = mc.level;
        if (level == null) {
            QUEUE.clear();
            PENDING.clear();
            return;
        }
        if (waterLevel.get() != level) resetWater(level);
        if (WATER.size() > MAX_SECTIONS) WATER.clear(); // far sections come back as they are meshed again
        long start = System.nanoTime();
        Long section;
        while (System.nanoTime() - start < BUDGET_NANOS && (section = QUEUE.poll()) != null) {
            try {
                computeWater(mc, level, section);
            } catch (RuntimeException | LinkageError e) {
                WATER.put(section, SAME);
                if (waterFailures++ < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").warn("Water colour hooks failed for a section", e);
            } finally {
                PENDING.remove(section);
            }
        }
        if (!QUEUE.isEmpty() && SCHEDULED.compareAndSet(false, true)) mc.execute(CoremodSitesBlockRender::drainWater);
    }

    private static void computeWater(net.minecraft.client.Minecraft mc, net.minecraft.client.multiplayer.ClientLevel level, long section) {
        int sx = net.minecraft.core.SectionPos.x(section), sy = net.minecraft.core.SectionPos.y(section), sz = net.minecraft.core.SectionPos.z(section);
        if (!level.hasChunk(sx, sz)) return; // asked again when the chunk is meshed
        net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(sx, sz);
        int index = chunk.getSectionIndexFromSectionY(sy);
        if (index < 0 || index >= chunk.getSectionsCount()) {
            WATER.put(section, SAME);
            return;
        }
        net.minecraft.world.level.chunk.LevelChunkSection blocks = chunk.getSection(index);
        if (blocks.hasOnlyAir() || !blocks.maybeHas(s -> s.getFluidState().is(net.minecraft.tags.FluidTags.WATER))) {
            WATER.put(section, SAME);
            return;
        }
        legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess view = BlockAccessView.of(level);
        int[] defaults = new int[256];
        boolean[] known = new boolean[256];
        long[] pairs = null;
        int bx = sx << 4, by = sy << 4, bz = sz << 4;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (!blocks.getFluidState(x, y, z).is(net.minecraft.tags.FluidTags.WATER)) continue;
                    Object[] a = WATER_COLOR.answer(view, bx + x, by + y, bz + z);
                    if (a == null || !(a[0] instanceof Integer answer)) continue;
                    int column = z << 4 | x;
                    if (!known[column]) {
                        defaults[column] = legacyDefault(view, bx + x, bz + z);
                        known[column] = true;
                    }
                    int def = defaults[column];
                    if ((answer & 0xFFFFFF) == (def & 0xFFFFFF)) continue;
                    if (pairs == null) pairs = new long[4096];
                    pairs[y << 8 | z << 4 | x] = (long) answer << 32 | def & 0xFFFFFFFFL | 1L << 31; // bit 31: never 0, ignored by scaled()
                }
            }
        }
        WATER.put(section, pairs == null ? SAME : pairs);
        if (pairs != null) mc.levelRenderer.setSectionDirty(sx, sy, sz);
    }

    /** 1.7.10's water colour multiplier of a column: the average of the biome multipliers in the 3x3 columns around it (BlockLiquid.colorMultiplier). */
    private static int legacyDefault(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess view, int x, int z) {
        int r = 0, g = 0, b = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                var biome = view.getBiomeGenForCoords(x + dx, z + dz);
                int c = biome == null ? 0xFFFFFF : biome.getWaterColorMultiplier();
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
        }
        return (r / 9 & 255) << 16 | (g / 9 & 255) << 8 | b / 9 & 255;
    }

    /** Each channel of {@code modern} times answer / default (a default channel of 0: the answer's channel over 255), alpha kept. */
    static int scaled(int modern, int answer, int def) {
        int out = modern & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int m = modern >> shift & 255, a = answer >> shift & 255, d = def >> shift & 255;
            int v = d == 0 ? m * a / 255 : m * a / d;
            out |= Math.min(255, v) << shift;
        }
        return out;
    }
}
