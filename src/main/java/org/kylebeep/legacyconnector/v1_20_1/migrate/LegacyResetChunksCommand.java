package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StaticCache2D;
import net.minecraft.util.thread.ProcessorMailbox;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Vanilla's {@code ResetChunksCommand} up to 1.20.1, which a mod registers next to its own commands (Minecraft itself only did in debug builds) and 1.21.1
 * no longer has: {@code /resetchunks [range 0-5] [skipOldChunks]} empties the loaded chunks around the caller and generates them again in place.
 */
public final class LegacyResetChunksCommand {
    private LegacyResetChunksCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("resetchunks").requires(s -> s.hasPermission(2)).executes(c -> reset(c.getSource(), 0, true))
                .then(Commands.argument("range", IntegerArgumentType.integer(0, 5)).executes(c -> reset(c.getSource(), IntegerArgumentType.getInteger(c, "range"), true))
                        .then(Commands.argument("skipOldChunks", BoolArgumentType.bool()).executes(c -> reset(c.getSource(), IntegerArgumentType.getInteger(c, "range"),
                                BoolArgumentType.getBool(c, "skipOldChunks"))))));
    }

    private static int reset(CommandSourceStack source, int range, boolean skipOldChunks) {
        ServerLevel level = source.getLevel();
        ServerChunkCache chunks = level.getChunkSource();
        ChunkPos middle = new ChunkPos(BlockPos.containing(source.getPosition()));
        eachBlock(level, middle, range, skipOldChunks, pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 16));

        WorldGenContext context = new WorldGenContext(level, chunks.getGenerator(), level.getStructureManager(), chunks.getLightEngine(), null);
        ProcessorMailbox<Runnable> worker = ProcessorMailbox.create(Util.backgroundExecutor(), "worldgen-resetchunks");
        long start = System.currentTimeMillis();
        int count = (range * 2 + 1) * (range * 2 + 1);
        // not a constant: a mod may name this class before Minecraft's own may load
        List<ChunkStatus> stages = List.of(ChunkStatus.BIOMES, ChunkStatus.NOISE, ChunkStatus.SURFACE, ChunkStatus.CARVERS, ChunkStatus.FEATURES,
                ChunkStatus.INITIALIZE_LIGHT);
        for (ChunkStatus status : stages) {
            ChunkStep step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(status);
            CompletableFuture<?> done = CompletableFuture.runAsync(() -> {}, worker::tell);
            for (LevelChunk chunk : loaded(level, middle, range, skipOldChunks)) {
                // the neighbours are looked up (and generated as far as the stage needs them) here, on the server's thread
                StaticCache2D<GenerationChunkHolder> around = around(chunks, chunk.getPos(), step);
                ChunkAccess written = around.get(chunk.getPos().x, chunk.getPos().z).getChunkIfPresentUnchecked(status);
                done = done.thenComposeAsync(x -> step.apply(context, around, written).thenAccept(made -> {
                    if (status == ChunkStatus.NOISE) Heightmap.primeHeightmaps(made, ChunkStatus.FULL.heightmapsAfter());
                }), worker::tell);
            }
            source.getServer().managedBlock(done::isDone);
            done.join(); // a generator that failed: the command reports it, as a crash of the worker alone would leave the chunks half made in silence
        }
        eachBlock(level, middle, range, skipOldChunks, chunks::blockChanged);
        long took = System.currentTimeMillis() - start;
        source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "%d chunks have been reset. This took %d ms for %d chunks, or %02f ms per chunk", count, took,
                count, (float) took / count)), true);
        return 1;
    }

    private static List<LevelChunk> loaded(ServerLevel level, ChunkPos middle, int range, boolean skipOldChunks) {
        List<LevelChunk> out = new java.util.ArrayList<>();
        for (int z = middle.z - range; z <= middle.z + range; z++) {
            for (int x = middle.x - range; x <= middle.x + range; x++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk != null && (!skipOldChunks || !chunk.isOldNoiseGeneration())) out.add(chunk);
            }
        }
        return out;
    }

    private static void eachBlock(ServerLevel level, ChunkPos middle, int range, boolean skipOldChunks, Consumer<BlockPos> action) {
        for (LevelChunk chunk : loaded(level, middle, range, skipOldChunks)) {
            ChunkPos p = chunk.getPos();
            for (BlockPos pos : BlockPos.betweenClosed(p.getMinBlockX(), level.getMinBuildHeight(), p.getMinBlockZ(), p.getMaxBlockX(), level.getMaxBuildHeight() - 1,
                    p.getMaxBlockZ())) action.accept(pos);
        }
    }

    /** The chunks a stage may read around {@code middle}: finished ones open to writing, as a stage writes into unfinished ones. */
    private static StaticCache2D<GenerationChunkHolder> around(ServerChunkCache chunks, ChunkPos middle, ChunkStep step) {
        var needs = step.directDependencies();
        return StaticCache2D.create(middle.x, middle.z, Math.max(1, needs.getRadius()), (x, z) -> {
            ChunkStatus status = needs.get(Math.min(middle.getChessboardDistance(x, z), needs.size() - 1));
            return new Finished(writable(chunks.getChunk(x, z, status, true)));
        });
    }

    static ChunkAccess writable(ChunkAccess chunk) {
        if (chunk instanceof ImposterProtoChunk imposter) return new ImposterProtoChunk(imposter.getWrapped(), true);
        return chunk instanceof LevelChunk level ? new ImposterProtoChunk(level, true) : chunk;
    }

    /** 1.21.1's stages ask holders for the chunks 1.20.1 gave them as a list. */
    static final class Finished extends GenerationChunkHolder {
        private final ChunkAccess chunk;

        Finished(ChunkAccess chunk) {
            super(chunk.getPos());
            this.chunk = chunk;
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
            return chunk;
        }

        @Override
        public ChunkAccess getChunkIfPresent(ChunkStatus status) {
            return chunk;
        }

        @Override
        public ChunkAccess getLatestChunk() {
            return chunk;
        }

        @Override
        public ChunkStatus getPersistedStatus() {
            return chunk.getPersistedStatus();
        }

        @Override
        public int getTicketLevel() {
            return 33; // FullChunkStatus.FULL
        }

        @Override
        public int getQueueLevel() {
            return 33;
        }
    }
}
