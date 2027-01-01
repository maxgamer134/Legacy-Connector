package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPane;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;

/**
 * 1.7.10's own renderers for vanilla render types that mod blocks use but no static model can show, as built-in block
 * rendering handlers: {@link IsbrhBlockModel} runs them while a chunk is meshed, like a mod's ISBRH. A mod block with such a
 * render type and no handler of its own would otherwise be drawn as a plain cube.
 */
public final class VanillaBlockRenderers {
    private VanillaBlockRenderers() {}

    /** The built-in handler of a vanilla render type, or null (see {@link #HANDLERS}). */
    public static ISimpleBlockRenderingHandler forRenderType(int renderType) {
        return HANDLERS.get(renderType);
    }

    /** The vanilla render types that have a built-in handler. */
    public static java.util.Set<Integer> handledTypes() {
        return HANDLERS.keySet();
    }

    /**
     * Vanilla render types drawn by the static model generated for the block (see Assets1710.model): standard cube (0), plants (1, 40), crops (6),
     * chest (22), dragon egg (27) and the invisible -1. Every other vanilla type (1.7.10 had ids up to 41) with no built-in handler draws as a
     * cube of the block's bounds.
     */
    private static final java.util.Set<Integer> MODEL_TYPES = java.util.Set.of(-1, 0, 1, 6, 22, 27, 40);

    /** True for a vanilla render type (1 to 41) that is neither drawn by a generated model nor by a built-in handler: the block draws as a cube. */
    public static boolean isUnhandledVanillaType(int renderType) {
        return renderType >= 1 && renderType <= 41 && !MODEL_TYPES.contains(renderType) && !HANDLERS.containsKey(renderType);
    }

    /**
     * Notes once per block class (through {@link Degraded}) that a legacy block has a vanilla render type nobody draws and no mod
     * handler claims, so it shows as a plain cube. Pass the registered mod handler's presence as {@code modHandler}.
     */
    public static void noteIfUnhandled(Block block, int renderType, boolean modHandler) {
        if (modHandler || !isUnhandledVanillaType(renderType)) return;
        Class<?> cls = block.getClass();
        Degraded.note(Degraded.Category.RENDER_TYPE, DegradedOwners.of(cls), "render type " + renderType + " " + cls.getName(),
                () -> "vanilla render type " + renderType + " has no handler and no mod renderer: drawn as a cube");
    }

    /**
     * The built-in handler for a block: its render type's, or the standard renderer for cubes whose icons or bounds depend on the world, leaves whose
     * icons depend on the graphics level, cubes bigger than their place, and cubes that answer their own light.
     */
    public static ISimpleBlockRenderingHandler forBlock(Block block, int renderType) {
        if (renderType == 0 && (worldIcons(block) || worldBounds(block) || beyondItsPlace(block) || ownLight(block) || LeafGraphics.dependsOnGraphics(block))) return STANDARD;
        return forRenderType(renderType);
    }

    /**
     * Whether the block's box reaches out of its own place: 1.7.10 drew such faces at their size with the whole icon on them (RenderBlocks.renderFaceYPos),
     * so a mod's circle on the floor is one block three wide (Runic Dungeons). The box of a static model ends at the block's edge.
     */
    static boolean beyondItsPlace(Block block) {
        return block.getBlockBoundsMinX() < 0 || block.getBlockBoundsMinY() < 0 || block.getBlockBoundsMinZ() < 0
                || block.getBlockBoundsMaxX() > 1 || block.getBlockBoundsMaxY() > 1 || block.getBlockBoundsMaxZ() > 1;
    }

    /**
     * Whether a non-cube block of render type 0 takes its box from {@code setBlockBoundsBasedOnState(world, x, y, z)}, overridden by a mod
     * class or inherited from a class of the game that looks at the neighbours (a portal: 1.5.2's portal and its mod copies turn the thin slab by the
     * neighbouring portal blocks). 1.7.10 asked it before drawing every block; one static model of the block's bounds showed a full block instead.
     * An inherited box that follows the metadata alone (a trapdoor) is in the generated models: {@link StateShapes1710}.
     */
    static boolean worldBounds(Block block) {
        try {
            if (block.renderAsNormalBlock()) return false;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        for (Class<?> c = block.getClass(); c != null && c != Block.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.")) continue;
            try {
                c.getDeclaredMethod("setBlockBoundsBasedOnState", IBlockAccess.class, int.class, int.class, int.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            } catch (LinkageError e) {
                return false;
            }
        }
        return StateShapes1710.boxByPlace(block);
    }

    /**
     * Whether a mod class overrides {@code getIcon(IBlockAccess, x, y, z, side)}: the faces then depend on the neighbours
     * (Thaumcraft's obsidian totem shows a face on its top block, connected textures), which no static model shows.
     */
    static boolean worldIcons(Block block) {
        return ofAMod(block.getClass(), "getIcon", IBlockAccess.class, int.class, int.class, int.class, int.class);
    }

    /**
     * Whether a mod class overrides {@code getMixedBrightnessForBlock(IBlockAccess, x, y, z)}: 1.7.10's RenderBlocks asked the block itself for the
     * light of each of its faces, so an ore or a lamp that answers full light shines in the dark without giving any. A static model takes the world's.
     */
    public static boolean ownLight(Block block) {
        return OWN_LIGHT.get(block.getClass());
    }

    /** Asked for every face that is drawn, so looked up once per class. */
    private static final ClassValue<Boolean> OWN_LIGHT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return ofAMod(type, "getMixedBrightnessForBlock", IBlockAccess.class, int.class, int.class, int.class);
        }
    };

