package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.BeaconBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.DirtPathBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;
import org.slf4j.Logger;

/** Forward stage A0 (1.15.2), blocks: members 1.16 moved from the block to its state or properties. */
public final class Blocks1152 {
    private static final Logger LOG = LogUtils.getLogger();

    private Blocks1152() {}

    // 1.15's methods with a state answered from the fields of the block they were called on (Block.getDestroySpeed, getLightEmission, getMaterial ...
    // read this.destroySpeed, this.lightEmission, this.material): a mod's ore asks its base ore with its own state. They were virtual, so the block's own
    // override answers a call through a variable typed as a Minecraft block (find); a super call, from whichever method, gets the game's body (super..., @special rows)

    /** 1.15's {@code block.getMaterial(state)}: the block's material. */
    public static LegacyMaterial1192 getMaterial(Block block, BlockState state) {
        MethodHandle own = override(block.getClass(), "getMaterial", LegacyMaterial1192.class, BlockState.class);
        if (own == null) return superMaterial(block, state);
        try {
            return (LegacyMaterial1192) own.invokeExact(block, state);
        } catch (Throwable t) {
            throw Blocks1152.<RuntimeException>sneaky(t);
        }
    }

    public static LegacyMaterial1192 superMaterial(Object block, BlockState state) {
        return Materials1192.material((Block) block);
    }

    /** The answer of the block's own override of a question about a state in a level, or null when it has none. */
    private static Boolean overridden(Block block, String name, BlockState state, BlockGetter level, BlockPos pos) {
        MethodHandle own = override(block.getClass(), name, boolean.class, BlockState.class, BlockGetter.class, BlockPos.class);
        if (own == null) return null;
        try {
            return (boolean) own.invokeExact(block, state, level, pos);
        } catch (Throwable t) {
            throw Blocks1152.<RuntimeException>sneaky(t);
        }
    }

    /**
     * 1.15's {@code material.isAlwaysDestroyable()} (1.16 moved "needs the right tool" to the block's properties): false for the materials 1.15 built
     * with {@code notAlwaysDestroyable()} (stone, metal, heavy metal, both snows, cobweb, barrier).
     */
    public static boolean isAlwaysDestroyable(LegacyMaterial1192 material) {
        return material.alwaysDestroyable && material != LegacyMaterial1192.STONE && material != LegacyMaterial1192.METAL && material != LegacyMaterial1192.HEAVY_METAL
                && material != LegacyMaterial1192.SNOW && material != LegacyMaterial1192.TOP_SNOW && material != LegacyMaterial1192.WEB
                && material != LegacyMaterial1192.BARRIER;
    }

    /** {@code block.getDestroySpeed(state, level, pos)} (1.16: the state's, which holds the block's own answer). */
    public static float getDestroySpeed(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        if (state.getBlock() == block) return state.getDestroySpeed(level, pos);
        MethodHandle own = override(block.getClass(), "getDestroySpeed", float.class, BlockState.class, BlockGetter.class, BlockPos.class);
        if (own == null) return block.defaultDestroyTime();
        try {
            return (float) own.invokeExact(block, state, level, pos);
        } catch (Throwable t) {
            throw Blocks1152.<RuntimeException>sneaky(t);
        }
    }

    public static float superDestroySpeed(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        return ((Block) block).defaultDestroyTime();
    }

    /** {@code block.canOcclude(state)}: the state's (final in 1.15: a property of the block). */
    public static boolean canOcclude(Block block, BlockState state) {
        return (state.getBlock() == block ? state : block.defaultBlockState()).canOcclude();
    }

    /** The field {@code block.destroySpeed} (MCP {@code blockHardness}). */
    public static float blockDestroySpeed(Block block) {
        return block.defaultDestroyTime();
    }

    private record Light(java.util.function.ToIntFunction<BlockState> from, int number) {}

