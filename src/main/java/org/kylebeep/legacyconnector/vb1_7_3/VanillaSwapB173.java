package org.kylebeep.legacyconnector.vb1_7_3;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.client.Minecraft;
import legacyconnector.vb1_7_3.net.minecraft.entity.Entity;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.kylebeep.legacyconnector.core.SwappedNumbers;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.LoggerFactory;

/**
 * A vanilla block a Beta mod replaced: it cleared {@code Block.blocksList[id]} and built its own block on the id. The modern block stays the vanilla one
 * (its look, saves and what other mods know of it), and runs the hooks the mod's class has: ticks, clicks, steps, touch, neighbours, placing, removal,
 * breaking and drops. A hook the class does not have stays the vanilla block's. Called from {@code VanillaSwapB173Mixin} and its two siblings.
 */
public final class VanillaSwapB173 {
    private static final Random RANDOM = new Random();
    /** Which state is which swap; states without one hold {@link #NONE}. Asked only after a mod replaced a block. */
    private static final Map<BlockState, Object> BY_STATE = new ConcurrentHashMap<>();
    private static final Object NONE = new Object();
    private static volatile boolean active;

    private final Block legacy;
    private final boolean ticks, uses, clicked, stepped, touched, neighbours, added, removed, destroyed, harvests, drops, ownDropStacks;
    private boolean failed;

    VanillaSwapB173(Block legacy) {
        this.legacy = legacy;
        this.ticks = own("onTick", World.class, int.class, int.class, int.class, Random.class);
        this.uses = own("onUse", World.class, int.class, int.class, int.class, PlayerEntity.class);
        this.clicked = own("onBlockBreakStart", World.class, int.class, int.class, int.class, PlayerEntity.class);
        this.stepped = own("onSteppedOn", World.class, int.class, int.class, int.class, Entity.class);
        this.touched = own("onEntityCollision", World.class, int.class, int.class, int.class, Entity.class);
        this.neighbours = own("neighborUpdate", World.class, int.class, int.class, int.class, int.class);
        this.added = own("onPlaced", World.class, int.class, int.class, int.class);
        this.removed = own("onBreak", World.class, int.class, int.class, int.class);
        this.destroyed = own("onMetadataChange", World.class, int.class, int.class, int.class, int.class);
        this.harvests = own("afterBreak", World.class, PlayerEntity.class, int.class, int.class, int.class, int.class);
        this.ownDropStacks = own("dropStacks", World.class, int.class, int.class, int.class, int.class, float.class);
        // a class made from the base block itself drops itself when it says nothing; one made from another vanilla class as that class does
        this.drops = own("getDroppedItemId", int.class, Random.class) || own("getDroppedItemCount", Random.class) || own("getDroppedItemMeta", int.class)
                || ofTheBase(legacy.getClass());
    }

