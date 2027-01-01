package org.kylebeep.legacyconnector.v1_7_10.bridge;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongPredicate;
import java.util.function.DoubleSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.kylebeep.legacyconnector.core.WorldRuns;

/**
 * The chance ticks that ended what nothing else ended. A mod puts down a pressed button by number and metadata (a frame that carries it, a structure it
 * builds), and no scheduled tick comes with it. Up to 1.7.10 that did not matter: the game's buttons, pressure plates, tripwires, tripwire hooks, detector
 * rails and redstone torches asked for random ticks too ({@code setTickRandomly(true)} in their constructors, 1.4.7 to 1.7.10), and those ran the same
 * {@code updateTick} that lets the button out. 1.8 made their {@code randomTick} empty, so today such a button stays in, and gives its signal, for good.
 *
 * <p>A place a 1.7.10 or older mod writes such a state to is remembered with the level, and gets that one update with the chance a random tick has (the
 * {@code randomTickSpeed} rule, 3 as in 1.7.10). It is no scheduled tick with a long delay: the game keeps one scheduled tick for a block and place, so the one of
 * the button's next press would be refused. Blocks the game or a player put into such a state are left alone, and so are mods of 1.8 and later.</p>
 */
public final class ChanceTicks1710 {
    private static final String FILE = "legacyconnector_chance_ticks";

    private ChanceTicks1710() {}

    /** The places of one level, saved with it. */
    static final class Places extends SavedData {
        final LongLinkedOpenHashSet at = new LongLinkedOpenHashSet();

        static Places read(CompoundTag tag, HolderLookup.Provider registries) {
            Places places = new Places();
            for (long p : tag.getLongArray("at")) places.at.add(p);
            return places;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLongArray("at", at.toLongArray());
            return tag;
        }
    }

    /** What an update needs of its level. */
    interface World {
        BlockState at(BlockPos pos);

        boolean scheduled(BlockPos pos, Block block);

        void update(BlockPos pos, BlockState state);
    }

    /** Whether the block waits for an update in this state; a redstone torch may always be wrong about the power beside it. */
    static boolean waits(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof ButtonBlock || block instanceof TripWireBlock || block instanceof DetectorRailBlock) return state.getValue(BlockStateProperties.POWERED);
        if (block instanceof TripWireHookBlock) return state.getValue(BlockStateProperties.POWERED) || state.getValue(BlockStateProperties.ATTACHED);
        if (block instanceof BasePressurePlateBlock) {
            return state.hasProperty(BlockStateProperties.POWER) ? state.getValue(BlockStateProperties.POWER) > 0
                    : state.hasProperty(BlockStateProperties.POWERED) && state.getValue(BlockStateProperties.POWERED);
        }
        return block instanceof RedstoneTorchBlock;
    }

    /** A mod wrote this state (not while land is made: what the game's own blocks wait for there is the chunk's matter). */
    public static void wrote(LevelAccessor level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server) || !waits(state) || !server.getServer().isSameThread()) return;
        Places places = SavedDataFiles.open(server.getDataStorage(), factory(), FILE);
        if (places.at.add(pos.asLong())) places.setDirty();
    }

    private static SavedData.Factory<Places> factory() {
        return new SavedData.Factory<>(Places::new, Places::read, null);
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level && WorldRuns.now(level)) tick(level);
        });
    }

    private static void tick(ServerLevel level) {
        Places places = SavedDataFiles.open(level.getDataStorage(), factory(), FILE);
        if (places.at.isEmpty()) return;
        boolean gone = pass(places.at, chunk -> level.shouldTickBlocksAt(chunk), () -> level.random.nextDouble(), chance(level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING)),
                new World() {
                    @Override
                    public BlockState at(BlockPos pos) {
                        return level.getBlockState(pos);
                    }

                    @Override
                    public boolean scheduled(BlockPos pos, Block block) {
                        return level.getBlockTicks().hasScheduledTick(pos, block);
                    }

                    @Override
                    public void update(BlockPos pos, BlockState state) {
                        state.tick(level, pos, level.random);
                    }
                });
        if (gone) places.setDirty();
    }

    /** The chance of one block in a tick: {@code speed} draws from the 4096 places of its section. */
    static double chance(int speed) {
        return speed <= 0 ? 0 : 1 - Math.pow(4095 / 4096D, speed);
    }

    /** One tick for all places; true when one of them is settled. */
    static boolean pass(LongLinkedOpenHashSet at, LongPredicate ticks, DoubleSupplier random, double chance, World world) {
        boolean gone = false;
        for (long place : at.toLongArray()) { // an update may write a place itself
            BlockPos pos = BlockPos.of(place);
            if (!ticks.test(ChunkPos.asLong(pos))) continue;
            BlockState state = world.at(pos);
            if (waits(state) && !world.scheduled(pos, state.getBlock())) {
                if (random.getAsDouble() >= chance) continue;
                at.remove(place);
                world.update(pos, state);
            } else {
                at.remove(place); // let out, gone, or its own update is on the way
            }
            gone = true;
        }
        return gone;
    }
}
