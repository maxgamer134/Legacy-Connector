package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of 1.12.2 coremods in the rules of the world: a block put into a chunk, how many blocks a piston moves, how long a boat under water keeps its
 * riders, how fast a minecart goes, what a tree grows through. Each is asked where the modern game does the same; boats and carts only for the game's own
 * ones (a 1.12.2 mod's own run the method of the API class, which has the edit, and a modern mod's are none of a 1.12.2 mod's business).
 */
public final class CoremodSitesLimits1122 {
    private static final String MC = "net/minecraft/";
    private static final Class<?> CHUNK = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> BOAT = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.class;
    private static final Class<?> CART = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.class;
    private static final Class<?> BLOCK = legacyconnector.v1_12_2.net.minecraft.block.Block.class;

    private CoremodSitesLimits1122() {}

    public static void touch() {
        // loads the places (the start reports)
    }

    /**
     * Forge's GameData.fireRegistryEvents, last thing: the events of the registries its filter takes were posted. Forge called it twice, for every registry
     * but the recipes (before the model event) and for the recipes alone. Value: the filter.
     */
    public static final Site REGISTRIES_POSTED = CoremodSites.site("registry events posted", new Class<?>[] {java.util.function.Predicate.class},
            "net/minecraftforge/registries/GameData.fireRegistryEvents(Ljava/util/function/Predicate;)V#tail").returns(void.class);

    /** The registry events of one of Forge's two calls were posted: the recipes', or those of every other registry. */
    public static void registriesPosted(boolean recipes) {
        if (!REGISTRIES_POSTED.active()) return;
        java.util.function.Predicate<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> filter =
                name -> recipes == legacyconnector.v1_12_2.net.minecraftforge.registries.GameData.RECIPES.equals(name);
        REGISTRIES_POSTED.fire(filter);
    }

    // ---- a block put into a chunk

    private static final String SET = MC + "world/chunk/Chunk.func_177436_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/block/state/IBlockState;";
    /** Chunk.setBlockState, first thing. Values: the chunk, the position, the new state. */
    public static final Site CHUNK_SET = CoremodSites.site("block put into a chunk (start)", new Class<?>[] {CHUNK, BLOCK_POS, STATE},
            CoremodSites.withSwapped(SET + "#head", SET + "#after:aload 0", SET + "#after:aload 1")).returns(void.class);
    /** The same, for a hook that can end the method there (it answers null then: nothing changed). */
    public static final Site CHUNK_SET_REFUSED = CoremodSites.site("block put into a chunk (may it)", new Class<?>[] {CHUNK, BLOCK_POS, STATE},
            CoremodSites.withSwapped(SET + "#head-cancel")).returns(boolean.class);
    /** The same, for a hook that gives the method's answer itself: the state that was there. */
    public static final Site CHUNK_SET_ANSWERED = CoremodSites.site("block put into a chunk (answered)", new Class<?>[] {CHUNK, BLOCK_POS, STATE},
            CoremodSites.withSwapped(SET + "#head-result")).returns(Object[].class);
    /** The same method, last thing, when the block was changed. Values: the chunk, the position, the new state. */
    public static final Site CHUNK_SET_DONE = CoremodSites.site("block put into a chunk (end)", new Class<?>[] {CHUNK, BLOCK_POS, STATE},
            CoremodSites.withSwapped(SET + "#tail")).returns(void.class);
    /** The same, for a hook that takes and answers what the method returns. Values: the state that was there, the chunk, the position, the new state. */
    public static final Site CHUNK_SET_RESULT = CoremodSites.site("block put into a chunk (result)", new Class<?>[] {STATE, CHUNK, BLOCK_POS, STATE},
            CoremodSites.withSwapped(SET + "#tail")).returns(STATE);
    private static final boolean CHUNK_START = CHUNK_SET.listed() || CHUNK_SET_REFUSED.listed() || CHUNK_SET_ANSWERED.listed();
    private static final boolean CHUNK_END = CHUNK_SET_DONE.listed() || CHUNK_SET_RESULT.listed();

    /** Whether a hook at the start of the method is listed (known from the start). */
    public static boolean chunkStartListed() {
        return CHUNK_START;
    }

    /** Whether a hook at the end of the method is listed (known from the start). */
    public static boolean chunkEndListed() {
        return CHUNK_END;
    }

    /** The hooks at the start: null to go on, else the method's answer (an array with the state that was there, or with null). */
    public static BlockState[] chunkSetting(LevelChunk chunk, BlockPos pos, BlockState state) {
        boolean told = CHUNK_SET.active(), refused = CHUNK_SET_REFUSED.active(), answered = CHUNK_SET_ANSWERED.active();
        if (!told && !refused && !answered || !gameThread(chunk)) return null;
        Object[] a = values(chunk, pos, state);
        if (a == null) return null;
        if (told) CHUNK_SET.fire(a);
        if (refused && CHUNK_SET_REFUSED.cancels(a)) return new BlockState[1];
        Object[] own = answered ? CHUNK_SET_ANSWERED.result(a) : null;
        return own == null ? null : new BlockState[] {modern(own[0])};
    }

    /** The hooks at the end; {@code before}: what the method returns, the state that was there. Answers what it returns now. */
    public static BlockState chunkSet(LevelChunk chunk, BlockPos pos, BlockState state, BlockState before) {
        boolean told = CHUNK_SET_DONE.active(), result = CHUNK_SET_RESULT.active();
        if (!told && !result || !gameThread(chunk)) return before;
        Object[] a = values(chunk, pos, state);
        if (a == null) return before;
        if (told) CHUNK_SET_DONE.fire(a);
        if (!result) return before;
        Object was = StatesBridge1122.toLegacy(before), now = CHUNK_SET_RESULT.modify(0, was, a[0], a[1], a[2]);
        return now == was ? before : modern(now);
    }

    private static BlockState modern(Object state) {
        return state instanceof legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState s ? StatesBridge1122.toModern(s) : null;
    }

    private static Object[] values(LevelChunk chunk, BlockPos pos, BlockState state) {
        var legacy = StatesBridge1122.toLegacy(state);
        var view = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(WorldBridge1122.wrap(chunk.getLevel()), chunk);
        return legacy == null || view == null ? null
                : new Object[] {view, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable()), legacy};
    }

    /** 1.12.2 changed the blocks of a world on its game's own thread only. */
    private static boolean gameThread(LevelChunk chunk) {
        var level = chunk.getLevel();
        if (level == null) return false;
        var server = level.getServer();
        return server != null ? server.isSameThread() : level.isClientSide() && net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && Client.thread();
    }

    private static final class Client {
        static boolean thread() {
            return net.minecraft.client.Minecraft.getInstance().isSameThread();
        }
    }

    // ---- pistons

    private static final String LINE = MC + "block/state/BlockPistonStructureHelper.func_177251_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z";
    /** BlockPistonStructureHelper.addBlockLine: the 12 blocks a piston moves at most, by the three places that compare with it. Value: the limit. */
    private static final Site[] PISTON_LIMIT = {pistonLimit(CoremodSites.withSwapped(LINE + "#const:12", LINE + "#after:bipush 12")),
            pistonLimit(CoremodSites.withSwapped(LINE + "#const:12@2", LINE + "#after:bipush 12@2")),
            pistonLimit(CoremodSites.withSwapped(LINE + "#const:12@3", LINE + "#after:bipush 12@3"))};

    private static Site pistonLimit(String[] keys) {
        return CoremodSites.site("blocks a piston moves", new Class<?>[] {int.class}, keys).returns(int.class);
    }

    /** {@link #PISTON_LIMIT}; {@code place}: which of the three, from 0. */
    public static int pistonLimit(int place, int own) {
        Site site = PISTON_LIMIT[place];
        return site.listed() && site.active() && site.modify(0, own) instanceof Integer limit ? limit : own;
    }

    // ---- boats

    /** EntityBoat.onUpdate: the ticks out of control after which the riders are thrown out. Values: the 60, the boat. */
    public static final Site BOAT_THROWS_OUT = CoremodSites.site("boat throws its riders out", new Class<?>[] {float.class, BOAT},
            CoremodSites.withSwapped(MC + "entity/item/EntityBoat.func_70071_h_()V#const:60.0", MC + "entity/item/EntityBoat.func_70071_h_()V#after:ldc 60.0")).returns(float.class);
    /** EntityBoat.processInitialInteract: the ticks out of control from which nobody gets in. Values: the 60, the boat. */
    public static final Site BOAT_TAKES_NOBODY = CoremodSites.site("boat takes nobody in", new Class<?>[] {float.class, BOAT},
            CoremodSites.withSwapped(MC + "entity/item/EntityBoat.func_184230_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;)Z#const:60.0", MC + "entity/item/EntityBoat.func_184230_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;)Z#after:ldc 60.0"))
            .returns(float.class);

    /** {@link #BOAT_THROWS_OUT} or {@link #BOAT_TAKES_NOBODY} for a boat of the modern game. */
    public static float boatLimit(Site site, Boat boat, float own) {
        if (!site.listed() || !site.active() || !gamesOwn(boat)) return own;
        return EntityBridge1122.wrap(boat) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat view ? boatLimit(site, view, own) : own;
    }

    /** The same for a 1.12.2 mod's own boat, which runs the API class' method. */
    public static float boatLimit(Site site, legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat boat, float own) {
        return site.listed() && site.active() && site.modify(0, own, boat) instanceof Float limit ? limit : own;
    }

    // ---- minecarts

    /** EntityMinecart.getMaximumSpeed, its result (0.4, in water 0.2), which the cart moves by off the rails and is held to on them. Values: the speed, the cart. */
    public static final Site CART_SPEED = CoremodSites.site("minecart speed", new Class<?>[] {double.class, CART},
            CoremodSites.withSwapped(MC + "entity/item/EntityMinecart.func_174898_m()D#tail")).returns(double.class).besideShim();

    /** {@link #CART_SPEED} for a cart of the modern game. */
    public static double cartSpeed(AbstractMinecart cart, double own) {
        if (!CART_SPEED.listed() || !CART_SPEED.active() || !gamesOwn(cart)) return own;
        return EntityBridge1122.wrap(cart) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart view
                && CART_SPEED.modify(0, own, view) instanceof Double speed && Double.isFinite(speed) ? speed : own;
    }

    private static boolean gamesOwn(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals("minecraft");
    }

    // ---- trees

    /** WorldGenAbstractTree.canGrowInto, its result: whether a tree finds room where this block is (air, leaves and logs are not asked). Values: that, the block. */
    public static final Site TREE_ROOM = CoremodSites.site("room for a tree", new Class<?>[] {boolean.class, BLOCK},
            CoremodSites.withSwapped(MC + "world/gen/feature/WorldGenAbstractTree.func_150523_a(Lnet/minecraft/block/Block;)Z#tail")).returns(boolean.class).besideShim();

    /** {@link #TREE_ROOM} for a tree of the modern game. */
    public static boolean treeRoom(LevelSimulatedReader level, BlockPos pos, boolean own) {
        if (!TREE_ROOM.listed() || !TREE_ROOM.active()) return own;
        BlockState[] at = new BlockState[1];
        level.isStateAtPosition(pos, s -> {
            at[0] = s;
            return true;
        });
        if (at[0] == null || at[0].isAir() || at[0].is(BlockTags.LEAVES) || at[0].is(BlockTags.LOGS)) return own;
        var legacy = StatesBridge1122.toLegacy(at[0]);
        return legacy != null && TREE_ROOM.modify(0, own, legacy.getBlock()) instanceof Boolean room ? room : own;
    }
}