    private static final java.util.Map<Block, Light> LIGHTS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The field {@code block.lightEmission} (MCP {@code lightValue}), one number for the block; the states' numbers may hold the answers of a mod's
     * {@code getLightEmission} already ({@link #overrides}). 1.21.1's properties answer per state: what a mod gave is the same for all, and the ones copied
     * from a furnace or a lamp answer the old field for the lit state and 0 for the other, so it is the largest.
     */
    public static int blockLight(Block block) {
        var from = block.properties().lightEmission;
        Light known = LIGHTS.get(block);
        if (known != null && known.from == from) return known.number;
        int number = 0;
        if (from instanceof OneLight one) number = one.number;
        else for (BlockState state : block.getStateDefinition().getPossibleStates()) number = Math.max(number, from.applyAsInt(state));
        if (block == Blocks.SEA_PICKLE) number -= 12; // four pickles of 3 each on top of the field
        LIGHTS.put(block, new Light(from, number));
        return number;
    }

    /** The light of 1.15's block properties, one number: the block's class makes the states' light of it ({@link #classLight}). */
    record OneLight(int number) implements java.util.function.ToIntFunction<BlockState> {
        @Override
        public int applyAsInt(BlockState state) {
            return classLight(state.getBlock(), state, number);
        }
    }

    /**
     * {@code getLightEmission(state)} of the game's own classes, which a mod's subclass inherits or calls as super: the ones with a lit state answer the
     * block's number for that state only, a sea pickle adds 3 for each pickle and is dark on land (1.14.4 and 1.15.2, the same).
     */
    private static int classLight(Block block, BlockState state, int number) {
        if (block instanceof AbstractFurnaceBlock || block instanceof CampfireBlock || block instanceof RedstoneLampBlock || block instanceof RedstoneTorchBlock
                || block instanceof RedStoneOreBlock) return state.getOptionalValue(BlockStateProperties.LIT).orElse(true) ? number : 0;
        if (block instanceof SeaPickleBlock && state.hasProperty(SeaPickleBlock.PICKLES) && state.hasProperty(SeaPickleBlock.WATERLOGGED))
            return state.getValue(SeaPickleBlock.WATERLOGGED) ? number + 3 * state.getValue(SeaPickleBlock.PICKLES) : 0;
        return number;
    }

    // The game's classes that answered a question themselves (1.15.2; bedrock has lost its class). 1.14.4 differs in that carved pumpkins and lamps let mobs
    // spawn like any block, and that soul sand, farmland and paths blocked the view like any block. Null: the class had no answer of its own.

    private static Boolean classConductor(Object block) {
        if (block instanceof TransparentBlock || block instanceof BeaconBlock || block instanceof MovingPistonBlock || block instanceof PistonBaseBlock) return false;
        return block instanceof SoulSandBlock ? true : null;
    }

    private static Boolean classSuffocating(Object block, BlockState state) {
        if (block instanceof TransparentBlock || block instanceof LeavesBlock || block instanceof MovingPistonBlock) return false;
        if (block instanceof PistonBaseBlock) return !state.getOptionalValue(PistonBaseBlock.EXTENDED).orElse(false);
        return block instanceof ShulkerBoxBlock ? true : null;
    }

    private static boolean classViewBlocking(Object block) {
        return block instanceof SoulSandBlock || block instanceof FarmBlock || block instanceof DirtPathBlock;
    }

    private static Boolean classSpawn(Object block, EntityType<?> type) {
        if (block instanceof TransparentBlock || block instanceof BarrierBlock || block instanceof TrapDoorBlock || block == Blocks.BEDROCK) return false;
        if (block instanceof SoulSandBlock || block instanceof CarvedPumpkinBlock || block instanceof RedstoneLampBlock) return true;
        if (block instanceof IceBlock) return type == EntityType.POLAR_BEAR;
        if (block instanceof LeavesBlock) return type == EntityType.OCELOT || type == EntityType.PARROT;
        return block instanceof MagmaBlock ? type.fireImmune() : null;
    }

    /**
     * New properties of a 1.15 mod: a block made from them answers as its class did then (a mod's glass lets light and redstone think it is not there, its
     * furnace shines when lit). 1.16 moved those answers into the properties of the game's own blocks, which a mod's block does not get.
     */
    private static BlockBehaviour.Properties answers(BlockBehaviour.Properties p) {
        p.isRedstoneConductor((state, level, pos) -> superRedstoneConductor(state.getBlock(), state, level, pos));
        p.isSuffocating((state, level, pos) -> {
            Boolean own = classSuffocating(state.getBlock(), state);
            return own != null ? own : state.blocksMotion() && state.isCollisionShapeFullBlock(level, pos);
        });
        p.isViewBlocking((state, level, pos) -> classViewBlocking(state.getBlock()) || state.isSuffocating(level, pos));
        p.isValidSpawn((state, level, pos, type) -> superValidSpawn(state.getBlock(), state, level, pos, type));
        p.emissiveRendering((state, level, pos) -> superEmissiveRendering(state.getBlock(), state));
        p.hasPostProcess((state, level, pos) -> superHasPostProcess(state.getBlock(), state, level, pos));
        return p;
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material) {
        return answers(Materials1192.of(material));
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, net.minecraft.world.item.DyeColor color) {
        return answers(Materials1192.of(material, color));
    }

    public static BlockBehaviour.Properties of(LegacyMaterial1192 material, MapColor color) {
        return answers(Materials1192.of(material, color));
    }

    /**
     * {@code Properties.copy(block)}: 1.15.2 copied the material and the number {@code Block.lightEmission}. 1.21.1 copies the block's function of the state, and the one of a
     * furnace, lamp or redstone ore fails on a block without a lit state. The map colour was one value too ({@link #blockColor}).
     */
    public static BlockBehaviour.Properties copy(BlockBehaviour source) {
        BlockBehaviour.Properties p = answers(Materials1192.copied(org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.copyProperties(source), source));
        return source instanceof Block block ? p.mapColor(blockColor(block)).lightLevel(new OneLight(blockLight(block))) : p;
    }

    /** {@code properties.lightLevel(int)} (Forge {@code lightValue}). */
    public static BlockBehaviour.Properties lightLevel(BlockBehaviour.Properties properties, int light) {
        return properties.lightLevel(new OneLight(light));
    }

    /**
     * The field {@code block.materialColor}. LogBlock and BedBlock answered another colour for an upright log and the foot of a bed than this field held (the
     * bark, the wool): the two states 1.21.1 has as their default.
     */
    public static MapColor blockColor(Block block) {
        BlockState state = block.defaultBlockState();
        if (block instanceof net.minecraft.world.level.block.RotatedPillarBlock && state.hasProperty(BlockStateProperties.AXIS))
            state = state.setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        else if (block instanceof net.minecraft.world.level.block.BedBlock && state.hasProperty(BlockStateProperties.BED_PART))
            state = state.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD);
        else return block.defaultMapColor();
        return state.getMapColor(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    // 1.15's own answers (1.16 moved them into the block's properties)

    public static boolean isRedstoneConductor(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        Boolean own = overridden(block, "isRedstoneConductor", state, level, pos);
        return own != null ? own : superRedstoneConductor(block, state, level, pos);
    }

    public static boolean superRedstoneConductor(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        Boolean own = classConductor(block);
        if (own != null) return own;
        return Materials1192.getMaterial(state).isSolidBlocking() && state.isCollisionShapeFullBlock(level, pos) && !state.isSignalSource();
    }

    public static boolean isSuffocating(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        Boolean own = overridden(block, "isSuffocating", state, level, pos);
        return own != null ? own : superSuffocating(block, state, level, pos);
    }

    public static boolean superSuffocating(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        Boolean own = classSuffocating(block, state);
        if (own != null) return own;
        return Materials1192.material((Block) block).blocksMotion() && state.isCollisionShapeFullBlock(level, pos);
    }

    /** 1.15.2's body asks the state whether it suffocates, that is the state's own block (1.14.4 had one method, of that name, with {@link #isSuffocating}'s body). */
    public static boolean isViewBlocking(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        Boolean own = overridden(block, "isViewBlocking", state, level, pos);
        return own != null ? own : superViewBlocking(block, state, level, pos);
    }

    public static boolean superViewBlocking(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        return classViewBlocking(block) || isSuffocating(state.getBlock(), state, level, pos);
    }

    public static boolean isValidSpawn(Block block, BlockState state, BlockGetter level, BlockPos pos, EntityType<?> type) {
        MethodHandle own = override(block.getClass(), "isValidSpawn", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class, EntityType.class);
        try {
            return own != null ? (boolean) own.invokeExact(block, state, level, pos, type) : superValidSpawn(block, state, level, pos, type);
        } catch (Throwable t) {
            throw Blocks1152.<RuntimeException>sneaky(t);
        }
    }

    public static boolean superValidSpawn(Object block, BlockState state, BlockGetter level, BlockPos pos, EntityType<?> type) {
        Boolean own = classSpawn(block, type);
        if (own != null) return own;
        return state.isFaceSturdy(level, pos, Direction.UP) && blockLight((Block) block) < 14;
    }

    /** 1.15.2: magma alone is drawn at full brightness (1.14.4's magma answered that light from {@code getLightColor}). */
    public static boolean superEmissiveRendering(Object block, BlockState state) {
        return block instanceof MagmaBlock;
    }

    /** Asked of the block, not the state's: a mod's slab asks its full block with its own state from its own override. */
    static boolean emissiveRendering(Block block, BlockState state) {
        MethodHandle own = override(block.getClass(), "emissiveRendering", boolean.class, BlockState.class);
        try {
            if (own != null) return (boolean) own.invokeExact(block, state);
        } catch (Throwable t) {
            throw Blocks1152.<RuntimeException>sneaky(t);
        }
        return block instanceof MagmaBlock;
    }

    public static boolean hasPostProcess(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        Boolean own = overridden(block, "hasPostProcess", state, level, pos);
        return own != null ? own : superHasPostProcess(block, state, level, pos);
    }

    public static boolean superHasPostProcess(Object block, BlockState state, BlockGetter level, BlockPos pos) {
        return block instanceof MagmaBlock || block instanceof MushroomBlock;
    }

    public static int getLightEmission(Block block, BlockState state) {
        if (state.getBlock() == block) return state.lightEmission;
        MethodHandle own = override(block.getClass(), "getLightEmission", int.class, BlockState.class);
        if (own == null) return superLightEmission(block, state);
        try {
            return (int) own.invokeExact(block, state);
        } catch (Throwable t) {
            throw Blocks1152.<RuntimeException>sneaky(t);
        }
    }

    public static int superLightEmission(Object block, BlockState state) {
        return classLight((Block) block, state, blockLight((Block) block));
    }

    /** The post hook of 1.15's {@code new LogBlock(topColor, properties)} ({@code RotatedPillarBlock} since 1.16): an upright log shows its top colour on maps. */
    public static void logTop(Object log, Object topColor) {
        if (!(topColor instanceof MapColor color)) return;
        for (BlockState state : ((Block) log).getStateDefinition().getPossibleStates()) {
            if (state.hasProperty(RotatedPillarBlock.AXIS) && state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y) state.mapColor = color;
        }
    }

    /**
     * What a 1.15 block answered by overriding a method that 1.16 made a block property: its material, whether it conducts redstone, suffocates, lets mobs spawn, is
     * drawn at full brightness, is worked on after its chunk's features (fluids, light), its light and its hardness. The loader ({@code BlockOverrides1152Pass}) calls this at the end of the constructors of a class declaring such an override;
     * the block's states then ask the override. Light and hardness are numbers of the state in 1.21.1, read once here (a hardness depending on the
     * position keeps the answer it gives without a world).
     */
    public static void overrides(Object self) {
        Block block = (Block) self;
        MethodHandle conductor = find(block, "isRedstoneConductor", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class);
        MethodHandle suffocating = find(block, "isSuffocating", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class);
        MethodHandle view = find(block, "isViewBlocking", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class);
        MethodHandle light = find(block, "getLightEmission", int.class, BlockState.class);
        MethodHandle hardness = find(block, "getDestroySpeed", float.class, BlockState.class, BlockGetter.class, BlockPos.class);
        MethodHandle spawn = find(block, "isValidSpawn", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class, EntityType.class);
        MethodHandle glows = find(block, "emissiveRendering", boolean.class, BlockState.class);
        MethodHandle after = find(block, "hasPostProcess", boolean.class, BlockState.class, BlockGetter.class, BlockPos.class);
        materials(block, Materials1192::setStateMaterial);
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            if (conductor != null) state.isRedstoneConductor = (s, level, pos) -> ask(conductor, s, level, pos);
            if (suffocating != null) {
                state.isSuffocating = (s, level, pos) -> ask(suffocating, s, level, pos);
                state.isViewBlocking = state.isSuffocating;
            }
            if (after != null) state.hasPostProcess = (s, level, pos) -> ask(after, s, level, pos);
            if (glows != null) state.emissiveRendering = (s, level, pos) -> {
                try {
                    return (boolean) glows.invoke(s);
                } catch (Throwable t) {
                    throw Blocks1152.<RuntimeException>sneaky(t);
                }
            };
            if (view != null) state.isViewBlocking = (s, level, pos) -> ask(view, s, level, pos);
            try {
                if (light != null) state.lightEmission = (int) light.invoke(state);
                if (hardness != null) state.destroySpeed = (float) hardness.invoke(state, (BlockGetter) EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            } catch (Throwable t) {
                LOG.debug("1.15.2 block {}: light or hardness of {} needs a world, kept from its properties", block.getClass().getName(), state, t);
            }
        }
        if (spawn != null) {
            BlockBehaviour.StateArgumentPredicate<EntityType<?>> before = block.properties().isValidSpawn;   // the properties object may be shared by blocks
            block.properties().isValidSpawn = (s, level, pos, type) -> {
                if (s.getBlock() != block) return before.test(s, level, pos, type);
                try {
                    return (boolean) spawn.invoke(s, level, pos, type);
                } catch (Throwable t) {
                    throw Blocks1152.<RuntimeException>sneaky(t);
                }
            };
        }
    }

    /** 1.15's {@code state.getMaterial()} asked the block's {@code getMaterial(state)}: a state for which an override answers another material takes that one. */
    static void materials(Block block, java.util.function.BiConsumer<BlockState, LegacyMaterial1192> set) {
        MethodHandle own = find(block, "getMaterial", LegacyMaterial1192.class, BlockState.class);
        if (own == null) return;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            LegacyMaterial1192 material;
            try {
                material = (LegacyMaterial1192) own.invoke(state);
            } catch (Throwable t) {
                LOG.debug("1.15.2 block {}: no material of {} yet, kept from its properties", block.getClass().getName(), state, t);
                continue;
            }
            if (material != null && material != Materials1192.getMaterial(state)) set.accept(state, material);
        }
    }

    private static boolean ask(MethodHandle override, BlockState state, BlockGetter level, BlockPos pos) {
        try {
            return (boolean) override.invoke(state, level, pos);
        } catch (Throwable t) {
            throw Blocks1152.<RuntimeException>sneaky(t);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }

    /**
     * Per block class, the override found for each question ({@link #override}); empty when no class below the game's declares one. Questions come for every
     * block drawn or walked on, and the search goes through the class and all its super classes. A question's name stands for its signature too.
     */
    private static final ClassValue<java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<MethodHandle>>> OVERRIDES = new ClassValue<>() {
        @Override
        protected java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<MethodHandle>> computeValue(Class<?> type) {
            return new java.util.concurrent.ConcurrentHashMap<>();
        }
    };

    /** The override a mod class of the block declares, {@code (Block, types...) result}; null when no class below the game's declares it. */
    static MethodHandle override(Class<?> type, String name, Class<?> result, Class<?>... types) {
        var known = OVERRIDES.get(type);
        java.util.Optional<MethodHandle> own = known.get(name);
        if (own == null) {
            OwnMethods1201.Own found = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, name, result, types);
            own = found == null ? java.util.Optional.empty()
                    : java.util.Optional.of(found.handle().asType(java.lang.invoke.MethodType.methodType(result, types).insertParameterTypes(0, Block.class)));
            known.put(name, own);
        }
        return own.orElse(null);
    }

    /** {@link #override} bound to the block. */
    private static MethodHandle find(Block block, String name, Class<?> result, Class<?>... types) {
        MethodHandle own = override(block.getClass(), name, result, types);
        return own == null ? null : own.bindTo(block);
    }

    /** The collision context 1.16 added to {@code state.getVisualShape(level, pos)}: nobody's. */
    public static net.minecraft.world.phys.shapes.CollisionContext noContext() {
        return net.minecraft.world.phys.shapes.CollisionContext.empty();
    }

    /** 1.15's {@code properties.materialColor} was the color itself, 1.21.1's is a function of the state (one that needs the state answers NONE here). */
    public static net.minecraft.world.level.material.MapColor propertiesColor(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        try {
            return properties.mapColor.apply(null);
        } catch (NullPointerException perState) {
            return net.minecraft.world.level.material.MapColor.NONE;
        }
    }

    public static void setPropertiesColor(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties, net.minecraft.world.level.material.MapColor color) {
        properties.mapColor = state -> color;
    }

    /** 1.15's {@code properties.lightEmission}, a number; 1.21.1 asks a function of the state (0 for one that needs the state). */
    public static int propertiesLight(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        if (properties.lightEmission instanceof OneLight one) return one.number;
        try {
            return properties.lightEmission.applyAsInt(null);
        } catch (NullPointerException perState) {
            return 0;
        }
    }

    public static void setPropertiesLight(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties, int light) {
        properties.lightEmission = new OneLight(light);
    }

    /** 1.15's {@code state.spawnAfterBreak(level, pos, tool)} (the level is a server's; 1.19 added whether experience drops, which it did). */
    public static void spawnAfterBreak(BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.item.ItemStack tool) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) state.spawnAfterBreak(server, pos, tool, true);
    }

