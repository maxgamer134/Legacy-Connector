package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * Block entities of Forge 1.16.5 mods (forward stage A1, docs/wiki/Legacy-1.16.5.md).
 *
 * <p>Until 1.16 a block entity was made without a place: {@code new MyTile()} called {@code super(TYPE)}, the world set its level and position afterwards
 * ({@code setLevelAndPosition}) and {@code getBlockState()} read the block from the level when first asked. Since 1.17 the constructor takes the position
 * and the block state ({@code BlockEntity(type, pos, state)}) and the type's factory receives both. The stage keeps the mods' constructors as they are and
 * hands the position and state over beside them:</p>
 * <ul>
 *   <li>every place that makes a block entity for a known position (the type's factory from {@link #builder}, the {@code newBlockEntity(pos, state)} that the
 *       stage gives a mod's block, {@link #create}) first {@link #next records} the position and state for this thread;</li>
 *   <li>the legacy {@code super(TYPE)} call (and {@code new ChestBlockEntity()} and the like) becomes the 1.17 constructor with {@link #pos} and
 *       {@link #state}, which take what was recorded; with nothing recorded (a block entity made for an item renderer, say) the origin and a state of one of
 *       the type's blocks stand in, as the block entity gets its real place when the world adds it;</li>
 *   <li>{@code load(BlockState, CompoundTag)} overrides are called from 1.21.1's {@code loadAdditional} with the block entity's own state
 *       ({@link #blockState}).</li>
 * </ul>
 * <p>Ticking: a 1.16 block entity ticked by implementing {@code ITickableTileEntity}; 1.17 asks the block for a ticker. The interface becomes
 * {@link TickableBlockEntity1165}, and a block that returns no ticker gets {@link #TICKER} for such a block entity (LevelChunk mixin).</p>
 */
public final class BlockEntity1165 {
    private BlockEntity1165() {}

    private record Place(BlockPos pos, BlockState state) {}

    private static final ThreadLocal<Place> NEXT = new ThreadLocal<>();

    /** Records the position and state of the block entity about to be made on this thread. */
    public static void next(BlockPos pos, BlockState state) {
        NEXT.set(new Place(pos == null ? BlockPos.ZERO : pos.immutable(), state));
    }

    /** Forgets the recorded place (a factory that made no block entity), and answers {@code made}. */
    public static BlockEntity done(BlockEntity made) {
        NEXT.remove();
        return made;
    }

    /** The position for the legacy constructor: the recorded one, else the origin. Asked before {@link #state}, which consumes the record. */
    public static BlockPos pos(Object typeOrClass) {
        Place p = NEXT.get();
        return p != null ? p.pos() : BlockPos.ZERO;
    }

    /**
     * The block state for the legacy constructor: the recorded one when the type accepts it, else the default state of one of the type's blocks (1.21.1's
     * constructor refuses a state the type does not list), else air. {@code typeOrClass} is the constructor's type argument, or the vanilla block entity
     * class being made when the constructor has none ({@code new ChestBlockEntity()}: its type is found among {@code BlockEntityType}'s constants).
     * Consumes the record.
     */
    public static BlockState state(Object typeOrClass) {
        Place p = NEXT.get();
        NEXT.remove();
        BlockEntityType<?> type = typeOrClass instanceof BlockEntityType<?> t ? t : typeOrClass instanceof Class<?> c ? typeOf(c) : null;
        if (p != null && p.state() != null && (type == null || type.isValid(p.state()))) return p.state();
        if (type != null) {
            for (Block b : type.getValidBlocks()) return b.defaultBlockState();
        }
        return p != null && p.state() != null ? p.state() : Blocks.AIR.defaultBlockState();
    }

    private static final java.util.Map<Class<?>, BlockEntityType<?>> VANILLA_TYPES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The vanilla type whose constant in {@code BlockEntityType} is declared for exactly this block entity class ({@code BlockEntityType<ChestBlockEntity> CHEST}). */
    static BlockEntityType<?> typeOf(Class<?> beClass) {
        BlockEntityType<?> known = VANILLA_TYPES.get(beClass);
        if (known != null) return known;
        for (java.lang.reflect.Field f : BlockEntityType.class.getFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType() != BlockEntityType.class) continue;
            if (f.getGenericType() instanceof java.lang.reflect.ParameterizedType pt && pt.getActualTypeArguments()[0] == beClass) {
                try {
                    BlockEntityType<?> t = (BlockEntityType<?>) f.get(null);
                    VANILLA_TYPES.put(beClass, t);
                    return t;
                } catch (IllegalAccessException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /** {@code BlockEntityType.Builder.of(Supplier, Block...)}: the supplier becomes a 1.17 factory that records the place before it runs. */
    public static <T extends BlockEntity> BlockEntityType.Builder<T> builder(Supplier<? extends T> supplier, Block... blocks) {
        return BlockEntityType.Builder.of((pos, state) -> {
            next(pos, state);
            try {
                return supplier.get();
            } finally {
                NEXT.remove();
            }
        }, blocks);
    }

    /** {@code new BlockEntityType(supplier, blocks, dataType)}: the supplier as a 1.17 factory, as {@link #builder} makes it. */
    public static <T extends BlockEntity> BlockEntityType.BlockEntitySupplier<T> factory(Supplier<? extends T> supplier) {
        return (pos, state) -> {
            next(pos, state);
            try {
                return supplier.get();
            } finally {
                NEXT.remove();
            }
        };
    }

    /** {@code type.create()}: a block entity without a place yet (origin and a state of the type's first block; the world sets the real one). */
    public static BlockEntity create(BlockEntityType<?> type) {
        BlockState state = state((Object) type);
        return type.create(BlockPos.ZERO, state);
    }

    /** Bridge argument of {@code load(BlockState, CompoundTag)}: the block entity's own state. */
    public static BlockState blockState(Object blockEntity) {
        return ((BlockEntity) blockEntity).getBlockState();
    }

    /** {@code BlockEntity.setLevelAndPosition(level, pos)}: the level, and the position (fixed at construction since 1.17; opened by the layer's access transformer). */
    public static void setLevelAndPosition(BlockEntity be, Level level, BlockPos pos) {
        be.setLevel(level);
        if (pos != null && !pos.equals(be.getBlockPos())) be.worldPosition = pos.immutable();
    }

    /** The registry access a 1.21.1 load needs ({@code super.load(state, tag)} became {@code super.loadAdditional(tag, provider)}). */
    public static HolderLookup.Provider provider(BlockEntity be) {
        Level level = be.getLevel();
        return level != null ? level.registryAccess() : MigrateContext.provider();
    }

    /** {@code be.load(state, tag)} called from outside: 1.21.1's public load (the state is the block entity's own since 1.17). */
    public static void load(BlockEntity be, BlockState state, CompoundTag tag) {
        be.loadWithComponents(tag, provider(be));
    }

    /** The ticker of a legacy ticking block entity whose block supplies none. */
    public static final BlockEntityTicker<BlockEntity> TICKER = (level, pos, state, be) -> {
        if (be instanceof TickableBlockEntity1165 t) t.tick();
    };

    /** The ticker the block gives, or {@link #TICKER} for a legacy ticking block entity when the block gives none. */
    @SuppressWarnings("unchecked")
    public static <T extends BlockEntity> BlockEntityTicker<T> tickerFor(BlockEntityTicker<T> fromBlock, BlockEntity be) {
        if (fromBlock != null || !(be instanceof TickableBlockEntity1165)) return fromBlock;
        return (BlockEntityTicker<T>) TICKER;
    }

    /** {@code be.handleUpdateTag(state, tag)}: 1.21.1 reads it with the registries (the state is the block entity's own since 1.17). */
    public static void handleUpdateTag(BlockEntity be, BlockState state, CompoundTag tag) {
        be.handleUpdateTag(tag, provider(be));
    }

    /** {@code BlockEntity.loadStatic(state, tag)}: the place comes from the tag since 1.17. */
    public static BlockEntity loadStatic(BlockState state, CompoundTag tag) {
        return BlockEntity.loadStatic(BlockEntity.getPosFromTag(tag), state, tag, MigrateContext.provider());
    }

    /** {@code be.getUpdatePacket()} called from outside: 1.21.1 types it as any packet; a 1.16 caller expects the block entity data packet. */
    public static net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket updatePacket(BlockEntity be) {
        return be.getUpdatePacket() instanceof net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket p ? p : null;
    }

    /** {@code super.getUpdatePacket()} of a 1.16 block entity: 1.16's own answered none. */
    public static net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket noUpdatePacket(Object be) {
        return null;
    }
}
