package org.kylebeep.legacyconnector.v1_20_1;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.kylebeep.legacyconnector.core.flags.SelfTests;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development check ({@code -Dlegacyconnector.entitySelfTest=true}, parts {@code blocks} and {@code entities}) for the mods hosted in place
 * (1.13.2 to 1.20.1), whose content is ordinary game content that the 1.7.10 and 1.12.2 self tests do not look at. Each block is placed high above
 * spawn, saved and loaded, ticked, right-clicked by a fake player and broken; each entity is made, saved, loaded, spawned and ticked. One at a time
 * and with the test calling the ticks itself, so what a mod throws is reported under the name of its block or entity instead of stopping the server.
 */
public final class SelfTest1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/InPlaceTest");
    private static final int TICKS = 20;
    /** Below the grids of the other self tests, which start 60 below the build limit. */
    private static final int BELOW_LIMIT = 100;
    /** Spots for the blocks: rows of {@link #ROW} along x and z and {@link #LAYERS} layers, all under the other tests' grids and inside the spawn chunks. */
    static final int STEP = 6, ROW = 11, LAYERS = 4;

    private SelfTest1201() {}

    public static void register() {
        if (!SelfTests.on("blocks") && !SelfTests.on("entities")) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerStartedEvent e) -> {
            ServerLevel level = e.getServer().overworld();
            BlockPos at = level.getSharedSpawnPos().atY(level.getMaxBuildHeight() - BELOW_LIMIT);
            if (SelfTests.on("blocks")) blocks(level, at);
            if (SelfTests.on("entities")) {
                walkers(level);
                entities(level, at);
            }
        });
    }

    private static boolean ours(ResourceLocation id) {
        Set<String> mods = Forge1201Runtime.modIds();
        return mods.contains(id.getNamespace());
    }

    /**
     * A block's own spot. Everything here runs in one tick, and a mod may put a block back on the next one (a grave that only its owner may remove): on one
     * shared spot two such blocks replace each other without end. Used again from the start after {@code ROW * ROW * LAYERS} blocks.
     */
    static BlockPos spot(BlockPos at, int index) {
        int i = index % (ROW * ROW * LAYERS);
        return at.offset((i % ROW - ROW / 2) * STEP, i / (ROW * ROW) * STEP, (i / ROW % ROW - ROW / 2) * STEP);
    }

    private static void blocks(ServerLevel level, BlockPos at) {
        Map<String, String> problems = new TreeMap<>();
        List<String> gone = new ArrayList<>();
        int placed = 0;
        int blockEntities = 0;
        int tried = 0;
        FakePlayer player = FakePlayerFactory.getMinecraft(level);
        for (Block block : new ArrayList<>(BuiltInRegistries.BLOCK.stream().toList())) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!ours(id) || SelfTests.skips(id.toString())) continue;
            BlockPos pos = spot(at, tried++);
            player.moveTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() - 1.5, 0.0F, 0.0F);
            String step = "placing";
            try {
                clear(level, pos);
                BlockState state = block.defaultBlockState();
                level.setBlock(pos, state, Block.UPDATE_ALL);
                placed++;
                if (!level.getBlockState(pos).is(block)) {
                    // refused by its own support check, or it replaced itself at once
                    gone.add(id.toString());
                    continue;
                }
                placedBy(level, pos, player, block);
                BlockEntity tile = level.getBlockEntity(pos);
                if (tile != null) {
                    blockEntities++;
                    step = "saving the block entity";
                    CompoundTag saved = tile.saveWithFullMetadata(level.registryAccess());
                    step = "loading the block entity";
                    BlockEntity copy = tile.getType().create(pos, level.getBlockState(pos));
                    if (copy == null) problems.put(id.toString(), "its block entity type makes none for this block");
                    else copy.loadWithComponents(saved, level.registryAccess());
                    step = "ticking the block entity";
                    for (int i = 0; i < TICKS && level.getBlockEntity(pos) == tile; i++) tick(level, pos, tile);
                }
                step = "a random tick";
                if (level.getBlockState(pos).isRandomlyTicking()) level.getBlockState(pos).randomTick(level, pos, level.random);
                if (level.getBlockState(pos).is(block)) {
                    step = "a right click";
                    level.getBlockState(pos).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
                    player.closeContainer();
                }
                if (level.getBlockState(pos).is(block)) {
                    step = "its drops";
                    Block.getDrops(level.getBlockState(pos), level, pos, level.getBlockEntity(pos));
                    step = "breaking";
                    level.removeBlock(pos, false);
                }
            } catch (RuntimeException | LinkageError | AssertionError | StackOverflowError e) {
                problems.putIfAbsent(id.toString(), step + " threw " + describe(e));
            }
        }
        for (int i = 0; i < Math.min(tried, ROW * ROW * LAYERS); i++) {
            BlockPos pos = spot(at, i);
            clear(level, pos);
            level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // a line each, so a log cut down to the lines with a time keeps them
        problems.forEach((k, v) -> LOG.warn("In-place problem, {}: {}", k, v));
        if (!gone.isEmpty()) LOG.info("In-place blocks that did not stay on a bare stone block: {}", gone);
        LOG.info("IN-PLACE BLOCKS: {} placed, {} with a block entity, {} did not stay, {} with problems", placed, blockEntities, gone.size(), problems.size());
    }

    /** A mod looks the player who placed the block up by its id (an owner's name): the level knows the test's player meanwhile, as it knows a real one. */
    private static void placedBy(ServerLevel level, BlockPos pos, FakePlayer player, Block block) {
        List<net.minecraft.server.level.ServerPlayer> players = level.players();
        boolean added = !players.contains(player) && players.add(player);
        try {
            block.setPlacedBy(level, pos, level.getBlockState(pos), player, new ItemStack(block));
        } finally {
            if (added) players.remove(player);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> void tick(ServerLevel level, BlockPos pos, T tile) {
        BlockState state = level.getBlockState(pos);
        BlockEntityTicker<T> ticker = state.getTicker(level, (BlockEntityType<T>) tile.getType());
        if (ticker != null) ticker.tick(level, pos, state, tile);
    }

    /** Air around the spot on one stone block, and nothing lying or flying about. */
    private static void clear(ServerLevel level, BlockPos pos) {
        try {
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 3, 2))) {
                if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
            for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(pos).inflate(16.0))) e.discard();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Clearing the test spot threw {}", describe(e));
        }
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /**
     * True when a mod's own code met a null while it saved an entity this test made bare. A projectile or effect is only ever spawned by the mod, which gives
     * it an owner or an item first, and its save method counts on that. Creatures have spawn eggs and natural spawns, so for them it stays a problem.
     */
    static boolean unfinished(boolean creature, String step, Throwable t) {
        if (creature || !step.equals("saving")) return false;
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        if (!(root instanceof NullPointerException) || root.getStackTrace().length == 0) return false;
        String at = root.getStackTrace()[0].getClassName();
        for (String own : new String[] {"net.minecraft.", "net.neoforged.", "java.", "jdk.", "com.mojang.", "org.kylebeep.", "legacyconnector."}) {
            if (at.startsWith(own)) return false;
        }
        return true;
    }

    /**
     * Some ground 20 blocks below the entities' spot, out of reach of what they do there. A goal may look for any block that is not air around its entity: one
     * mod's picks a random block within 30 blocks for each place it may walk to, which any world ends at once, and which took minutes or
     * did not end where the spot's single block was the only one.
     */
    private static void ground(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-20, -20, -20), pos.offset(20, -20, 20))) level.setBlock(p, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /**
     * A mob and a player as the game makes them, asked for their step height: every move asks it, and a hook a mod has there (or an attribute it gave
     * every living entity) fails for the game's own entities too, which the walk over the mods' entities does not reach.
     */
    private static void walkers(ServerLevel level) {
        for (String who : List.of("minecraft:cow", "minecraft:player")) {
            try {
                net.minecraft.world.entity.LivingEntity walker = who.endsWith("player") ? FakePlayerFactory.getMinecraft(level) : EntityType.COW.create(level);
                walker.maxUpStep();
            } catch (RuntimeException | LinkageError | AssertionError | StackOverflowError e) {
                LOG.warn("In-place problem, {}: asking its step height threw {}", who, describe(e));
            }
        }
    }

    private static void entities(ServerLevel level, BlockPos pos) {
        Map<String, String> problems = new TreeMap<>();
        Map<String, String> unfinished = new TreeMap<>();
        int types = 0;
        int alive = 0;
        ground(level, pos, Blocks.STONE.defaultBlockState());
        for (EntityType<?> type : new ArrayList<>(BuiltInRegistries.ENTITY_TYPE.stream().toList())) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (!ours(id)) continue;
            types++;
            String step = "making it";
            boolean creature = false;
            try {
                clear(level, pos);
                Entity first = type.create(level);
                creature = first instanceof net.minecraft.world.entity.LivingEntity;
                if (first == null) {
                    problems.put(id.toString(), "create returned null");
                    continue;
                }
                first.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
                step = "its spawn";
                if (first instanceof Mob mob) mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.COMMAND, null);
                step = "saving";
                CompoundTag saved = first.saveWithoutId(new CompoundTag());
                step = "loading";
                Entity copy = type.create(level);
                if (copy == null) {
                    problems.put(id.toString(), "second create returned null");
                    continue;
                }
                copy.load(saved);
                step = "joining the level";
                level.addFreshEntity(copy);
                step = "ticking";
                for (int i = 0; i < TICKS && !copy.isRemoved(); i++) copy.tick();
                if (!copy.isRemoved()) alive++;
            } catch (RuntimeException | LinkageError | AssertionError | StackOverflowError e) {
                (unfinished(creature, step, e) ? unfinished : problems).putIfAbsent(id.toString(), step + " threw " + describe(e));
            }
        }
        clear(level, pos);
        level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        ground(level, pos, Blocks.AIR.defaultBlockState());
        // a line each, so a log cut down to the lines with a time keeps them
        problems.forEach((k, v) -> LOG.warn("In-place problem, {}: {}", k, v));
        unfinished.forEach((k, v) -> LOG.info("In-place entity not tested, {}: the mod sets what it saves when it spawns it ({})", k, v));
        LOG.info("IN-PLACE ENTITIES: {} types, {} still there after {} ticks, {} with problems, {} not tested", types, alive, TICKS, problems.size(), unfinished.size());
    }

    /** The root cause and the first frame outside the game and the JDK. */
    static String describe(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        for (StackTraceElement e : root.getStackTrace()) {
            String c = e.getClassName();
            if (c.startsWith("net.minecraft.") || c.startsWith("net.neoforged.") || c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("com.mojang.")
                    || c.startsWith("cpw.")) continue;
            return "at " + c + "." + e.getMethodName() + ":" + e.getLineNumber() + ": " + root;
        }
        return root.toString();
    }
}
