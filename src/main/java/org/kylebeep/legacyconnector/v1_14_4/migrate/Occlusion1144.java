package org.kylebeep.legacyconnector.v1_14_4.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.util.StateCaches;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether a 1.14 block hides what is behind it (MCP {@code Block.isSolid(state)}). Until 1.14 the block was asked, and Minecraft's own answer was "it has
 * a collision box and its render layer is solid"; 1.15 made it the property {@code noOcclusion()}, which no 1.14 mod sets. A mod's glass, crystal or
 * machine frame with a cutout layer therefore hid the faces of its neighbours (holes in the world) and blocked light. Here every block of a 1.14.4 (or
 * 1.13.2) mod gets the answer 1.14 would have given, once all blocks exist: its own method, else the one of the vanilla class it extends, else the rule.
 */
public final class Occlusion1144 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.14.4");

    private Occlusion1144() {}

    /** A block class that overrides 1.14's {@code Block.canOcclude(state)} (marked by forward/1.14.4/mc-bridges.tsv). */
    public interface Source {
        boolean canOcclude(BlockState state);
    }

    /** A block class that overrides 1.14's {@code Block.getLightColor(state, level, pos)}, the packed light it is drawn in. */
    public interface LightSource {
        int getLightColor(BlockState state, BlockAndTintGetter level, BlockPos pos);
    }

    /**
     * A block class that overrides 1.14's {@code Block.getLightValue(state, level, pos)}. The answer may come from the place, which 1.21.1 wants to be told:
     * the default here is more specific than the one of {@code IBlockExtension}, so it holds for the marked class.
     */
    public interface OldLightValue extends net.neoforged.neoforge.common.extensions.IBlockExtension {
        int getLightValue(BlockState state, BlockAndTintGetter level, BlockPos pos);

        @Override
        default boolean hasDynamicLightEmission(BlockState state) {
            return true;
        }
    }

    /** A block class that overrides Forge 28's {@code Block.doesSideBlockRendering(state, level, pos, face)}. */
    public interface OldSideRendering {
        boolean doesSideBlockRendering(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction face);
    }

    private static final int FULL_BRIGHT = 0xF000F0;

    /** Whether the class comes from a mod whose blocks still answered the 1.14 way. */
    static boolean oldBlock(Class<?> c) {
        if (c.getName().startsWith("net.minecraft.")) return false;
        String v = LegacyCallers.sourceVersion(c);
        return v.startsWith("1.14") || v.startsWith("1.13");
    }

    /** Sets the answer on the states of every 1.14.4 and 1.13.2 block; a mod method that throws costs only its own block. */
    public static void apply() {
        int changed = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!oldBlock(block.getClass())) continue;
            try {
                if (block instanceof LightSource s) emissive(block, s);
                if (apply(block)) changed++;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("1.14.4 solidity of block {} failed: {}", BuiltInRegistries.BLOCK.getKey(block), e.toString());
            }
        }
        if (changed > 0) LOG.info("1.14.4 blocks that do not hide their neighbours by their own rule: {} changed", changed);
    }

    /** The states' answer from the block; true when a state changed (its cached light and shapes are then made again). */
    static boolean apply(Block block) {
        boolean changed = false;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            boolean occludes = answer(block, state);
            if (state.canOcclude == occludes) continue;
            state.canOcclude = occludes;
            StateCaches.rebuild(state);
            changed = true;
        }
        return changed;
    }

    /** The block draws at full brightness where its own light says so; a light in between is the game's. */
    static void emissive(Block block, LightSource source) {
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            state.emissiveRendering = (s, level, pos) -> level instanceof BlockAndTintGetter tinted && source.getLightColor(s, tinted, pos) == FULL_BRIGHT;
        }
    }

    /** 1.21.1's {@code getLightEmission} of a marked block; a getter that is no view of the world (a chunk being read) gets the state's own light. */
    public static int lightEmission(Object block, BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return block instanceof OldLightValue old && level instanceof BlockAndTintGetter view ? old.getLightValue(state, view, pos) : state.getLightEmission();
    }

    /** {@code state.getLightValue(level, pos)}. */
    public static int lightValue(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return state.getLightEmission(level, pos);
    }

    /** {@code block.getLightValue(state, level, pos)}. */
    public static int lightValue(Block block, BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return block.getLightEmission(state, level, pos);
    }

    /** {@code super.getLightValue(state, level, pos)}: the state's own light, as Forge answered. */
    public static int superLightValue(Object block, BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return state.getLightEmission();
    }

    /** NeoForge's {@code hidesNeighborFace} of a marked block: asked before the shapes are compared, as Forge 28 did. */
    public static boolean hidesNeighborFace(Object block, net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state, BlockState neighbour,
            Direction face) {
        return block instanceof OldSideRendering old && level instanceof BlockAndTintGetter view && old.doesSideBlockRendering(state, view, pos, face);
    }

    /** {@code state.doesSideBlockRendering(level, pos, face)}. */
    public static boolean hidesSide(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction face) {
        return hidesSide(state.getBlock(), state, level, pos, face);
    }

    /** {@code block.doesSideBlockRendering(state, level, pos, face)}. */
    public static boolean hidesSide(Block block, BlockState state, BlockAndTintGetter level, BlockPos pos, Direction face) {
        return block instanceof OldSideRendering old ? old.doesSideBlockRendering(state, level, pos, face) : superHidesSide(block, state, level, pos, face);
    }

    /** {@code super.doesSideBlockRendering(...)}: a full opaque cube hides every side. */
    public static boolean superHidesSide(Object block, BlockState state, BlockAndTintGetter level, BlockPos pos, Direction face) {
        return state.isSolidRender(level, pos);
    }

    /** {@code state.getLightColor(level, pos)}. */
    public static int lightColor(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return lightColor(state.getBlock(), state, level, pos);
    }

    /** {@code block.getLightColor(state, level, pos)}: the mod's answer, else Minecraft's. */
    public static int lightColor(Block block, BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return block instanceof LightSource s ? s.getLightColor(state, level, pos) : superLightColor(block, state, level, pos);
    }

    /** {@code super.getLightColor(state, level, pos)}: the sky light and the brighter of the block light and the state's own. */
    public static int superLightColor(Object block, BlockState state, BlockAndTintGetter level, BlockPos pos) {
        int lit = Math.max(level.getBrightness(LightLayer.BLOCK, pos), state.getLightEmission(level, pos));
        return level.getBrightness(LightLayer.SKY, pos) << 20 | lit << 4;
    }

    static boolean answer(Block block, BlockState state) {
        if (block instanceof Source own) {
            try {
                return own.canOcclude(state);
            } catch (AbstractMethodError clientOnly) {
                // the mod's method is client only and this is a server: Minecraft's answer, as on Forge 28
            }
        }
        return superCanOcclude(block, state);
    }

    /** {@code super.canOcclude(state)}, and the answer of a block without a method of its own: Minecraft 1.14.4's. */
    public static boolean superCanOcclude(Object self, BlockState state) {
        if (self instanceof BarrierBlock || self instanceof AbstractCauldronBlock || self instanceof LeavesBlock || self instanceof ShulkerBoxBlock
                || self instanceof MovingPistonBlock) return false;
        if (self instanceof CactusBlock || self instanceof DiodeBlock || self instanceof GrassBlock || self instanceof StonecutterBlock) return true;
        Block block = (Block) self;
        return block.hasCollision && solidLayer(block);
    }

    private static boolean solidLayer(Block block) {
        if (block instanceof Layers1144.BlockSource) {
            try {
                return Layers1144.blockLayer(block) == BlockLayer1144.SOLID;
            } catch (AbstractMethodError clientOnly) {
                // as above
            }
        }
        return !vanillaNotSolid(block);
    }

    /** The vanilla classes whose 1.14.4 {@code getRenderLayer()} was not solid (a stair block asked its base block). */
    private static boolean vanillaNotSolid(Block b) {
        return b instanceof TransparentBlock || b instanceof IceBlock || b instanceof SlimeBlock || b instanceof BambooStalkBlock || b instanceof BambooSaplingBlock
                || b instanceof BaseCoralPlantTypeBlock || b instanceof BaseRailBlock || b instanceof BeaconBlock || b instanceof BedBlock || b instanceof BrewingStandBlock
                || b instanceof BubbleColumnBlock || b instanceof BushBlock || b instanceof CampfireBlock || b instanceof ChorusFlowerBlock || b instanceof ChorusPlantBlock
                || b instanceof CocoaBlock || b instanceof ConduitBlock || b instanceof DoorBlock || b instanceof EndRodBlock || b instanceof BaseFireBlock
                || b instanceof FlowerPotBlock || b instanceof HopperBlock || b instanceof IronBarsBlock || b instanceof KelpBlock || b instanceof KelpPlantBlock
                || b instanceof LadderBlock || b instanceof LanternBlock || b instanceof NetherPortalBlock || b instanceof RedStoneWireBlock || b instanceof ScaffoldingBlock
                || b instanceof SpawnerBlock || b instanceof SugarCaneBlock || b instanceof BaseTorchBlock || b instanceof TrapDoorBlock || b instanceof TripWireBlock
                || b instanceof TripWireHookBlock || b instanceof TurtleEggBlock || b instanceof VineBlock || b instanceof WebBlock;
    }
}