    /** 1.15's {@code level.containsMaterial(box, material)}. */
    public static boolean containsMaterial(net.minecraft.world.level.Level level, net.minecraft.world.phys.AABB box, LegacyMaterial1192 material) {
        return net.minecraft.core.BlockPos.betweenClosedStream(net.minecraft.util.Mth.floor(box.minX), net.minecraft.util.Mth.floor(box.minY),
                net.minecraft.util.Mth.floor(box.minZ), net.minecraft.util.Mth.ceil(box.maxX) - 1, net.minecraft.util.Mth.ceil(box.maxY) - 1,
                net.minecraft.util.Mth.ceil(box.maxZ) - 1).anyMatch(pos -> org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.getMaterial(level.getBlockState(pos)) == material);
    }

    /** Forge 31's {@code BlockSnapshot.getBlockSnapshot(level, pos)}. */
    public static net.neoforged.neoforge.common.util.BlockSnapshot blockSnapshot(net.minecraft.world.level.LevelAccessor accessor, net.minecraft.core.BlockPos pos) {
        net.minecraft.world.level.Level level = accessor instanceof net.minecraft.world.level.Level l ? l : Misc1152.level(accessor);
        return net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(), accessor, pos);
    }

    /** Forge 31's {@code ForgeHooks.onRightClickBlock(player, hand, pos, face)}: the hit is the middle of that face's block. */
    public static net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock onRightClickBlock(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction face) {
        return net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(player, hand, pos,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), face, pos, false));
    }

    /** 1.15's {@code inventory.canDestroy(state)}: the held item gets the block's drops. */
    public static boolean canDestroy(net.minecraft.world.entity.player.Inventory inventory, BlockState state) {
        return !state.requiresCorrectToolForDrops() || inventory.getSelected().isCorrectToolForDrops(state);
    }

    /** Forge 31's {@code ForgeEventFactory.fireBlockHarvesting(...)}: the harvest event is not posted ({@link LegacyHarvestDrops1152}), the chance stays. */
    public static float harvestChance(net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> drops, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, BlockState state, int fortune, float dropChance, boolean silkTouch, net.minecraft.world.entity.player.Player player) {
        return dropChance;
    }

    /** {@code state.onProjectileHit(level, state, hit, entity)}: 1.16 types the entity as a projectile, the only kind that hits. */
    public static void onProjectileHit(BlockState receiver, net.minecraft.world.level.Level level, BlockState state, net.minecraft.world.phys.BlockHitResult hit,
                                       net.minecraft.world.entity.Entity entity) {
        if (entity instanceof net.minecraft.world.entity.projectile.Projectile p) receiver.onProjectileHit(level, state, hit, p);
    }

    /** Built on first use: no Minecraft class in this helper's own initialiser. */
    private static final class Supers {
        static final java.lang.invoke.MethodType HIT = java.lang.invoke.MethodType.methodType(void.class, net.minecraft.world.level.Level.class, BlockState.class,
                net.minecraft.world.phys.BlockHitResult.class, net.minecraft.world.entity.projectile.Projectile.class);
        static final java.lang.invoke.MethodType BROKEN = java.lang.invoke.MethodType.methodType(void.class, BlockState.class, net.minecraft.server.level.ServerLevel.class,
                BlockPos.class, net.minecraft.world.item.ItemStack.class, boolean.class);
    }

    private static MethodHandle superOf(Object block, String key, String name, java.lang.invoke.MethodType type) {
        return SuperCalls.superMethod(block, SuperCalls.superCaller(block, key), name, type);
    }

    private static RuntimeException thrown(Throwable t) {
        if (t instanceof Error e) throw e;
        return t instanceof RuntimeException r ? r : new IllegalStateException(t);
    }

    /** {@code super.onProjectileHit(...)}: nothing in {@code Block}; a bell rings, TNT is lit, a target tells how well it was hit. */
    public static void superOnProjectileHit(Object block, net.minecraft.world.level.Level level, BlockState state, net.minecraft.world.phys.BlockHitResult hit,
                                            net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof net.minecraft.world.entity.projectile.Projectile projectile)) return;
        MethodHandle parents = superOf(block, "onProjectileHit(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;"
                + "Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/entity/Entity;)V", "onProjectileHit", Supers.HIT);
        if (parents == null) return;
        try {
            parents.invokeExact(level, state, hit, projectile);
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    /** {@code super.spawnAfterBreak(state, level, pos, tool)}: nothing in {@code Block}; an infested block lets its silverfish out. Only the server breaks blocks. */
    public static void superSpawnAfterBreak(Object block, BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.item.ItemStack tool) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return;
        MethodHandle parents = superOf(block, "spawnAfterBreak(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;"
                + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V", "spawnAfterBreak", Supers.BROKEN);
        if (parents == null) return;
        try {
            parents.invokeExact(state, server, pos, tool, true);
        } catch (Throwable t) {
            throw thrown(t);
        }
    }
}