    private static boolean ofAMod(Class<?> type, String method, Class<?>... arguments) {
        for (Class<?> c = type; c != null && c != Block.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.")) continue;
            try {
                c.getDeclaredMethod(method, arguments);
                return true;
            } catch (NoSuchMethodException ignored) {
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }

    /**
     * For a block its generated model shows, while a coremod may draw blocks in the dispatcher ({@code CoremodSitesBlockRender.BLOCK_DRAWN}):
     * {@link IsbrhBlockModel} asks that place, and leaves the block to its model when nobody took it. Never called itself.
     */
    static final ISimpleBlockRenderingHandler DISPATCH = new ISimpleBlockRenderingHandler() {
        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            return false;
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return 0;
        }
    };

    /**
     * For a block whose inherited icons depend on its neighbours ({@link StateShapes1710#iconsByPlace}): drawn like {@link #STANDARD} where they differ from
     * those of its generated model, left to the model everywhere else ({@link DispatchedBlockModel}). A mod's grass is most of a landscape, its snowy sides
     * are few.
     */
    static final ISimpleBlockRenderingHandler OTHER_ICONS = new ISimpleBlockRenderingHandler() {
        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            return STANDARD.renderWorldBlock(world, x, y, z, block, modelId, renderer);
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return true;
        }

        @Override
        public int getRenderId() {
            return 0;
        }
    };

    /** The handler that is asked in front of a block's generated model, or null when the model alone shows it. */
    static ISimpleBlockRenderingHandler inFront(Block block, int renderType) {
        if (renderType == 0 && StateShapes1710.iconsByPlace(block)) return OTHER_ICONS;
        // a coremod may still draw it (1.7.10 asked in front of every render type but -1)
        if (renderType == -1) return null;
        // or draw something of its own beside it
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.BLOCK_DRAWN.active() || org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBlockRender.drawsLast(block) ? DISPATCH : null;
    }

    /** Whether the handler goes through 1.7.10's dispatcher itself, with the coremod places in it. */
    static boolean dispatches(ISimpleBlockRenderingHandler handler) {
        return handler instanceof ByType;
    }

    /** 1.7.10's standard cube (render type 0), drawn per position so world-dependent icons show. */
    private static final ISimpleBlockRenderingHandler STANDARD = new ISimpleBlockRenderingHandler() {
        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            // RenderBlocks.renderBlockByRenderType: the block's box at this position first
            try {
                block.setBlockBoundsBasedOnState(world, x, y, z);
                renderer.setRenderBoundsFromBlock(block);
                return renderer.mcc$standardBlock(block, x, y, z); // renderBlockByRenderType's call (a coremod place)
            } finally {
                renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
            }
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return true;
        }

