package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod places at the head (and the end) of short game methods: {@code World.setBlock}, {@code FoodStats.addStats}, {@code EntityLivingBase.heal},
 * {@code BlockCactus.canBlockStay}, {@code TileEntityFurnace.isItemFuel} and the particle engine's {@code addEffect}. Food and healing, which only the modern
 * game's methods ask about, have one place for 1.7.10 and 1.12.2 that offers the views of both versions: a hook takes its own version's.
 *
 * <p>The loader names a hook at the head by the arguments it loads: an argument that the method itself loads first is taken for the method's own, so a hook in
 * front of everything may be listed {@code after:} one or two loads.
 */
public final class CoremodSitesHeads {
    private CoremodSitesHeads() {}

    private static final Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;
    private static final Class<?> BLOCK = legacyconnector.v1_7_10.net.minecraft.block.Block.class;
    private static final Class<?> FOOD = legacyconnector.v1_7_10.net.minecraft.util.FoodStats.class;
    private static final Class<?> FOOD_1122 = legacyconnector.v1_12_2.net.minecraft.util.FoodStats.class;
    private static final Class<?> LIVING = legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> LIVING_1122 = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> STACK = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;
    private static final Class<?> STACK_1122 = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;

    private static final String SET = "net/minecraft/world/World.func_147465_d(IIILnet/minecraft/block/Block;II)Z#";
    /** World.setBlock (1.7.10), first thing: a hook after which the method returned answers for it. Values: world, x, y, z, block, metadata, flags. */
    public static final Site SET_BLOCK = CoremodSites.site("before a block is placed",
            new Class<?>[] {WORLD, int.class, int.class, int.class, BLOCK, int.class, int.class}, SET + "head", SET + "after:iload 1").plain();

    private static final String ADD = "net/minecraft/util/FoodStats.func_75122_a(IF)V#";
    private static final Class<?>[] FOOD_VALUES = {FOOD, FOOD_1122, int.class, float.class};
    /** FoodStats.addStats(food, saturation modifier), first thing: true leaves the food out. Values: food stats (1.7.10, 1.12.2), food, modifier. */
    public static final Site FOOD_BEFORE = CoremodSites.site("before food is added", FOOD_VALUES,
            ADD + "head", ADD + "head-cancel", ADD + "after:iload 1", ADD + "cancel-after:iload 1").plain();
    /** The same method, last thing. */
    public static final Site FOOD_AFTER = CoremodSites.site("after food was added", FOOD_VALUES, ADD + "tail").plain();

    private static final String HEAL = "net/minecraft/entity/EntityLivingBase.func_70691_i(F)V#";
    private static final String[] HEAL_HEAD = {HEAL + "head", HEAL + "head-cancel", HEAL + "after:aload 0", HEAL + "after:fload 1",
            HEAL + "cancel-after:aload 0", HEAL + "cancel-after:fload 1", HEAL + "head-variable"};
    private static final Class<?>[] HEAL_VALUES = {LIVING, LIVING_1122, float.class};
    /** EntityLivingBase.heal, first thing: the amount healed. Values: entity (1.7.10, 1.12.2), amount. */
    public static final Site HEAL_AMOUNT = CoremodSites.site("amount healed", HEAL_VALUES, HEAL_HEAD).returns(float.class).plain();
    /** The same place, for a hook that answers true when nothing is healed. */
    public static final Site HEAL_REFUSED = CoremodSites.site("healing refused", HEAL_VALUES, HEAL_HEAD).returns(boolean.class).plain();
    /** The same place, for a hook that is only told. */
    public static final Site HEAL_TOLD = CoremodSites.site("before healing", HEAL_VALUES, HEAL_HEAD).returns(void.class).plain();

