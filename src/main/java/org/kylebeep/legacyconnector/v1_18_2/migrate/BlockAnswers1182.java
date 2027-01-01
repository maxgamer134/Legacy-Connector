package org.kylebeep.legacyconnector.v1_18_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AirBlock;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.HangingRootsBlock;
import net.minecraft.world.level.block.NetherSproutsBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.RootsBlock;
import net.minecraft.world.level.block.SmallDripleafBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixin.BlockStateMaterialAccess1192;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What an older block answered by a method and 1.21.1 keeps in the block's properties or states: how far it is moved off the block's middle
 * ({@code getOffsetType()}, until 1.18.2) and its loot table ({@code getLootTable()}, until 1.15.2, final since). The game never calls such a method, so
 * a mod's flowers stood in rows and its wall torches dropped nothing. Classes with an override are marked by the stages' mc-bridges.tsv; the offset of the
 * game's own plant classes, which a mod may use as they are, is {@link #offsetOf}. Asked once at common setup.
 */
public final class BlockAnswers1182 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Blocks");

    private BlockAnswers1182() {}

    public interface OffsetSource {
        BlockBehaviour.OffsetType getOffsetType();
    }

    public interface LootSource {
        ResourceLocation getLootTable();
    }

    /** {@code Block.handleRain(level, pos)}, until 1.16.5. */
    public interface RainSource {
        void handleRain(Level level, BlockPos pos);
    }

    /** Asks every marked block; a mod method that throws costs only its own block. */
    public static void apply() {
        for (Block block : BuiltInRegistries.BLOCK) {
            try {
                if (block instanceof AirBlock && airByClass(LegacyCallers.registeredBy(BuiltInRegistries.BLOCK.getKey(block).getNamespace()))) {
                    for (BlockState state : block.getStateDefinition().getPossibleStates()) ((BlockStateMaterialAccess1192) state).legacyconnector$setAir(true);
                }
                if (block instanceof OffsetSource s) offset(block, offsetType(block, s));
                else if (offsetByClass(LegacyCallers.registeredBy(BuiltInRegistries.BLOCK.getKey(block).getNamespace()))) offset(block, offsetOf(block));
                if (block instanceof LootSource s) loot(block, s.getLootTable());
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Offset or loot table of block {} could not be read: {}", BuiltInRegistries.BLOCK.getKey(block), e.toString());
            }
        }
    }

    /**
     * Whether blocks of this version were air by {@code Block.isAir(state)}: 1.13.2 to 1.15.2, where {@code AirBlock} alone answered true. No local mod of these
     * versions answers it itself.
     */
    static boolean airByClass(String version) {
        return version.equals("1.13.2") || version.equals("1.14.4") || version.equals("1.15.2");
    }

    /** Whether blocks of this version said their offset by class: 1.13.2 to 1.18.2; since 1.19 the properties do. */
    static boolean offsetByClass(String version) {
        return switch (version) {
            case "1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.2" -> true;
            default -> false;
        };
    }

    /**
     * {@code getOffsetType()} of the game's block classes, read in 1.14.4, 1.15.2, 1.16.5, 1.17.1 and 1.18.2 (the same wherever the class existed), for a mod's
     * block of such a class or a subclass without an answer of its own; every other class answered none.
     */
    static BlockBehaviour.OffsetType offsetOf(Block block) {
        if (block instanceof TallGrassBlock || block instanceof SmallDripleafBlock) return BlockBehaviour.OffsetType.XYZ; // the dripleaf is a DoublePlantBlock
        if (block instanceof FlowerBlock || block instanceof DoublePlantBlock || block instanceof BambooStalkBlock || block instanceof BambooSaplingBlock
                || block instanceof NetherSproutsBlock || block instanceof RootsBlock || block instanceof HangingRootsBlock || block instanceof PointedDripstoneBlock) {
            return BlockBehaviour.OffsetType.XZ;
        }
        return BlockBehaviour.OffsetType.NONE;
    }

    /**
     * The block's own answer. Many mods marked their method {@code @OnlyIn(Dist.CLIENT)}: on a dedicated server it is taken out of the class and the old
     * server asked the game's class above it, which answers by class here.
     */
    static BlockBehaviour.OffsetType offsetType(Block block, OffsetSource source) {
        try {
            return source.getOffsetType();
        } catch (AbstractMethodError e) {
            return offsetOf(block);
        }
    }

    static void offset(Block block, BlockBehaviour.OffsetType type) {
        if (type == null) return;
        BlockBehaviour.OffsetFunction function = BlockBehaviour.Properties.of().offsetType(type).offsetFunction;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            // the state's cache refuses an offset on a block that collides unless its shape is dynamic (as the older versions' did)
            if (function != null && !block.hasDynamicShape() && !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) continue;
            state.offsetFunction = function;
        }
    }

    static void loot(Block block, ResourceLocation table) {
        if (table != null) block.drops = ResourceKey.create(Registries.LOOT_TABLE, table);
    }

    /** {@code handlePrecipitation} of a block with 1.16's method, which was called for rain only. */
    public static void precipitation(Object self, BlockState state, Level level, BlockPos pos, Biome.Precipitation precipitation) {
        if (precipitation == Biome.Precipitation.RAIN) ((RainSource) self).handleRain(level, pos);
    }

    /** {@code block.handleRain(level, pos)}: the mod's method, else the game's. */
    public static void handleRain(Block block, Level level, BlockPos pos) {
        if (block instanceof RainSource s) s.handleRain(level, pos);
        else block.handlePrecipitation(level.getBlockState(pos), level, pos, Biome.Precipitation.RAIN);
    }

    /**
     * {@code super.handleRain(level, pos)}: nothing in 1.16's {@code Block}. Its cauldron, once in twenty times and where rain is not snow, raised its own
     * water level up to 3; 1.21.1's puts the game's water cauldron there, so 1.16's own steps run for a block that still has the level.
     */
    public static void superHandleRain(Object block, Level level, BlockPos pos) {
        if (!(block instanceof net.minecraft.world.level.block.AbstractCauldronBlock) || level.random.nextInt(20) != 1) return;
        if (level.getBiome(pos).value().coldEnoughToSnow(pos)) return;
        BlockState state = level.getBlockState(pos);
        for (var property : state.getProperties()) {
            if (!property.getName().equals("level") || !(property instanceof net.minecraft.world.level.block.state.properties.IntegerProperty water)) continue;
            if (state.getValue(water) < 3 && water.getPossibleValues().contains(state.getValue(water) + 1)) level.setBlock(pos, state.setValue(water, state.getValue(water) + 1), 2);
            return;
        }
    }
}