        @Override
        public int getRenderId() {
            return 0;
        }
    };

    /**
     * Panes and bars (render types 18 and 41, RenderBlocks.renderBlockPane/renderBlockStainedGlassPane): a 2/16 thick arm
     * towards every connected side, both arms when nothing connects; the face texture on the broad sides, the edge texture
     * ({@code BlockPane.func_150097_e}) on top, bottom and the free ends.
     */
    private static final ISimpleBlockRenderingHandler PANE = new ISimpleBlockRenderingHandler() {
        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            int meta = world.getBlockMetadata(x, y, z);
            IIcon face = renderer.getBlockIconFromSideAndMetadata(block, 0, meta);
            IIcon edge = block instanceof BlockPane pane ? pane.func_150097_e() : face;
            if (edge == null) edge = face;
            if (face == null) return false;
            boolean north = connects(block, world, x, y, z - 1, ForgeDirection.NORTH);
            boolean south = connects(block, world, x, y, z + 1, ForgeDirection.SOUTH);
            boolean west = connects(block, world, x - 1, y, z, ForgeDirection.WEST);
            boolean east = connects(block, world, x + 1, y, z, ForgeDirection.EAST);
            if (!north && !south && !west && !east) north = south = west = east = true;
            boolean top = block.shouldSideBeRendered(world, x, y + 1, z, 1);
            boolean bottom = block.shouldSideBeRendered(world, x, y - 1, z, 0);
            Tessellator t = Tessellator.mcc$get$instance();
            long saved = t.mcc$colorState();
            t.mcc$setColorState(-1L);
            final double lo = 7.0D / 16.0D, hi = 9.0D / 16.0D;
            try {
                if (north || south) {
                    double z1 = north ? 0.0D : lo, z2 = south ? 1.0D : hi;
                    renderer.setRenderBounds(lo, 0.0D, z1, hi, 1.0D, z2);
                    renderer.renderFaceXNeg(block, x, y, z, face);
                    renderer.renderFaceXPos(block, x, y, z, face);
                    if (!north) renderer.renderFaceZNeg(block, x, y, z, edge);
                    if (!south) renderer.renderFaceZPos(block, x, y, z, edge);
                    if (top) renderer.renderFaceYPos(block, x, y, z, edge);
                    if (bottom) renderer.renderFaceYNeg(block, x, y, z, edge);
                }
                if (west || east) {
                    double x1 = west ? 0.0D : lo, x2 = east ? 1.0D : hi;
                    renderer.setRenderBounds(x1, 0.0D, lo, x2, 1.0D, hi);
                    renderer.renderFaceZNeg(block, x, y, z, face);
                    renderer.renderFaceZPos(block, x, y, z, face);
                    if (!west) renderer.renderFaceXNeg(block, x, y, z, edge);
                    if (!east) renderer.renderFaceXPos(block, x, y, z, edge);
                    // the edge texture's stripe runs along v: an east-west arm's top and bottom take it turned by 90 degrees
                    if (top) horizontal(t, x, y + 1.0D, z, x1, x2, lo, hi, edge, true);
                    if (bottom) horizontal(t, x, y, z, x1, x2, lo, hi, edge, false);
                }
            } finally {
                renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
                t.mcc$setColorState(saved);
            }
            return true;
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return 18;
        }
    };

    /**
     * Doors (render type 7, RenderBlocks.renderBlockDoor): a mod door that copies vanilla's BlockDoor draws its halves from the icons
     * of {@code getIcon(world, x, y, z, side)} within the thin bounds {@code setBlockBoundsBasedOnState} derives from the metadata
     * (hinge side, open state); a static cube model would show a full block instead.
     */
    private static final ISimpleBlockRenderingHandler DOOR = new ISimpleBlockRenderingHandler() {
        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            Tessellator t = Tessellator.mcc$get$instance();
            long saved = t.mcc$colorState();
            t.mcc$setColorState(-1L);
            try {
                block.setBlockBoundsBasedOnState(world, x, y, z);
                renderer.setRenderBoundsFromBlock(block);
                return renderer.renderBlockDoor(block, x, y, z);
            } finally {
                renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
                t.mcc$setColorState(saved);
            }
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return 7;
        }
    };

    /**
     * Walls (render type 32, RenderBlocks.renderBlockWall): a post with arms towards the neighbours canConnectWallTo accepts, a plain low wall
     * between two of them. A mod's BlockWall (ExtrabiomesXL's red cobblestone wall, #357) was a full cube. The item is the static
     * wall_inventory model (Assets1710.model).
     */
    private static final ISimpleBlockRenderingHandler WALL = new ISimpleBlockRenderingHandler() {
        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            if (!(block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockWall wall)) return renderer.renderStandardBlock(block, x, y, z);
            Tessellator t = Tessellator.mcc$get$instance();
            long saved = t.mcc$colorState();
            t.mcc$setColorState(-1L);
            try {
                return renderer.renderBlockWall(wall, x, y, z);
            } finally {
                renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
                t.mcc$setColorState(saved);
            }
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return 32;
        }
    };

    private static boolean connects(Block block, IBlockAccess world, int x, int y, int z, ForgeDirection direction) {
        try {
            if (block instanceof BlockPane pane) return pane.canPaneConnectTo(world, x, y, z, direction);
            Block other = world.getBlock(x, y, z);
            return other == block || other != null && other.isOpaqueCube();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** A top (up) or bottom face over x1..x2, z1..z2 with u along z and v along x. */
    private static void horizontal(Tessellator t, double x, double y, double z, double x1, double x2, double z1, double z2, IIcon icon, boolean up) {
        double u1 = icon.getInterpolatedU(z1 * 16.0D), u2 = icon.getInterpolatedU(z2 * 16.0D);
        double v1 = icon.getInterpolatedV(x1 * 16.0D), v2 = icon.getInterpolatedV(x2 * 16.0D);
        double ax = x + x1, bx = x + x2, az = z + z1, bz = z + z2;
        if (up) {
            t.addVertexWithUV(bx, y, bz, u2, v2);
            t.addVertexWithUV(bx, y, az, u1, v2);
            t.addVertexWithUV(ax, y, az, u1, v1);
            t.addVertexWithUV(ax, y, bz, u2, v1);
        } else {
            t.addVertexWithUV(ax, y, bz, u2, v1);
            t.addVertexWithUV(ax, y, az, u1, v1);
            t.addVertexWithUV(bx, y, az, u1, v2);
            t.addVertexWithUV(bx, y, bz, u2, v2);
        }
    }

    /**
     * A vanilla render type whose shape RenderBlocks.renderBlockByRenderType already draws (torches, fire, ladders, rails, levers, cacti, beds,
     * vines, stems, fences and fence gates, lily pads, logs, quartz pillars, liquids, redstone parts, pistons, cauldrons, brewing stands, cocoa, flower pots,
     * beacons, anvils, hoppers...): the block's bounds first, then 1.7.10's own dispatcher. A block whose class does not
     * fit the type it claims is drawn as a cube by the dispatcher itself.
     */
    private static final class ByType implements ISimpleBlockRenderingHandler {
        private final int id;

        ByType(int id) {
            this.id = id;
        }

        @Override
        public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
        }

        @Override
        public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
            Tessellator t = Tessellator.mcc$get$instance();
            long saved = t.mcc$colorState();
            t.mcc$setColorState(-1L);
            try {
                return renderer.renderBlockByRenderType(block, x, y, z);
            } finally {
                renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);
                t.mcc$setColorState(saved);
            }
        }

        @Override
        public boolean shouldRender3DInInventory(int modelId) {
            return false;
        }

        @Override
        public int getRenderId() {
            return id;
        }
    }

    /** Render type to built-in handler: doors (7), panes and stained glass panes (18, 41), walls (32), and the shapes of {@link ByType}. Port a new type by adding it here. */
    private static final java.util.Map<Integer, ISimpleBlockRenderingHandler> HANDLERS = java.util.Map.ofEntries(
            java.util.Map.entry(7, DOOR), java.util.Map.entry(18, PANE), java.util.Map.entry(41, PANE), java.util.Map.entry(32, WALL),
            java.util.Map.entry(2, new ByType(2)), java.util.Map.entry(10, new ByType(10)), java.util.Map.entry(11, new ByType(11)), java.util.Map.entry(8, new ByType(8)), java.util.Map.entry(9, new ByType(9)),
            java.util.Map.entry(12, new ByType(12)), java.util.Map.entry(13, new ByType(13)), java.util.Map.entry(14, new ByType(14)),
            java.util.Map.entry(3, new ByType(3)), java.util.Map.entry(39, new ByType(39)),
            java.util.Map.entry(19, new ByType(19)), java.util.Map.entry(20, new ByType(20)), java.util.Map.entry(21, new ByType(21)),
            java.util.Map.entry(23, new ByType(23)), java.util.Map.entry(31, new ByType(31)),
            // the rest of 1.7.10's dispatcher: liquids (4), redstone wire (5), repeater (15), piston base and head (16, 17), cauldron (24),
            // brewing stand (25), end portal frame (26), cocoa (28), tripwire hook and wire (29, 30), flower pot (33), beacon (34), anvil (35),
            // diode and comparator (36, 37), hopper (38)
            java.util.Map.entry(4, new ByType(4)), java.util.Map.entry(5, new ByType(5)), java.util.Map.entry(15, new ByType(15)),
            java.util.Map.entry(16, new ByType(16)), java.util.Map.entry(17, new ByType(17)), java.util.Map.entry(24, new ByType(24)),
            java.util.Map.entry(25, new ByType(25)), java.util.Map.entry(26, new ByType(26)), java.util.Map.entry(28, new ByType(28)),
            java.util.Map.entry(29, new ByType(29)), java.util.Map.entry(30, new ByType(30)), java.util.Map.entry(33, new ByType(33)),
            java.util.Map.entry(34, new ByType(34)), java.util.Map.entry(35, new ByType(35)), java.util.Map.entry(36, new ByType(36)),
            java.util.Map.entry(37, new ByType(37)), java.util.Map.entry(38, new ByType(38)));
}