    private static final String CACTUS_STAY = "net/minecraft/block/BlockCactus.func_149718_j(Lnet/minecraft/world/World;III)Z#";
    /** BlockCactus.canBlockStay (1.7.10), first thing. Values: the cactus, world, x, y, z. */
    public static final Site CACTUS = CoremodSites.site("cactus may stay", new Class<?>[] {BLOCK, WORLD, int.class, int.class, int.class},
            CACTUS_STAY + "head", CACTUS_STAY + "head-result", CACTUS_STAY + "after:aload 1", CACTUS_STAY + "after:iload 2").plain();
    private static final String CACTUS_STAY_1122 = "net/minecraft/block/BlockCactus.func_176586_d(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Z#";
    /** BlockCactus.canBlockStay (1.12.2), first thing. Values: the cactus, world, position. */
    public static final Site CACTUS_1122 = CoremodSites.site("cactus may stay (1.12.2)",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.block.Block.class, legacyconnector.v1_12_2.net.minecraft.world.World.class,
                    legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class}, CACTUS_STAY_1122 + "head", CACTUS_STAY_1122 + "head-result").plain();

    private static final String IS_FUEL = "net/minecraft/tileentity/TileEntityFurnace.func_145954_b(Lnet/minecraft/item/ItemStack;)Z#";
    /** TileEntityFurnace.isItemFuel (1.7.10), first thing. Value: stack. */
    public static final Site FUEL = CoremodSites.site("item is fuel", new Class<?>[] {STACK}, IS_FUEL + "head",
            IS_FUEL + "head-result", IS_FUEL + "after:aload 0").plain();
    /** The same for 1.12.2, whose own {@code isItemFuel} is asked with its own stack: a mod of one version never hears of the other's call. */
    public static final Site FUEL_1122 = CoremodSites.site("item is fuel (1.12.2)", new Class<?>[] {STACK_1122}, IS_FUEL + "head",
            IS_FUEL + "head-result", IS_FUEL + "after:aload 0").plain();

    public static void touch() {
        // loads the places (the start reports)
    }

    // ---- World.setBlock

    /** Set while a block another place put in for the first one is placed: 1.7.10 changed it further down in the same call. */
    private static final ThreadLocal<Boolean> SAME_CALL = new ThreadLocal<>();

    /** Places another block in the same call: the hook at its head has been asked. */
    public static boolean placeInstead(Level level, BlockPos pos, BlockState state, int flags, int depth) {
        if (!SET_BLOCK.listed()) return level.setBlock(pos, state, flags, depth);
        SAME_CALL.set(Boolean.TRUE);
        try {
            return level.setBlock(pos, state, flags, depth);
        } finally {
            SAME_CALL.remove();
        }
    }

    /** What a hook answered for {@code World.setBlock}, or null when the block is to be placed. */
    public static Boolean setBlock(Level level, BlockPos pos, BlockState state, int flags) {
        if (SAME_CALL.get() != null) {
            SAME_CALL.remove();
            return null;
        }
        if (!SET_BLOCK.active()) return null;
        return SET_BLOCK.answers(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyBlock(state),
                BlockBridge.legacyMeta(state), flags & 7);
    }

    /** The same for the legacy call itself, where no level is written to (a generator's region). */
    public static Boolean setBlock(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block,
            int meta, int flags) {
        return SET_BLOCK.active() ? SET_BLOCK.answers(world, x, y, z, block, meta, flags) : null;
    }

    // ---- FoodStats.addStats

    /** The legacy food stats {@code addStats} is running on in this thread, and their modern data. */
    private record Fed(Object stats, FoodData data) {}

    private static final ThreadLocal<Fed> FED = new ThreadLocal<>();

    /** {@code addStats(food, modifier)} of a legacy object: a hook in it gets that very object, whoever made it. */
    public static void feed(Object stats, FoodData data, int food, float modifier) {
        if (!FOOD_BEFORE.listed() && !FOOD_AFTER.listed()) {
            data.eat(food, modifier);
            return;
        }
        Fed before = FED.get();
        FED.set(new Fed(stats, data));
        try {
            data.eat(food, modifier);
        } finally {
            if (before == null) FED.remove();
            else FED.set(before);
        }
    }

    private static Object[] foodValues(Site site, Object data, int food, float modifier) {
        FoodData modern = (FoodData) data;
        return new Object[] {site.wants(0) ? foodStats(modern) : null, site.wants(1) ? foodStats1122(modern) : null, food, modifier};
    }

    private static legacyconnector.v1_7_10.net.minecraft.util.FoodStats foodStats(FoodData data) {
        Fed fed = FED.get();
        if (fed != null && fed.data == data && fed.stats instanceof legacyconnector.v1_7_10.net.minecraft.util.FoodStats asked) return asked;
        if (CoremodState.ownerOf(data) instanceof Player player
                && EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer view) return view.getFoodStats();
        return new legacyconnector.v1_7_10.net.minecraft.util.FoodStats(data);
    }

    /** The 1.12.2 food stats of the data: those {@code addStats} is running on, the player's own object, or a view. */
    public static legacyconnector.v1_12_2.net.minecraft.util.FoodStats foodStats1122(FoodData data) {
        Fed fed = FED.get();
        if (fed != null && fed.data == data && fed.stats instanceof legacyconnector.v1_12_2.net.minecraft.util.FoodStats asked) return asked;
        if (CoremodState.ownerOf(data) instanceof Player player
                && EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer view
                && view.getFoodStats().mcc$modern() == data) return view.getFoodStats();
        return legacyconnector.v1_12_2.net.minecraft.util.FoodStats.mcc$of(data);
    }

    /** True when a hook keeps the food from being added. */
    public static boolean foodRefused(Object data, int food, float modifier) {
        return FOOD_BEFORE.active() && FOOD_BEFORE.cancels(foodValues(FOOD_BEFORE, data, food, modifier));
    }

    public static void foodAdded(Object data, int food, float modifier) {
        if (FOOD_AFTER.active()) FOOD_AFTER.fire(foodValues(FOOD_AFTER, data, food, modifier));
    }

    // ---- EntityLivingBase.heal

    private static final boolean HEAL_LISTED = HEAL_AMOUNT.listed() || HEAL_REFUSED.listed() || HEAL_TOLD.listed();

    public static boolean healListed() {
        return HEAL_LISTED;
    }

    private static Object[] healValues(Site site, LivingEntity entity, float amount) {
        return new Object[] {site.wants(0) && EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase old ? old : null,
                site.wants(1) && EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase old ? old : null, amount};
    }

    /** The amount to heal; 0 heals nothing. */
    public static float heal(LivingEntity entity, float amount) {
        if (HEAL_TOLD.active()) HEAL_TOLD.fire(healValues(HEAL_TOLD, entity, amount));
        if (HEAL_REFUSED.active() && HEAL_REFUSED.cancels(healValues(HEAL_REFUSED, entity, amount))) return 0;
        return HEAL_AMOUNT.active() ? ((Number) HEAL_AMOUNT.modify(2, healValues(HEAL_AMOUNT, entity, amount))).floatValue() : amount;
    }

    // ---- BlockCactus.canBlockStay

    /** What a hook answered for the game's cactus at {@code pos}, or null when the cactus decides. */
    public static Boolean cactusStays(BlockState state, LevelAccessor level, BlockPos pos) {
        if (CACTUS.active()) {
            Boolean answer = CACTUS.answers(BlockBridge.legacyBlock(state), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
            if (answer != null) return answer;
        }
        return !CACTUS_1122.active() ? null : CACTUS_1122.answers(legacyconnector.v1_12_2.net.minecraft.init.Blocks.CACTUS, WorldBridge1122.wrap(level),
                new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ()));
    }

    // ---- TileEntityFurnace.isItemFuel

    private static final boolean FUEL_LISTED = FUEL.listed() || FUEL_1122.listed();

    public static boolean fuelListed() {
        return FUEL_LISTED;
    }

    /** What a hook answered for a stack of the game, or null when the burn time decides. */
    public static Boolean isFuel(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Boolean answer = FUEL.active() ? FUEL.answers(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack)) : null;
        return answer != null || !FUEL_1122.active() ? answer : FUEL_1122.answers(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(stack));
    }

    /** Client places: their values are client classes. */
    public static final class Client {
        private Client() {}

        private static final String ADD_1710 = "net/minecraft/client/particle/EffectRenderer.func_78873_a(Lnet/minecraft/client/particle/EntityFX;)V#";
        private static final String ADD_1122 = "net/minecraft/client/particle/ParticleManager.func_78873_a(Lnet/minecraft/client/particle/Particle;)V#";
        /** EffectRenderer.addEffect (1.7.10), first thing: true drops the particle. Values: the engine, the particle. */
        public static final Site PARTICLE = CoremodSites.site("particle added",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.particle.EffectRenderer.class, legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX.class},
                ADD_1710 + "head", ADD_1710 + "head-cancel", ADD_1710 + "after:aload 1").plain();
        /** ParticleManager.addEffect (1.12.2), first thing. */
        public static final Site PARTICLE_1122 = CoremodSites.site("particle added (1.12.2)",
                new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager.class, legacyconnector.v1_12_2.net.minecraft.client.particle.Particle.class},
                ADD_1122 + "head", ADD_1122 + "head-cancel", ADD_1122 + "after:aload 1").plain();

        public static void touch() {
            // loads the places (the start reports)
        }
    }
}