    /** Whether the mod's own classes declare the hook: one that the layer's copy of a vanilla class declares is the vanilla block's own business. */
    private boolean own(String name, Class<?>... params) {
        try {
            return !shim(Declared.publicMethod(legacy.getClass(), name, params).getDeclaringClass());
        } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static boolean shim(Class<?> type) {
        return type.getName().startsWith("legacyconnector.vb1_7_3.");
    }

    private static boolean ofTheBase(Class<?> type) {
        while (type != null && !shim(type)) type = type.getSuperclass();
        return type == Block.class;
    }

    /**
     * The mod's block took the id of the vanilla block {@code modern} is. Hardness, explosion resistance and light its constructor set differently from
     * Beta's block of that id are written into the vanilla one; answers what was changed, or "".
     */
    static String replaced(net.minecraft.world.level.block.Block modern, Block mine) {
        active = true;
        BY_STATE.clear();
        for (BlockState state : modern.getStateDefinition().getPossibleStates()) state.initCache(); // whether it ticks at random
        SwappedNumbers before = NUMBERS.get(mine.id);
        if (before == null) return "";
        return new SwappedNumbers(mine.hardness, mine.resistance / 5.0F, Block.BLOCKS_LIGHT_LUMINANCE[mine.id]).write(before, modern, state -> {
            VanillaSwapB173 swap = of(state);
            return swap != null && swap.legacy == mine;
        });
    }

    /** {id: what Beta's own block had}, see the header of the file. */
    private static final Map<Integer, SwappedNumbers> NUMBERS = numbers();

    private static Map<Integer, SwappedNumbers> numbers() {
        Map<Integer, SwappedNumbers> out = new java.util.HashMap<>();
        try (var in = VanillaSwapB173.class.getResourceAsStream("/legacyconnector/b1.7.3/vanilla-block-numbers.tsv")) {
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\t");
                out.put(Integer.parseInt(p[0]), new SwappedNumbers(Float.parseFloat(p[1]), Float.parseFloat(p[2]) / 5.0F, Integer.parseInt(p[3])));
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    static void clear() {
        active = false;
        BY_STATE.clear();
    }

    /** The replacement of the block this state is, or null. */
    public static VanillaSwapB173 of(BlockState state) {
        if (!active || state.getBlock() instanceof LegacyB173Block) return null;
        Object found = BY_STATE.get(state);
        if (found == null) BY_STATE.put(state, found = find(state));
        return found == NONE ? null : (VanillaSwapB173) found;
    }

    private static Object find(BlockState state) {
        if (!BlocksB173.hasVanillaId(state)) return NONE;
        int id = BlocksB173.legacyId(state);
        Block holder = id > 0 && id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
        if (holder == null || holder.mcc$owner == null || !VanillaB173.isVanillaId(id)) return NONE;
        for (Object other : BY_STATE.values()) if (other instanceof VanillaSwapB173 swap && swap.legacy == holder) return swap;
        return new VanillaSwapB173(holder);
    }

    // ------------------------------------------------------------------ the hooks; each says whether the mod's class has it

    public boolean ticksRandomly() {
        return ticks && Block.BLOCKS_RANDOM_TICK[legacy.id];
    }

    public boolean tick(Level level, BlockPos pos) {
        if (!ticks) return false;
        World world = view(level);
        try {
            run("updateTick", () -> legacy.onTick(world, pos.getX(), pos.getY(), pos.getZ(), world.random));
        } finally {
            EntityViewsB173.flush();
        }
        return true;
    }

    public boolean uses() {
        return uses;
    }

    public InteractionResult use(Level level, BlockPos pos, Player player) {
        PlayerViewB173 view = PlayerViewB173.of(player);
        boolean[] used = new boolean[1];
        Runnable activate = () -> {
            World world = view(level);
            try (var context = Minecraft.mcc$context(world, view)) {
                used[0] = legacy.onUse(world, pos.getX(), pos.getY(), pos.getZ(), view);
            }
        };
        run("blockActivated", () -> {
            if (player instanceof net.minecraft.server.level.ServerPlayer server) MenusB173.withActor(server, activate);
            else activate.run();
        });
        if (!level.isClientSide()) view.writeBack();
        return used[0] ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    public boolean attack(Level level, BlockPos pos, Player player) {
        if (!clicked) return false;
        PlayerViewB173 view = PlayerViewB173.of(player);
        World world = view(level);
        try (var context = Minecraft.mcc$context(world, view)) {
            run("onBlockClicked", () -> legacy.onBlockBreakStart(world, pos.getX(), pos.getY(), pos.getZ(), view));
        }
        if (!level.isClientSide()) view.writeBack();
        return true;
    }

    /** Beta had no hook for landing: what the present game's block does then (farmland is trampled) belongs to the step hook the mod's class has. */
    public boolean stepped() {
        return stepped;
    }

    public boolean stepOn(Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        if (!stepped) return false;
        entityHook("onEntityWalking", level, entity, (world, view) -> legacy.onSteppedOn(world, pos.getX(), pos.getY(), pos.getZ(), view));
        return true;
    }

    public boolean entityInside(Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        if (!touched) return false;
        entityHook("onEntityCollidedWithBlock", level, entity, (world, view) -> legacy.onEntityCollision(world, pos.getX(), pos.getY(), pos.getZ(), view));
        return true;
    }

    /** Beta's client ran these for its own player only, whose motion it decides. */
    private void entityHook(String what, Level level, net.minecraft.world.entity.Entity entity, java.util.function.BiConsumer<World, Entity> hook) {
        if (level.isClientSide() && !(entity instanceof Player player && player.isLocalPlayer())) return;
        Entity view = EntityViewsB173.wrap(entity);
        World world = view(level);
        try (var context = Minecraft.mcc$context(world, view); var motion = PlayerMotionB173.clientDriven(entity)) {
            try {
                run(what, () -> hook.accept(world, view));
            } finally {
                EntityViewsB173.flush();
            }
        }
    }

    public boolean neighborChanged(Level level, BlockPos pos, net.minecraft.world.level.block.Block neighbour, BlockPos from) {
        if (!neighbours) return false;
        if (!level.isClientSide()) {
            int id = LegacyB173Block.neighborId(neighbour, level.getBlockState(from));
            run("onNeighborBlockChange", () -> legacy.neighborUpdate(view(level), pos.getX(), pos.getY(), pos.getZ(), id));
        }
        return true;
    }

    public boolean onPlace(Level level, BlockPos pos, BlockState state, BlockState before) {
        if (!added) return false;
        if (!level.isClientSide() && !before.is(state.getBlock())) run("onBlockAdded", () -> legacy.onPlaced(view(level), pos.getX(), pos.getY(), pos.getZ()));
        return true;
    }

    /** In addition to the vanilla block's own removal, which takes its block entity away. */
    public void onRemove(Level level, BlockPos pos, BlockState state, BlockState next) {
        if (removed && !level.isClientSide() && !next.is(state.getBlock())) run("onBlockRemoval", () -> legacy.onBreak(view(level), pos.getX(), pos.getY(), pos.getZ()));
    }

    /** A player broke it; true when the mod's class makes the drops itself. */
    public boolean playerDestroy(Level level, Player player, BlockPos pos, BlockState state) {
        if (!destroyed && !harvests) return false;
        int meta = BlocksB173.legacyMeta(state);
        World world = view(level);
        PlayerViewB173 view = PlayerViewB173.of(player);
        try (var context = Minecraft.mcc$context(world, view)) {
            if (destroyed) run("onBlockDestroyedByPlayer", () -> legacy.onMetadataChange(world, pos.getX(), pos.getY(), pos.getZ(), meta));
            if (!harvests) return false;
            run("harvestBlock", () -> legacy.afterBreak(world, view, pos.getX(), pos.getY(), pos.getZ(), meta));
        }
        view.writeBack();
        player.awardStat(net.minecraft.stats.Stats.BLOCK_MINED.get(state.getBlock()));
        player.causeFoodExhaustion(0.005F);
        return true;
    }

    /** What the mod's block drops, or null for the vanilla block's own drops. */
    public List<ItemStack> drops(BlockState state, LootParams.Builder params) {
        if (!drops && !ownDropStacks) return null;
        int meta = BlocksB173.legacyMeta(state);
        float chance = params.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS) == null ? 1.0F : 0.3F;
        var origin = params.getOptionalParameter(LootContextParams.ORIGIN);
        if (ownDropStacks && origin != null) {
            BlockPos pos = BlockPos.containing(origin);
            World world = view(params.getLevel());
            return World.mcc$collectDrops(() -> run("dropBlockAsItemWithChance", () -> legacy.dropStacks(world, pos.getX(), pos.getY(), pos.getZ(), meta, chance)));
        }
        if (!drops) return null;
        List<ItemStack> out = new java.util.ArrayList<>(1);
        run("drops", () -> LegacyB173Block.dropsOf(legacy, meta, chance, RANDOM, out));
        return out;
    }

    private static World view(Level level) {
        World world = World.mcc$wrap(level);
        Minecraft.mcc$use(world);
        return world;
    }

    private void run(String what, Runnable action) {
        try (var views = EntityViewsB173.callbackScope()) {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            LegacyB173Block.CALLBACK_FAILURES.incrementAndGet();
            if (!failed) LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("{} of {}, which replaces a vanilla block, failed", what, legacy, e);
            failed = true;
        }
    }
}
