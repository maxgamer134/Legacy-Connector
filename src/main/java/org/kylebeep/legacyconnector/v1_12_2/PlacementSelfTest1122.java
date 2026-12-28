package org.kylebeep.legacyconnector.v1_12_2;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development check ({@code -Dlegacyconnector.entitySelfTest=true}): a fake player places every item of the 1.12.2 mods that is an ItemBlock on a
 * stone block with {@code useOn} (the way a right click does) and the result is logged as "1.12.2 item placement: N of M placed, failing: ...".
 * What refuses the stone is tried where plants grow, then in deep water, on a wall and under a ceiling: a block that asks for such a place in 1.12.2 is no
 * fault there, and one that is refused everywhere is. Last come the full blocks of the item's own mod, below, above and beside: some plants grow on
 * nothing else. The log names the ground that took such an item, so one that suddenly needs it shows.
 * What an item built is put back before the next one, over several ticks: a mod with sixty blocks that build a city each used to place them all in one
 * tick at one spot, and ran out of memory. An item that writes more than {@link #MAX_WRITES} blocks is stopped there and listed; one that does not
 * return is named in the log while it hangs.
 */
public final class PlacementSelfTest1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/PlacementTest");
    private static int ticks = -1;
    private static Run run;
    /** Blocks one item may write: more than any machine or tree needs, less than a building of a city. */
    static final int MAX_WRITES = 50_000;
    /** An item that wrote this many blocks is followed by a wait for the light engine. */
    private static final int LIGHT_WRITES = 2_000;
    private static final long TICK_NANOS = 1_000_000_000L, LIGHT_WAIT_NANOS = 10_000_000_000L, SLOW_NANOS = 5_000_000_000L, HANG_MILLIS = 30_000L;

    /** What plants and reeds are placed on after the stone floor refused them (water is set beside the position for reeds; lily pads take ice). */
    private static final net.minecraft.world.level.block.Block[] SOILS = {Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.MYCELIUM, Blocks.SOUL_SAND, Blocks.FARMLAND, Blocks.ICE};

    /** Floors under water, and what a wall or ceiling is made of, for the items no floor in the air took. */
    private static final net.minecraft.world.level.block.Block[] BEDS = {Blocks.STONE, Blocks.SAND, Blocks.DIRT}, HOLDS = {Blocks.STONE, Blocks.OAK_LOG};

    /** States of its own mod an item is tried on at most: enough for a large mod, and the same ones in every run. */
    private static final int MAX_GROUNDS = 2_000;

    /** Setting the surroundings asks no neighbour: a vine would fall as its wall goes, before it is looked at. */
    private static final int QUIET = net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;

    private PlacementSelfTest1122() {}

    public static void register() {
        if (!org.kylebeep.legacyconnector.core.flags.SelfTests.on("placement")) return;
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> ticks = 0);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (ticks < 0) return;
            if (run == null) {
                if (++ticks < 30) return;
                // a void level of its own: the overworld spawn carries the pack's terrain, structures and mobs, and the entity
                // test's void level its crowd of legacy mobs, any of which can stand where the next block goes
                ServerLevel made = org.kylebeep.legacyconnector.v1_7_10.dimension.RuntimeDimensions.createVoid(e.getServer(), "selftest_placement");
                run = new Run(made != null ? made : e.getServer().overworld());
            }
            try {
                if (!run.step()) return;
                run.report(true);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("1.12.2 item placement test failed", ex);
            }
            end();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> {
            if (run == null) return;
            run.report(false);
            end();
        });
    }

    /**
     * The states of a mod's blocks a plant could stand on, hang from or cling to: blocks with the outline of a whole block (a cloud nobody can stand on
     * holds a plant too) and without a block entity, first the default state of each, then the others (one legacy block has several materials in its
     * metadata). The item's own block is left out.
     */
    static List<net.minecraft.world.level.block.state.BlockState> grounds(String namespace, net.minecraft.world.level.block.Block own,
            net.minecraft.world.level.BlockGetter level, int max) {
        List<net.minecraft.world.level.block.state.BlockState> first = new ArrayList<>(), others = new ArrayList<>();
        for (var block : BuiltInRegistries.BLOCK) {
            if (block == own || !BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(namespace)) continue;
            for (var state : block.getStateDefinition().getPossibleStates()) {
                try {
                    if (state.hasBlockEntity() || !net.minecraft.world.level.block.Block.isShapeFullBlock(state.getShape(level, BlockPos.ZERO))) continue;
                } catch (RuntimeException | LinkageError e) {
                    continue; // a block that cannot tell its shape is no ground
                }
                (state == block.defaultBlockState() ? first : others).add(state);
            }
        }
        first.addAll(others);
        return first.size() > max ? first.subList(0, max) : first;
    }

    private static void end() {
        ticks = -1;
        run = null;
        try {
            LOG.info("1.12.2 TAB SELF TEST:{}", org.kylebeep.legacyconnector.v1_12_2.bridge.CreativeTabBridge1122.selfTest());
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("1.12.2 tab self test failed", ex);
        }
    }

    /** Which step of BlockItem.place refused: the placement context, the placement state, or survival of the state at the position. */
    private static String why(net.minecraft.world.item.Item item, ServerLevel level, net.minecraft.world.entity.player.Player player, ItemStack stack,
            BlockHitResult hit) {
        try {
            var ctx = new net.minecraft.world.item.context.BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, stack, hit);
            if (!ctx.canPlace()) return ": the position is not replaceable";
            var m = net.minecraft.world.item.BlockItem.class.getDeclaredMethod("getPlacementState", net.minecraft.world.item.context.BlockPlaceContext.class);
            m.setAccessible(true);
            var state = (net.minecraft.world.level.block.state.BlockState) m.invoke(item, ctx);
            if (state == null) {
                var b = ((net.minecraft.world.item.BlockItem) item).getBlock();
                var s = b.getStateForPlacement(ctx);
                if (s == null) return ": the block gave no placement state";
                if (!s.canSurvive(level, ctx.getClickedPos())) return ": the state cannot survive (canBlockStay/canPlaceBlockAt)";
                if (item instanceof Legacy1122BlockItem legacy && !legacy.blockAgrees(level, ctx.getClickedPos(), ctx.getClickedFace())) {
                    return ": the block refuses the place (its canPlaceBlockOnSide/canPlaceBlockAt)";
                }
                // name what is in the way: an entity in the block's space (a player-type one is not cleared), or the block's own shape
                var space = s.getCollisionShape(level, ctx.getClickedPos()).isEmpty() ? null
                        : s.getCollisionShape(level, ctx.getClickedPos()).bounds().move(ctx.getClickedPos());
                List<String> in = new ArrayList<>();
                if (space != null) {
                    for (var e : level.getEntities((net.minecraft.world.entity.Entity) null, space, e -> e.blocksBuilding)) {
                        in.add(e == player ? "the placing player " + e.getBoundingBox() : net.minecraft.world.entity.EntityType.getKey(e.getType()) + " " + e.getBoundingBox());
                    }
                }
                return ": getPlacementState was null (canPlace: " + (in.isEmpty() ? "collision, nothing found in " + space : "obstructed by " + in) + ")";
            }
            return ": placed state " + state + " but the item refused (its own onItemUse/placeBlockAt)"
                    + (Flags.PLACEMENT_DIAG.get() != null ? legacyChecks(item, level, player, stack, ctx.getClickedPos()) : "");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return ": diagnosis threw " + e;
        }
    }

    /** The checks a legacy ItemBlock.onItemUse makes, one by one. */
    private static String legacyChecks(net.minecraft.world.item.Item item, ServerLevel level, net.minecraft.world.entity.player.Player player, ItemStack stack,
            BlockPos pos) {
        try {
            var legacy = ((Legacy1122BlockItem) item).legacy();
            var block = ((legacyconnector.v1_12_2.net.minecraft.item.ItemBlock) legacy).getBlock();
            var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
            var lpos = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
            var side = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
            var lstack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
            var lplayer = (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(player);
            StringBuilder sb = new StringBuilder(" [");
            sb.append("count=").append(lstack.getCount()).append(" meta=").append(lstack.mcc$rawDamage());
            sb.append(" canEdit=").append(lplayer.canPlayerEdit(lpos, side, lstack));
            sb.append(" replaceable=").append(block.isReplaceable(world, lpos));
            sb.append(" canPlaceOnSide=").append(block.canPlaceBlockOnSide(world, lpos, side));
            var bb = block.getBoundingBox(block.getStateFromMeta(legacy.getMetadata(lstack.mcc$rawDamage())), world, lpos);
            sb.append(" bb=").append(bb == null ? "null" : bb.offset(lpos));
            if (bb != null) sb.append(" noEntityCollision=").append(world.checkNoEntityCollision(bb.offset(lpos), null));
            var held = lplayer.getHeldItem(legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND);
            sb.append(" heldCount=").append(held.getCount()).append(" heldItem=").append(held.getItem() == legacy);
            sb.append(" canEditAbove=").append(lplayer.canPlayerEdit(lpos, side, held));
            sb.append(" onItemUse=").append(legacy.onItemUse(lplayer, world, lpos.down(), legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND, side, 0.5F, 1.0F, 0.5F));
            return sb.append(']').toString();
        } catch (RuntimeException | LinkageError e) {
            return " [legacy checks threw " + e + "]";
        }
    }

    /** One run over all items, a part of them per tick. */
    private static final class Run {
        final ServerLevel level;
        final net.minecraft.server.level.ServerPlayer player;
        final BlockPos ground;
        final List<net.minecraft.world.item.Item> items = new ArrayList<>();
        final List<String> failing = new ArrayList<>(), sneaking = new ArrayList<>(), onSoil = new ArrayList<>(), elsewhere = new ArrayList<>(), onOwn = new ArrayList<>(), heavy = new ArrayList<>(), slow = new ArrayList<>(), replaced = new ArrayList<>();
        // the light of what was placed, asked the way the light engine asks it (state and position), beside what the block declared with setLightLevel
        final List<String> emitting = new ArrayList<>();
        int next, placed, lightTimeouts;
        java.util.concurrent.CompletableFuture<?> light;
        long lightSince;

        Run(ServerLevel level) {
            this.level = level;
            player = FakePlayerFactory.getMinecraft(level);
            boolean voidLevel = level != level.getServer().overworld();
            BlockPos spawn = voidLevel ? BlockPos.ZERO : level.getRespawnData().pos();
            ground = new BlockPos(spawn.getX(), voidLevel ? 100 : (level.getMaxY() + 1) - 40, spawn.getZ());
            for (var item : BuiltInRegistries.ITEM) if (item instanceof Legacy1122BlockItem) items.add(item);
        }

        /** Places items until the tick's time is used or the light engine has work to catch up with; true when all are done. */
        boolean step() {
            long start = System.nanoTime();
            if (light != null) {
                // a sprinting test server's ticks take no time: give the light thread some
                level.getServer().managedBlock(() -> light.isDone() || System.nanoTime() - start > 50_000_000L);
                if (!light.isDone()) {
                    if (System.nanoTime() - lightSince < LIGHT_WAIT_NANOS) return false;
                    lightTimeouts++;
                }
                light = null;
            }
            while (next < items.size() && System.nanoTime() - start < TICK_NANOS) {
                if (one(items.get(next++)) < LIGHT_WRITES) continue;
                light = level.getChunkSource().getLightEngine().waitForPendingTasks(ground.getX() >> 4, ground.getZ() >> 4);
                lightSince = System.nanoTime();
                return false;
            }
            return next >= items.size();
        }

        /** Places one item and puts the level back; the number of blocks it wrote. */
        private int one(net.minecraft.world.item.Item item) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            Thread watch = watch(id.toString(), Thread.currentThread());
            long start = System.nanoTime();
            var budget = org.kylebeep.legacyconnector.core.PlacementBudget.begin(level, MAX_WRITES);
            int written;
            try {
                String result = place(item, id.toString(), budget);
                if (result == null) placed++;
                else failing.add(id + " (" + result + ")");
            } finally {
                watch.interrupt();
                long took = System.nanoTime() - start;
                written = budget.written();
                if (budget.refused() > 0) heavy.add(id.toString());
                if (took > SLOW_NANOS) slow.add(id + " " + took / 1_000_000_000L + " s");
                var box = budget.box();
                budget.restore();
                if (box != null) clearEntities(box.inflate(8));
            }
            return written;
        }

        private void clearEntities(net.minecraft.world.phys.AABB around) {
            for (var leftover : level.getEntities((net.minecraft.world.entity.Entity) null, around, e -> !(e instanceof net.minecraft.world.entity.player.Player))) leftover.discard();
        }

        void report(boolean finished) {
            if (!finished) LOG.warn("1.12.2 item placement: the server stops after {} of {} items", next, items.size());
            LOG.info("1.12.2 item placement: {} of {} placed ({} only while sneaking: {}; {} only on soil or beside water: {}), failing: {}", placed, items.size(), sneaking.size(),
                    sneaking, onSoil.size(), onSoil, failing);
            for (String one : failing) LOG.info("1.12.2 item not placed: {}", one);
            if (!elsewhere.isEmpty()) LOG.info("1.12.2 item placement: {} of the placed item(s) only in water, on a wall or under a ceiling: {}", elsewhere.size(), elsewhere);
            if (!onOwn.isEmpty()) LOG.info("1.12.2 item placement: {} of the placed item(s) placed on its own mod's ground only: {}", onOwn.size(), onOwn);
            if (!replaced.isEmpty()) LOG.info("1.12.2 item placement: {} of the placed item(s) built something and removed their own block: {}", replaced.size(), replaced);
            if (!heavy.isEmpty()) LOG.info("1.12.2 item placement: {} item(s) wrote more than {} blocks and were stopped there: {}", heavy.size(), MAX_WRITES, heavy);
            if (!slow.isEmpty()) LOG.warn("1.12.2 item placement: {} item(s) took longer than {} s: {}", slow.size(), SLOW_NANOS / 1_000_000_000L, slow);
            if (lightTimeouts > 0) LOG.warn("1.12.2 item placement: the light engine did not catch up within {} s, {} time(s)", LIGHT_WAIT_NANOS / 1_000_000_000L, lightTimeouts);
            if (!emitting.isEmpty()) LOG.info("1.12.2 placed light (declared->emitted): {}", emitting.size() > 60 ? emitting.subList(0, 60) : emitting);
            subtypeRoundTrip();
        }

        /** Null when the item placed its block, else why not. */
        private String place(net.minecraft.world.item.Item item, String id, org.kylebeep.legacyconnector.core.PlacementBudget budget) {
            try {
                // what an earlier item left behind (a hive block's wasps, dropped stacks) would obstruct the placement of the next ones
                clearEntities(new net.minecraft.world.phys.AABB(ground).inflate(8));
                for (int dx = -2; dx <= 2; dx++) for (int dy = 0; dy <= 4; dy++) for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(ground.offset(dx, dy, dz), dy == 0 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
                player.setPos(ground.getX() - 1.0, ground.getY() + 1, ground.getZ() + 0.5);
                budget.remember(ground.above());
                ItemStack stack = new ItemStack(item);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false);
                InteractionResult r = item.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, hit));
                boolean there = !level.getBlockState(ground.above()).isAir();
                if (!there && budget.wroteBeside(ground.above())) {
                    // the block was placed, built something and left air where it stood (a building's marker): no reason to try again
                    replaced.add(id);
                    return null;
                }
                if (!there) {
                    // some items place only while sneaking (RS' portable grid opens its GUI otherwise)
                    stack = new ItemStack(item);
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    player.setShiftKeyDown(true);
                    r = item.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, hit));
                    there = !level.getBlockState(ground.above()).isAir();
                    player.setShiftKeyDown(false);
                    if (there) sneaking.add(id);
                }
                if (!there) {
                    // plants, mushrooms and reeds are placed on what they accept (their canPlaceBlockAt/canBlockStay), not on the stone test floor
                    for (var soil : SOILS) {
                        level.setBlock(ground, soil.defaultBlockState(), 2);
                        level.setBlock(ground.north(), Blocks.WATER.defaultBlockState(), 2);
                        stack = new ItemStack(item);
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                        r = item.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, hit));
                        there = !level.getBlockState(ground.above()).isAir();
                        level.setBlock(ground.north(), Blocks.STONE.defaultBlockState(), 2);
                        if (there) {
                            onSoil.add(id);
                            break;
                        }
                    }
                }
                if (!there) {
                    String where = elsewhere(item);
                    there = where != null;
                    if (there) elsewhere.add(id + " " + where);
                }
                if (!there) {
                    String where = onOwnGround(item, id);
                    there = where != null;
                    if (there) onOwn.add(id + " " + where);
                }
                String result = there ? null : "result " + r + why(item, level, player, stack, hit);
                if (there) {
                    var state = level.getBlockState(ground.above());
                    var block = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromName(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                    int declared = block == null ? 0 : block.mcc$light();
                    int emitted = state.getLightEmission(level, ground.above());
                    if (declared > 0 || emitted > 0) emitting.add(id + "=" + declared + "->" + emitted);
                }
                level.setBlock(ground.above(), Blocks.AIR.defaultBlockState(), 2);
                return result;
            } catch (RuntimeException | LinkageError ex) {
                return "threw " + ex;
            }
        }

        /**
         * Where the item places its block when no floor in the air takes it, or null: water plants ask for water at the place and above it, vines and stems
         * for a solid wall, hanging ones for a ceiling. The clicked face is that of the floor, the wall or the ceiling. The floor is stone again afterwards.
         */
        private String elsewhere(net.minecraft.world.item.Item item) {
            var at = ground.above();
            for (boolean water : new boolean[] {true, false}) {
                for (Direction face : new Direction[] {Direction.UP, Direction.NORTH, Direction.DOWN}) {
                    for (var solid : face == Direction.UP ? BEDS : HOLDS) {
                        if (!water && face == Direction.UP) continue;
                        var clicked = at.relative(face.getOpposite());
                        for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy < 4; dy++) for (int dz = -1; dz <= 1; dz++) {
                            level.setBlock(at.offset(dx, dy, dz), (water ? Blocks.WATER : Blocks.AIR).defaultBlockState(), QUIET);
                        }
                        level.setBlock(ground, Blocks.STONE.defaultBlockState(), QUIET);
                        level.setBlock(clicked, solid.defaultBlockState(), QUIET);
                        ItemStack stack = new ItemStack(item);
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                        var hit = new BlockHitResult(Vec3.atCenterOf(clicked).relative(face, 0.5), face, clicked, false);
                        item.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, hit));
                        var state = level.getBlockState(at);
                        boolean there = !state.isAir() && !state.is(Blocks.WATER);
                        for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy < 4; dy++) for (int dz = -1; dz <= 1; dz++) {
                            if (dx != 0 || dy != 0 || dz != 0) level.setBlock(at.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), QUIET);
                        }
                        level.setBlock(ground, Blocks.STONE.defaultBlockState(), QUIET);
                        if (there) return (water ? "in water, " : "") + (face == Direction.UP ? "floor" : face == Direction.DOWN ? "ceiling" : "wall");
                        level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET);
                    }
                }
            }
            return null;
        }

        /**
         * Which full block of the item's own mod takes the item, and where, or null: below it, above it with nothing below, or beside it over the stone
         * floor. The floor is stone again afterwards.
         */
        private String onOwnGround(net.minecraft.world.item.Item item, String id) {
            var at = ground.above();
            for (var full : grounds(id.substring(0, id.indexOf(':')), ((net.minecraft.world.item.BlockItem) item).getBlock(), level, MAX_GROUNDS)) {
                for (Direction face : new Direction[] {Direction.UP, Direction.DOWN, Direction.NORTH}) {
                    var clicked = at.relative(face.getOpposite());
                    level.setBlock(ground, (face == Direction.DOWN ? Blocks.AIR : Blocks.STONE).defaultBlockState(), QUIET);
                    level.setBlock(clicked, full, QUIET);
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), QUIET); // what the ground built there is not the item's block
                    ItemStack stack = new ItemStack(item);
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    var hit = new BlockHitResult(Vec3.atCenterOf(clicked).relative(face, 0.5), face, clicked, false);
                    item.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, hit));
                    boolean there = !level.getBlockState(at).isAir();
                    if (!clicked.equals(ground)) level.setBlock(clicked, Blocks.AIR.defaultBlockState(), QUIET);
                    level.setBlock(ground, Blocks.STONE.defaultBlockState(), QUIET);
                    if (there) return (face == Direction.UP ? "on " : face == Direction.DOWN ? "under " : "beside ") + full;
                }
            }
            return null;
        }
    }

    /** Names the item, with the stack of the thread, every {@value #HANG_MILLIS} ms its placement has not returned. */
    private static Thread watch(String id, Thread placing) {
        Thread watch = new Thread(() -> {
            try {
                for (int n = 1; ; n++) {
                    Thread.sleep(HANG_MILLIS);
                    StringBuilder at = new StringBuilder();
                    for (StackTraceElement f : placing.getStackTrace()) at.append("\n\tat ").append(f);
                    LOG.error("1.12.2 item placement: {} has not returned after {} s{}", id, n * HANG_MILLIS / 1000, at);
                }
            } catch (InterruptedException e) {
                // placed
            }
        }, "legacyconnector-placement-watch");
        watch.setDaemon(true);
        watch.start();
        return watch;
    }

    /** A stack of each subtype item must give legacy code the same metadata back (CoFH's tiered items read their tier from it). */
    private static void subtypeRoundTrip() {
        int total = 0;
        List<String> wrong = new ArrayList<>();
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item i) || i.meta() == 0) continue;
            total++;
            try {
                var legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(new ItemStack(item));
                if (legacy.mcc$rawDamage() != i.meta()) wrong.add(BuiltInRegistries.ITEM.getKey(item) + " (meta " + legacy.mcc$rawDamage() + " not " + i.meta() + ")");
            } catch (RuntimeException | LinkageError ex) {
                wrong.add(BuiltInRegistries.ITEM.getKey(item) + " (threw " + ex + ")");
            }
        }
        var bucket = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.BUCKET);
        LOG.info("1.12.2 bucket fluid capability: empty bucket {}, water bucket {}",
                bucket.hasCapability(legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null),
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.WATER_BUCKET)
                        .hasCapability(legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null));
        LOG.info("1.12.2 item subtype metadata: {} of {} subtype items keep their metadata, wrong: {}", total - wrong.size(), total, wrong);
    }
}
