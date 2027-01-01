package org.kylebeep.legacyconnector.v1_12_2.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * More places of Minecraft 1.12.2's code where coremods put hooks (round 6 of {@link CoremodSites1122}): gravity constants, entity and block ticks,
 * world rules (freezing, snow, rain), mob goals, elytra flight, enchantment and potion values, player list and entity update events. Each site is keyed to
 * the vanilla place; the hook mixins in {@code org.kylebeep.legacyconnector.mixin} (named {@code *Hook1122Mixin}) call the apply methods here. Nothing
 * here knows a mod.
 */
public final class CoremodSitesMore1122 {
    private CoremodSitesMore1122() {}

    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> PLAYER_MP = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class;
    private static final Class<?> WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
    private static final Class<?> WORLD_SERVER = legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> BLOCK = legacyconnector.v1_12_2.net.minecraft.block.Block.class;
    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> ENTITY_ITEM = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class;
    private static final Class<?> POTION_ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion.class;
    private static final Class<?> POTION_EFFECT = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.class;
    private static final Class<?> DAMAGE = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class;
    private static final Class<?> ENCHANTMENT = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.class;
    private static final Class<?> HAND = legacyconnector.v1_12_2.net.minecraft.util.EnumHand.class;
    private static final Class<?> PLAYER_LIST = legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList.class;
    private static final Class<?> TILE = legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.class;
    private static final Class<?> FURNACE_CONTAINER = legacyconnector.v1_12_2.net.minecraft.inventory.ContainerFurnace.class;
    private static final Class<?> BIOME = legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.class;

    private static final String MC = "net/minecraft/";
    private static final String SET_BLOCK_STATE = MC + "world/World.func_180501_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;I)Z";
    private static final String ITEM_HURT = MC + "entity/item/EntityItem.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z";
    private static final String PLAYER_UPDATE = MC + "entity/player/EntityPlayer.func_70071_h_()V";
    private static final String PLAYER_EYES = MC + "entity/player/EntityPlayer.func_70047_e()F";
    private static final Class<?> SPAWNER = legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic.class;
    private static final String SPAWNER_ACTIVE_KEY = MC + "tileentity/MobSpawnerBaseLogic.func_98279_f()Z#";

    // ---- gravity constants: a hook answers the number in place of the constant; the modern gravity is scaled by answer / constant

    private static Site gravity(String label, String key) {
        return CoremodSites.site(label, new Class<?>[] {ENTITY, double.class}, key, key.replace("#const:", "#after:ldc ")).returns(double.class);
    }

    // the item entity constant is CoremodSites1122.GRAVITY_ITEM
    public static final Site GRAVITY_FALLING_BLOCK = gravity("falling block gravity constant", MC + "entity/item/EntityFallingBlock.func_70071_h_()V#const:0.03999999910593033");
    public static final Site GRAVITY_TNT = gravity("primed TNT gravity constant", MC + "entity/item/EntityTNTPrimed.func_70071_h_()V#const:0.03999999910593033");
    public static final Site GRAVITY_MINECART = gravity("minecart gravity constant", MC + "entity/item/EntityMinecart.func_70071_h_()V#const:0.03999999910593033");
    public static final Site GRAVITY_XP_ORB = gravity("experience orb gravity constant", MC + "entity/item/EntityXPOrb.func_70071_h_()V#const:0.029999999329447746");
    public static final Site GRAVITY_ARROW = gravity("arrow gravity constant", MC + "entity/projectile/EntityArrow.func_70071_h_()V#const:0.05000000074505806");
    public static final Site GRAVITY_LLAMA_SPIT = gravity("llama spit gravity constant", MC + "entity/projectile/EntityLlamaSpit.func_70071_h_()V#const:0.05999999865889549");
    public static final Site GRAVITY_SHULKER_BULLET = gravity("shulker bullet gravity constant", MC + "entity/projectile/EntityShulkerBullet.func_70071_h_()V#const:0.04");
    public static final Site GRAVITY_BOAT = gravity("boat gravity constant", MC + "entity/item/EntityBoat.func_184450_w()V#const:-0.03999999910593033");
    /** EntityThrowable.getGravityVelocity: a float constant, only in throwables that keep 0.03 (snowballs, eggs, ender pearls). */
    public static final Site GRAVITY_THROWABLE = CoremodSites.site("throwable gravity constant", new Class<?>[] {ENTITY, float.class},
            CoremodSites.withSwapped(MC + "entity/projectile/EntityThrowable.func_70185_h()F#const:0.03",
                    MC + "entity/projectile/EntityThrowable.func_70185_h()F#after:ldc 0.03", MC + "entity/projectile/EntityThrowable.func_70185_h()F#tail")).returns(float.class);

    /** EntityItem.onUpdate, in place of {@code motionY -= 0.04}: a hook that applies the gravity itself (to the entity's live motion). */
    public static final Site ITEM_GRAVITY_APPLIED = CoremodSites.site("item entity gravity applied", new Class<?>[] {ENTITY},
            MC + "entity/item/EntityItem.func_70071_h_()V#const:0.03999999910593033").returns(void.class);

    private static final boolean GRAVITY_LISTED = GRAVITY_FALLING_BLOCK.listed() || GRAVITY_TNT.listed() || GRAVITY_MINECART.listed()
            || GRAVITY_XP_ORB.listed() || GRAVITY_ARROW.listed() || GRAVITY_LLAMA_SPIT.listed() || GRAVITY_SHULKER_BULLET.listed() || GRAVITY_BOAT.listed()
            || GRAVITY_THROWABLE.listed();

    /** Whether any gravity constant site has a hook (known from the start). */
    public static boolean gravityListed() {
        return GRAVITY_LISTED;
    }

    /** Entity.getGravity, last thing: the modern gravity scaled by the hook's answer over the 1.12.2 constant of this kind of entity. */
    public static double gravity(Entity entity, double gravity) {
        if (gravity == 0.0) return gravity;
        Site site;
        double constant;
        if (entity instanceof net.minecraft.world.entity.item.FallingBlockEntity) { site = GRAVITY_FALLING_BLOCK; constant = 0.03999999910593033; }
        else if (entity instanceof net.minecraft.world.entity.item.PrimedTnt) { site = GRAVITY_TNT; constant = 0.03999999910593033; }
        else if (entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart) { site = GRAVITY_MINECART; constant = 0.03999999910593033; }
        else if (entity instanceof net.minecraft.world.entity.vehicle.Boat) { site = GRAVITY_BOAT; constant = -0.03999999910593033; }
        else if (entity instanceof net.minecraft.world.entity.ExperienceOrb) { site = GRAVITY_XP_ORB; constant = 0.029999999329447746; }
        else if (entity instanceof net.minecraft.world.entity.projectile.AbstractArrow) { site = GRAVITY_ARROW; constant = 0.05000000074505806; }
        else if (entity instanceof net.minecraft.world.entity.projectile.LlamaSpit) { site = GRAVITY_LLAMA_SPIT; constant = 0.05999999865889549; }
        else if (entity instanceof net.minecraft.world.entity.projectile.ShulkerBullet) { site = GRAVITY_SHULKER_BULLET; constant = 0.04; }
        else if (entity instanceof net.minecraft.world.entity.projectile.ThrowableProjectile && Math.abs(gravity - 0.03) < 1.0E-9) { site = GRAVITY_THROWABLE; constant = 0.03F; }
        else return gravity;
        if (!site.listed() || !site.active()) return gravity;
        Object legacy = EntityBridge1122.wrap(entity);
        if (legacy == null) return gravity;
        Object number = site == GRAVITY_THROWABLE ? (Object) (float) constant : (Object) constant;
        return site.replace(null, legacy, number) instanceof Number n ? gravity * (n.doubleValue() / constant) : gravity;
    }

    /** {@link #ITEM_GRAVITY_APPLIED}: true when a hook applied the gravity of this item entity (the game's own step is then left out). */
    public static boolean itemGravityApplied(net.minecraft.world.entity.item.ItemEntity item) {
        if (!ITEM_GRAVITY_APPLIED.listed() || !ITEM_GRAVITY_APPLIED.active()) return false;
        Object legacy = EntityBridge1122.wrap(item);
        return legacy != null && ITEM_GRAVITY_APPLIED.stands(legacy);
    }

    // ---- mob spawners

    /**
     * MobSpawnerBaseLogic.isActivated, the player test of every spawner (block and minecart), first thing: a hook after which the method returns decides whether
     * the spawner works; after any other the game looks for a player. 1.21: BaseSpawner.isNearPlayer. Values: the spawner.
     */
    public static final Site SPAWNER_ASKED = CoremodSites.site("mob spawner asked", new Class<?>[] {SPAWNER},
            CoremodSites.withSwapped(SPAWNER_ACTIVE_KEY + "head-cancel", SPAWNER_ACTIVE_KEY + "head", SPAWNER_ACTIVE_KEY + "after:aload 0")).returns(boolean.class);

    /** MobSpawnerBaseLogic.isActivated, last thing: a hook changes the answer. Values: the answer, the spawner. */
    public static final Site SPAWNER_ACTIVE = CoremodSites.site("mob spawner near a player", new Class<?>[] {boolean.class, SPAWNER},
            CoremodSites.withSwapped(SPAWNER_ACTIVE_KEY + "tail")).returns(boolean.class);

    /** Whether a coremod hooks MobSpawnerBaseLogic.isActivated. */
    public static boolean spawnerHooked() {
        return SPAWNER_ASKED.listed() || SPAWNER_ACTIVE.listed();
    }

    /**
     * {@link #SPAWNER_ASKED} and {@link #SPAWNER_ACTIVE}: the hooks' answer, or the game's. {@code cartView}: where the spawner keeps the view of a minecart's spawner (one element);
     * a block's spawner is that of its tile entity.
     */
    public static boolean spawnerActive(net.minecraft.world.level.BaseSpawner spawner, Object[] cartView, net.minecraft.world.level.Level level, BlockPos pos, boolean near) {
        if (!SPAWNER_ASKED.active() && !SPAWNER_ACTIVE.active()) return near;
        try {
            var world = WorldBridge1122.wrap(level);
            var legacyPos = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
            legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic logic = null;
            var owner = spawner.getOwner();
            if (owner == null || owner.right().isEmpty()) {
                if (world.getTileEntity(legacyPos) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityMobSpawner tile) logic = tile.getSpawnerBaseLogic();
            } else {
                if (cartView[0] == null) cartView[0] = new CartSpawner(spawner, owner.right().get());
                logic = (CartSpawner) cartView[0];
            }
            return logic == null ? near : spawnerActive(logic, near);
        } catch (RuntimeException | LinkageError e) {
            return near;
        }
    }

    /** The method: what it returned because of a hook at its start, or else the game's answer {@code near} with what the hooks at its end make of it. */
    static boolean spawnerActive(legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic logic, boolean near) {
        Boolean asked = SPAWNER_ASKED.active() ? SPAWNER_ASKED.answers(logic) : null;
        if (asked != null) return asked;
        return SPAWNER_ACTIVE.active() && SPAWNER_ACTIVE.modify(0, near, logic) instanceof Boolean b ? b : near;
    }

    /** The view of a minecart's spawner: at the cart, in its world. */
    private static final class CartSpawner extends legacyconnector.v1_12_2.net.minecraft.tileentity.MobSpawnerBaseLogic {
        private final Entity cart;

        CartSpawner(net.minecraft.world.level.BaseSpawner modern, Entity cart) {
            super(modern);
            this.cart = cart;
        }

        @Override
        public void broadcastEvent(int id) {
            cart.level().broadcastEntityEvent(cart, (byte) id);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.world.World getSpawnerWorld() {
            return WorldBridge1122.wrap(cart.level());
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos getSpawnerPosition() {
            return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(cart.blockPosition());
        }
    }

    // ---- blocks

    /** BlockFire.tickRate: the hook answers the base delay (1.21 adds the same random 0-9 ticks). */
    public static final Site FIRE_TICK = CoremodSites.site("fire tick delay", new Class<?>[0],
            CoremodSites.withSwapped(MC + "block/BlockFire.func_149738_a(Lnet/minecraft/world/World;)I#const:30"))
            .returns(int.class).plain();

    public static int fireTick(int value) {
        return FIRE_TICK.listed() && FIRE_TICK.active() && FIRE_TICK.replace(null) instanceof Number n ? n.intValue() : value;
    }

    /** IBlockState.getBlockHardness, last thing: the hook answers the hardness at a position. Values: hardness, world, position. */
    public static final Site HARDNESS = CoremodSites.site("block hardness at a position", new Class<?>[] {float.class, WORLD, BLOCK_POS},
            MC + "block/state/BlockStateContainer$StateImplementation.func_185887_b(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)F#tail").returns(float.class);

    private static final ThreadLocal<Boolean> IN_HARDNESS = new ThreadLocal<>();

    public static float hardness(net.minecraft.world.level.BlockGetter getter, BlockPos pos, float value) {
        if (!HARDNESS.listed() || !(getter instanceof Level level) || IN_HARDNESS.get() != null || !HARDNESS.active()) return value;
        IN_HARDNESS.set(Boolean.TRUE);
        try {
            return ((Number) HARDNESS.modify(0, value, WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos))).floatValue();
        } catch (RuntimeException | LinkageError e) {
            return value;
        } finally {
            IN_HARDNESS.remove();
        }
    }

    /** WorldServer.updateBlocks, before a block's random tick: false leaves the tick out. Values: world, position, state, the world's random. */
    public static final Site RANDOM_TICK = CoremodSites.site("random block tick allowed", new Class<?>[] {WORLD_SERVER, BLOCK_POS, STATE, java.util.Random.class},
            MC + "world/WorldServer.func_147456_g()V#after:getfield net/minecraft/world/WorldServer.field_73012_v Ljava/util/Random;").returns(boolean.class);

    public static boolean randomTickAllowed(net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (!RANDOM_TICK.listed() || !RANDOM_TICK.active()) return true;
        if (!(WorldBridge1122.wrap(level) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer world)) return true;
        Object[] a = RANDOM_TICK.answer(world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), StatesBridge1122.toLegacy(state), world.rand);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /**
     * Places where a mob or a tool changes a block (a sheep eats grass, a villager farms, a rabbit raids a carrot, an enderman picks a block up, a shovel
     * makes a path): false leaves the block alone. Values: world, position.
     */
    public static final Site BLOCK_CHANGE_ALLOWED = CoremodSites.site("mob or tool changes a block", new Class<?>[] {WORLD, BLOCK_POS},
            MC + "entity/ai/EntityAIEatGrass.func_75250_a()Z#after:ifeq",
            MC + "entity/ai/EntityAIEatGrass.func_75250_a()Z#after:if_acmpne",
            MC + "entity/ai/EntityAIHarvestFarmland.func_179488_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Z#after:ifge",
            MC + "entity/passive/EntityRabbit$AIRaidFarm.func_179488_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Z#after:ifeq",
            MC + "entity/monster/EntityEnderman$AITakeBlock.func_75246_d()V#after:ifeq",
            MC + "item/ItemSpade.func_180614_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/util/EnumHand;Lnet/minecraft/util/EnumFacing;FFF)Lnet/minecraft/util/EnumActionResult;#after:if_acmpne").returns(boolean.class);

    public static boolean blockChangeAllowed(net.minecraft.world.level.LevelReader reader, BlockPos pos) {
        if (!BLOCK_CHANGE_ALLOWED.listed() || !(reader instanceof Level level) || !BLOCK_CHANGE_ALLOWED.active()) return true;
        Object[] a = BLOCK_CHANGE_ALLOWED.answer(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** World.setBlockState, last thing: the block at a position changed. Values: world, position, the new state, the update flags. */
    public static final Site BLOCK_CHANGED = CoremodSites.site("block changed in the world", new Class<?>[] {WORLD, BLOCK_POS, STATE, int.class},
            SET_BLOCK_STATE + "#tail").returns(void.class);
    /** The same place, for a hook that answers what the method returns. Values: true, then as {@link #BLOCK_CHANGED}. */
    public static final Site BLOCK_CHANGED_ANSWER = CoremodSites.site("block changed in the world (answer)", new Class<?>[] {boolean.class, WORLD, BLOCK_POS, STATE, int.class},
            SET_BLOCK_STATE + "#tail").returns(boolean.class);

    private static final ThreadLocal<Boolean> IN_BLOCK_CHANGED = new ThreadLocal<>();

    /** World.setBlockState, first thing: the block still stands as it was. Values: world, position, the new state, the update flags. */
    public static final Site BLOCK_CHANGING = CoremodSites.site("block about to change in the world", new Class<?>[] {WORLD, BLOCK_POS, STATE, int.class},
            SET_BLOCK_STATE + "#head", SET_BLOCK_STATE + "#after:aload 0", SET_BLOCK_STATE + "#after:aload 1").returns(void.class);

    /** {@link #BLOCK_CHANGING}. A hook that sets a block itself comes back here, as it did in 1.12.2. */
    public static void blockChanging(Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int flags) {
        if (!BLOCK_CHANGING.active()) return;
        BLOCK_CHANGING.fire(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable()),
                StatesBridge1122.toLegacy(state), flags);
    }

    /** {@link #BLOCK_CHANGED} and {@link #BLOCK_CHANGED_ANSWER}: what the method returns, true unless a hook says otherwise. */
    public static boolean blockChanged(Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int flags) {
        boolean told = BLOCK_CHANGED.active(), answers = BLOCK_CHANGED_ANSWER.active();
        if (!told && !answers || IN_BLOCK_CHANGED.get() != null) return true;
        IN_BLOCK_CHANGED.set(Boolean.TRUE);
        try {
            var world = WorldBridge1122.wrap(level);
            var at = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable());
            var now = StatesBridge1122.toLegacy(state);
            if (told) BLOCK_CHANGED.fire(world, at, now, flags);
            return !answers || !Boolean.FALSE.equals(BLOCK_CHANGED_ANSWER.modify(0, Boolean.TRUE, world, at, now, flags));
        } finally {
            IN_BLOCK_CHANGED.remove();
        }
    }

    /** World.mayPlace, first thing: what the method returns there is whether the block may be placed. Values: world, block, position. */
    public static final Site MAY_PLACE = CoremodSites.site("block may be placed", new Class<?>[] {WORLD, BLOCK, BLOCK_POS},
            MC + "world/World.func_190527_a(Lnet/minecraft/block/Block;Lnet/minecraft/util/math/BlockPos;ZLnet/minecraft/util/EnumFacing;Lnet/minecraft/entity/Entity;)Z#after:aload 2")
            .returns(boolean.class);

    /** {@link #MAY_PLACE}, or null when the game decides. */
    public static Boolean mayPlace(Level level, net.minecraft.world.level.block.state.BlockState state, BlockPos pos) {
        if (!MAY_PLACE.listed() || !MAY_PLACE.active()) return null;
        return mayPlace(WorldBridge1122.wrap(level), StatesBridge1122.legacyBlock(state), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
    }

    static Boolean mayPlace(Object world, Object block, Object pos) {
        return MAY_PLACE.answersOr(said -> said ? null : false, world, block, pos);
    }

    // ---- world rules with a season: the hooks take a state object of their own, answered by a hook of the same coremod in the same method

    private static final String FREEZE = MC + "world/World.func_175670_e(Lnet/minecraft/util/math/BlockPos;Z)Z#";
    private static final String SNOW = MC + "world/World.func_175708_f(Lnet/minecraft/util/math/BlockPos;Z)Z#";
    private static final String RAIN = MC + "world/World.func_175727_C(Lnet/minecraft/util/math/BlockPos;)Z#";
    private static final String GET_BIOME = "replace:func_180494_b(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/world/biome/Biome;";

    /** World.canBlockFreezeBody / canSnowAtBody / isRainingAt: a hook in place of the biome look-up answers a state object for the other hook. Value: world. */
    public static final Site WORLD_STATE = CoremodSites.site("world state for freezing, snow and rain", new Class<?>[] {WORLD},
            FREEZE + GET_BIOME, SNOW + GET_BIOME, RAIN + GET_BIOME);
    /** World.canBlockFreezeBody, the whole check: the hook answers it. Values: world, position, "must be at the water's edge", state. */
    public static final Site FREEZES = CoremodSites.site("water freezes (whole check)", new Class<?>[] {WORLD, BLOCK_POS, boolean.class, Object.class},
            FREEZE + "const:1").returns(boolean.class).plain();
    /** World.canSnowAtBody, the whole check. Values: world, position, "check the light", state. */
    public static final Site SNOWS = CoremodSites.site("snow settles (whole check)", new Class<?>[] {WORLD, BLOCK_POS, boolean.class, Object.class},
            SNOW + "const:1").returns(boolean.class).plain();
    /** World.isRainingAt, after the sky and height checks, in place of the biome's rain check. Values: world, position, state. */
    public static final Site RAINS = CoremodSites.site("rain at a position (biome check)", new Class<?>[] {WORLD, BLOCK_POS, Object.class},
            RAIN + "replace:func_76738_d()Z").returns(boolean.class);

    private static final ThreadLocal<Boolean> IN_WORLD_RULE = new ThreadLocal<>();

    /** The answer of {@code site} for a position, or null when there is no hook (the game decides). */
    public static Boolean worldRule(Site site, net.minecraft.world.level.LevelReader reader, BlockPos pos, Boolean flag) {
        if (!site.listed() || !(reader instanceof Level level) || IN_WORLD_RULE.get() != null || !site.active()) return null;
        IN_WORLD_RULE.set(Boolean.TRUE);
        try {
            var world = WorldBridge1122.wrap(level);
            Object state = WORLD_STATE.active() ? WORLD_STATE.replace(null, world) : null;
            var legacyPos = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
            Object[] a = flag == null ? site.answer(world, legacyPos, state) : site.answer(world, legacyPos, flag.booleanValue(), state);
            return a != null && a[0] instanceof Boolean b ? b : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        } finally {
            IN_WORLD_RULE.remove();
        }
    }

    // ---- mob goals

    /** EntityAICreeperSwell.shouldExecute, on the "target close by" path: false keeps the creeper from swelling. Value: the creeper. */
    public static final Site CREEPER_SWELLS = CoremodSites.site("creeper swells near its target", new Class<?>[] {LIVING},
            MC + "entity/ai/EntityAICreeperSwell.func_75250_a()Z#after:ifge").returns(boolean.class);
    /** EntityAICreeperSwell.updateTask, first thing: false stops the swelling. Values: the creeper, its target (or null). */
    public static final Site CREEPER_TARGET = CoremodSites.site("creeper keeps its target", new Class<?>[] {LIVING, LIVING},
            MC + "entity/ai/EntityAICreeperSwell.func_75246_d()V#after:getfield net/minecraft/entity/ai/EntityAICreeperSwell.field_75268_b Lnet/minecraft/entity/EntityLivingBase;")
            .returns(boolean.class);

    public static boolean creeperSwells(net.minecraft.world.entity.monster.Creeper creeper) {
        if (!CREEPER_SWELLS.listed() || !CREEPER_SWELLS.active()) return true;
        Object legacy = EntityBridge1122.wrap(creeper);
        Object[] a = legacy == null ? null : CREEPER_SWELLS.answer(legacy);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    public static boolean creeperKeepsTarget(net.minecraft.world.entity.monster.Creeper creeper, LivingEntity target) {
        if (!CREEPER_TARGET.listed() || !CREEPER_TARGET.active()) return true;
        Object legacy = EntityBridge1122.wrap(creeper);
        Object[] a = legacy == null ? null : CREEPER_TARGET.answer(legacy, target == null ? null : EntityBridge1122.wrap(target));
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** EntityAITempt.isTempting, last thing: the hook answers whether the stack tempts. Values: the answer, the stack. */
    public static final Site TEMPTS = CoremodSites.site("item tempts an animal", new Class<?>[] {boolean.class, ITEM_STACK},
            MC + "entity/ai/EntityAITempt.func_188508_a(Lnet/minecraft/item/ItemStack;)Z#tail").returns(boolean.class);

    public static boolean tempts(boolean value, net.minecraft.world.item.ItemStack stack) {
        if (!TEMPTS.listed() || !TEMPTS.active()) return value;
        return Boolean.TRUE.equals(TEMPTS.modify(0, value, Stacks1122.view(stack)));
    }

    /** EntityLiving.updateEquipmentIfNeeded, after the picked-up stack was equipped: true keeps the mob from becoming persistent. Value: the stack. */
    public static final Site PICKUP_KEEPS_DESPAWN = CoremodSites.site("mob that picked up an item may still despawn", new Class<?>[] {ITEM_STACK},
            MC + "entity/EntityLiving.func_175445_a(Lnet/minecraft/entity/item/EntityItem;)V#after:fastore").returns(boolean.class);

    public static boolean pickupKeepsDespawn(net.minecraft.world.item.ItemStack stack) {
        if (!PICKUP_KEEPS_DESPAWN.listed() || !PICKUP_KEEPS_DESPAWN.active()) return false;
        Object[] a = PICKUP_KEEPS_DESPAWN.answer(Stacks1122.view(stack));
        return a != null && Boolean.TRUE.equals(a[0]);
    }

    // ---- entities

    /** Entity.createRunningParticles, first thing: false leaves the particles out. Value: the entity. */
    public static final Site RUNNING_PARTICLES = CoremodSites.site("running particles", new Class<?>[] {ENTITY},
            MC + "entity/Entity.func_174808_Z()V#after:aload 0").returns(boolean.class);

    public static boolean runningParticles(Entity entity) {
        if (!RUNNING_PARTICLES.listed() || !RUNNING_PARTICLES.active()) return true;
        Object legacy = EntityBridge1122.wrap(entity);
        Object[] a = legacy == null ? null : RUNNING_PARTICLES.answer(legacy);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** Entity.doBlockCollisions, after each block's onEntityCollision. Values: the position, the entity. */
    public static final Site INSIDE_BLOCK = CoremodSites.site("entity inside a block", new Class<?>[] {BLOCK_POS, ENTITY},
            MC + "entity/Entity.func_145775_I()V#after:aload 0").returns(void.class);

    public static void insideBlock(Entity entity, BlockPos pos) {
        if (!INSIDE_BLOCK.active()) return;
        Object legacy = EntityBridge1122.wrap(entity);
        if (legacy != null) INSIDE_BLOCK.fire(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable()), legacy);
    }

    /** EntityItem.attackEntityFrom, first thing: a hook after which the method returns ends the damage with that answer. Values: the item entity, source, amount. */
    public static final Site ITEM_ENTITY_HURT = CoremodSites.site("item entity damaged", new Class<?>[] {ENTITY_ITEM, DAMAGE, float.class},
            ITEM_HURT + "#after:aload 1", ITEM_HURT + "#after:aload 0", ITEM_HURT + "#head").returns(boolean.class);

    /** {@link #ITEM_ENTITY_HURT}: what the method returned because of a hook, or null when the game goes on. */
    public static Boolean itemEntityHurt(net.minecraft.world.entity.item.ItemEntity item, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!ITEM_ENTITY_HURT.listed() || !ITEM_ENTITY_HURT.active()) return null;
        if (!(EntityBridge1122.wrap(item) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem legacy)) return null;
        return ITEM_ENTITY_HURT.answers(legacy, legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source), amount);
    }

    /** EntityItemFrame.processInitialInteract, first thing. Values: player, hand. */
    public static final Site ITEM_FRAME_USED = CoremodSites.site("item frame used", new Class<?>[] {PLAYER, HAND},
            MC + "entity/item/EntityItemFrame.func_184230_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;)Z#after:aload 2").returns(void.class);

    public static void itemFrameUsed(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (!ITEM_FRAME_USED.active()) return;
        Object legacy = EntityBridge1122.wrap(player);
        if (legacy != null) ITEM_FRAME_USED.fire(legacy, legacyconnector.v1_12_2.net.minecraft.util.EnumHand.mcc$of(hand));
    }

    /** EntityLivingBase.attemptTeleport, after the landing spot was found free: false sends the entity back. Values: entity, the x, y, z it left. */
    public static final Site TELEPORT_ALLOWED = CoremodSites.site("random teleport allowed", new Class<?>[] {LIVING, double.class, double.class, double.class},
            MC + "entity/EntityLivingBase.func_184595_k(DDD)Z#after:ifeq").returns(boolean.class);

    /** Where the entity of the random teleport running on this thread stood before it (1.21 keeps it in locals the landing check cannot see). */
    private static final ThreadLocal<double[]> TELEPORT_FROM = new ThreadLocal<>();

    public static void teleportStart(LivingEntity entity) {
        TELEPORT_FROM.set(new double[] {entity.getX(), entity.getY(), entity.getZ()});
    }

    public static boolean teleportAllowed(LivingEntity entity) {
        double[] from = TELEPORT_FROM.get();
        if (from == null || !TELEPORT_ALLOWED.listed() || !TELEPORT_ALLOWED.active()) return true;
        Object legacy = EntityBridge1122.wrap(entity);
        Object[] a = legacy == null ? null : TELEPORT_ALLOWED.answer(legacy, from[0], from[1], from[2]);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    public static void teleportEnd() {
        TELEPORT_FROM.remove();
    }

    /** EntityLivingBase.onItemUseFinish, first thing. Value: the entity. */
    public static final Site ITEM_USE_FINISHED = CoremodSites.site("item use finished", new Class<?>[] {LIVING},
            MC + "entity/EntityLivingBase.func_71036_o()V#after:aload 0").returns(void.class);

    public static void itemUseFinished(LivingEntity entity) {
        if (!ITEM_USE_FINISHED.active()) return;
        Object legacy = EntityBridge1122.wrap(entity);
        if (legacy != null) ITEM_USE_FINISHED.fire(legacy);
    }

    /** EntityPlayer.getArmorVisibility, for each worn piece: true counts the piece as not worn. Values: the player, the stack. */
    public static final Site ARMOR_PIECE_HIDDEN = CoremodSites.site("armour piece counted as not worn", new Class<?>[] {ENTITY, ITEM_STACK},
            MC + "entity/player/EntityPlayer.func_82243_bO()F#after:ifne").returns(boolean.class);

    public static boolean armorPieceHidden(Entity entity, net.minecraft.world.item.ItemStack stack) {
        if (!ARMOR_PIECE_HIDDEN.listed() || !ARMOR_PIECE_HIDDEN.active()) return false;
        Object legacy = EntityBridge1122.wrap(entity);
        Object[] a = legacy == null ? null : ARMOR_PIECE_HIDDEN.answer(legacy, Stacks1122.view(stack));
        return a != null && Boolean.TRUE.equals(a[0]);
    }

    /**
     * EntityPlayer / EntityPlayerMP.onUpdate, before the open container's validity check: false keeps the container open. Value: the player. A hook can sit
     * first thing, after the super call (the player) or after the container sent its changes (the server player).
     */
    public static final Site CONTAINER_KEPT = CoremodSites.site("open container kept", new Class<?>[] {PLAYER},
            MC + "entity/player/EntityPlayer.func_70071_h_()V#after:aload 0",
            MC + "entity/player/EntityPlayer.func_70071_h_()V#after:invokespecial net/minecraft/entity/EntityLivingBase.func_70071_h_()V",
            MC + "entity/player/EntityPlayerMP.func_70071_h_()V#after:invokevirtual net/minecraft/inventory/Container.func_75142_b()V").returns(boolean.class);

    public static boolean containerChecked(net.minecraft.world.entity.player.Player player) {
        if (!CONTAINER_KEPT.listed() || !CONTAINER_KEPT.active()) return true;
        Object legacy = EntityBridge1122.wrap(player);
        Object[] a = legacy == null ? null : CONTAINER_KEPT.answer(legacy);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** EntityPlayer.onUpdate, {@code noClip = isSpectator()}: the hook answers noClip. Values: the spectator flag, the player. */
    public static final Site PLAYER_NO_CLIP = CoremodSites.site("player moves through blocks", new Class<?>[] {boolean.class, PLAYER},
            MC + "entity/player/EntityPlayer.func_70071_h_()V#after:invokevirtual net/minecraft/entity/player/EntityPlayer.func_175149_v()Z").returns(boolean.class);

    public static boolean playerNoClip(net.minecraft.world.entity.player.Player player, boolean value) {
        if (!PLAYER_NO_CLIP.listed() || !PLAYER_NO_CLIP.active()) return value;
        Object legacy = EntityBridge1122.wrap(player);
        return legacy == null ? value : Boolean.TRUE.equals(PLAYER_NO_CLIP.modify(0, value, legacy));
    }

    /** FoodStats.onUpdate, the naturalRegeneration rule: the hook answers it. Values: player, the rule's value. */
    public static final Site NATURAL_REGENERATION = CoremodSites.site("natural regeneration", new Class<?>[] {PLAYER, boolean.class},
            MC + "util/FoodStats.func_75118_a(Lnet/minecraft/entity/player/EntityPlayer;)V#after:iload 3").returns(boolean.class);

    public static boolean naturalRegeneration(net.minecraft.world.entity.player.Player player, boolean value) {
        if (!NATURAL_REGENERATION.listed() || !NATURAL_REGENERATION.active()) return value;
        Object legacy = EntityBridge1122.wrap(player);
        return legacy == null ? value : Boolean.TRUE.equals(NATURAL_REGENERATION.modify(1, legacy, value));
    }

    // ---- elytra flight

    /** EntityLivingBase.updateElytra, the flag before it is stored: the hook answers it. Values: the entity, the flag. */
    public static final Site ELYTRA_FLAG = CoremodSites.site("elytra flight flag", new Class<?>[] {LIVING, boolean.class},
            MC + "entity/EntityLivingBase.func_184616_r()V#after:istore 1").returns(boolean.class);

    public static boolean elytraFlag(LivingEntity entity, boolean flag) {
        if (!ELYTRA_FLAG.listed() || !ELYTRA_FLAG.active()) return flag;
        Object legacy = EntityBridge1122.wrap(entity);
        return legacy == null ? flag : Boolean.TRUE.equals(ELYTRA_FLAG.modify(1, legacy, flag));
    }

    /**
     * The chest slot, where the game looks for an elytra (EntityLivingBase.updateElytra, the server's start-flying packet, the client's start check): the hook
     * answers the stack that counts. Values: the stack, the entity.
     */
    public static final Site ELYTRA_STACK = CoremodSites.site("stack worn as an elytra", new Class<?>[] {ITEM_STACK, LIVING},
            MC + "entity/EntityLivingBase.func_184616_r()V#after:invokevirtual net/minecraft/entity/EntityLivingBase.func_184582_a(Lnet/minecraft/inventory/EntityEquipmentSlot;)Lnet/minecraft/item/ItemStack;",
            MC + "network/NetHandlerPlayServer.func_147357_a(Lnet/minecraft/network/play/client/CPacketEntityAction;)V#after:invokevirtual net/minecraft/entity/player/EntityPlayerMP.func_184582_a("
                    + "Lnet/minecraft/inventory/EntityEquipmentSlot;)Lnet/minecraft/item/ItemStack;",
            MC + "client/entity/EntityPlayerSP.func_70636_d()V#after:invokevirtual net/minecraft/client/entity/EntityPlayerSP.func_184582_a(Lnet/minecraft/inventory/EntityEquipmentSlot;)"
                    + "Lnet/minecraft/item/ItemStack;").returns(ITEM_STACK);

    public static net.minecraft.world.item.ItemStack elytraStack(LivingEntity entity, net.minecraft.world.item.ItemStack stack) {
        if (!ELYTRA_STACK.listed() || !ELYTRA_STACK.active()) return stack;
        Object legacy = EntityBridge1122.wrap(entity);
        if (legacy == null) return stack;
        Object r = ELYTRA_STACK.modify(0, Stacks1122.view(stack), legacy);
        return r instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s ? Stacks1122.toModernLive(s) : stack;
    }

    /** NetHandlerPlayServer, the start-flying packet, with the chest stack in hand. Values: the stack, the player. */
    public static final Site ELYTRA_START_SERVER = CoremodSites.site("player asks to start gliding", new Class<?>[] {ITEM_STACK, PLAYER_MP},
            MC + "network/NetHandlerPlayServer.func_147357_a(Lnet/minecraft/network/play/client/CPacketEntityAction;)V#after:aload 2").returns(void.class);
    /** EntityPlayerSP.onLivingUpdate, with the chest stack in hand. Value: the player. */
    public static final Site ELYTRA_START_CLIENT = CoremodSites.site("player may start gliding (client)", new Class<?>[] {PLAYER},
            MC + "client/entity/EntityPlayerSP.func_70636_d()V#after:astore 8",
            // the same store in Forge's class (Forge adds a local before it, so the chest stack is local 9)
            MC + "client/entity/EntityPlayerSP.func_70636_d()V#after:astore 9").returns(void.class);

    public static void elytraStart(Site site, net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack) {
        if (!site.active()) return;
        Object legacy = EntityBridge1122.wrap(player);
        if (legacy == null) return;
        if (site == ELYTRA_START_SERVER) site.fire(Stacks1122.view(stack), legacy);
        else site.fire(legacy);
    }

    /** EntityLivingBase.onLivingUpdate, before the elytra update; EntityPlayerSP.onLivingUpdate, before the client's elytra check. Value: the entity. */
    public static final Site ELYTRA_UPDATE = CoremodSites.site("before the elytra update", new Class<?>[] {LIVING},
            MC + "entity/EntityLivingBase.func_70636_d()V#after:aload 0").returns(void.class);
    public static final Site ELYTRA_UPDATE_CLIENT = CoremodSites.site("before the elytra check (client)", new Class<?>[] {LIVING},
            MC + "client/entity/EntityPlayerSP.func_70636_d()V#after:invokevirtual net/minecraft/client/entity/EntityPlayerSP.func_184582_a("
                    + "Lnet/minecraft/inventory/EntityEquipmentSlot;)Lnet/minecraft/item/ItemStack;").returns(void.class);

    public static void entityFires(Site site, Entity entity) {
        if (!site.active()) return;
        Object legacy = EntityBridge1122.wrap(entity);
        if (legacy != null) site.fire(legacy);
    }

    // ---- enchantments and potions

    /** EnchantmentHelper.applyThornEnchantments, last thing (the hurt entity's effects). Values: the hurt entity, the attacker. */
    public static final Site USER_HURT = CoremodSites.site("effects of a hurt entity", new Class<?>[] {LIVING, ENTITY},
            MC + "enchantment/EnchantmentHelper.func_151384_a(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;)V#tail").returns(void.class);
    /** EnchantmentHelper.applyArthropodEnchantments, last thing (the attacker's effects). Values: the attacker, the target. */
    public static final Site TARGET_DAMAGED = CoremodSites.site("effects of an attacker that hit", new Class<?>[] {LIVING, ENTITY},
            MC + "enchantment/EnchantmentHelper.func_151385_b(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;)V#tail").returns(void.class);

    public static void postAttack(Entity target, net.minecraft.world.damagesource.DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker == null) return;
        if (target instanceof LivingEntity hurt && USER_HURT.active()) {
            Object a = EntityBridge1122.wrap(hurt), b = EntityBridge1122.wrap(attacker);
            if (a != null && b != null) USER_HURT.fire(a, b);
        }
        if (attacker instanceof LivingEntity living && TARGET_DAMAGED.active()) {
            Object a = EntityBridge1122.wrap(living), b = EntityBridge1122.wrap(target);
            if (a != null && b != null) TARGET_DAMAGED.fire(a, b);
        }
    }

    /** ContainerRepair.updateRepairOutput, the enchantment's maximum level (both reads): the hook answers it. Value: the enchantment. */
    public static final Site ANVIL_MAX_LEVEL = CoremodSites.site("enchantment level cap in the anvil", new Class<?>[] {ENCHANTMENT},
            MC + "inventory/ContainerRepair.func_82848_d()V#replace:func_77325_b()I").returns(int.class).plain();

    public static int anvilMaxLevel(net.minecraft.world.item.enchantment.Enchantment enchantment, int value) {
        if (!ANVIL_MAX_LEVEL.listed() || !ANVIL_MAX_LEVEL.active()) return value;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return value;
        var key = server.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getKey(enchantment);
        if (key == null) return value;
        var legacy = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByLocation(key.toString());
        return legacy == null ? value : ANVIL_MAX_LEVEL.replace(null, legacy) instanceof Number n ? n.intValue() : value;
    }

    /** PotionEffect.doesShowParticles, last thing: the hook answers it. Values: the answer, the effect. */
    public static final Site EFFECT_PARTICLES = CoremodSites.site("potion effect particles shown", new Class<?>[] {boolean.class, POTION_EFFECT},
            MC + "potion/PotionEffect.func_188418_e()Z#tail").returns(boolean.class);

    public static boolean effectParticles(net.minecraft.world.effect.MobEffectInstance effect, boolean value) {
        if (!EFFECT_PARTICLES.listed() || !EFFECT_PARTICLES.active()) return value;
        var legacy = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(effect);
        return legacy == null ? value : Boolean.TRUE.equals(EFFECT_PARTICLES.modify(0, value, legacy));
    }

    /** EntityPotion.applySplash, before an instant effect hits an entity: true leaves it out. Values: the potion, the entity, the effect. */
    public static final Site SPLASH_INSTANT = CoremodSites.site("splash potion instant effect", new Class<?>[] {POTION_ENTITY, LIVING, POTION_EFFECT},
            MC + "entity/projectile/EntityPotion.func_190543_a(Lnet/minecraft/util/math/RayTraceResult;Ljava/util/List;)V#after:dload 9").returns(boolean.class);
    /** EntityPotion.applySplash, before a lasting effect is added: true leaves it out. Values: the potion, the entity, the effect. */
    public static final Site SPLASH_EFFECT = CoremodSites.site("splash potion effect added", new Class<?>[] {POTION_ENTITY, LIVING, POTION_EFFECT},
            MC + "entity/projectile/EntityPotion.func_190543_a(Lnet/minecraft/util/math/RayTraceResult;Ljava/util/List;)V#after:invokespecial net/minecraft/potion/PotionEffect.<init>("
                    + "Lnet/minecraft/potion/Potion;IIZZ)V").returns(boolean.class);

    public static boolean splashCancelled(Site site, Entity potion, LivingEntity target, net.minecraft.world.effect.MobEffectInstance effect) {
        if (!site.listed() || !site.active()) return false;
        Object p = EntityBridge1122.wrap(potion), t = EntityBridge1122.wrap(target);
        var e = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(effect);
        return p != null && t != null && e != null && site.cancels(p, t, e);
    }

    // ---- server and entity update events

    /** PlayerList.updateTimeAndWeatherForPlayer, first thing (the world info a joining or changing player gets). Value: the player. */
    public static final Site WORLD_INFO_SENT = CoremodSites.site("world info sent to a player", new Class<?>[] {PLAYER_MP},
            MC + "server/management/PlayerList.func_72354_b(Lnet/minecraft/entity/player/EntityPlayerMP;Lnet/minecraft/world/WorldServer;)V#head").returns(void.class);
    /** PlayerList.addOp / removeOp, first thing. Values: the player list, the profile. */
    public static final Site OPS_CHANGED = CoremodSites.site("operator list changed", new Class<?>[] {PLAYER_LIST, com.mojang.authlib.GameProfile.class},
            MC + "server/management/PlayerList.func_152605_a(Lcom/mojang/authlib/GameProfile;)V#after:aload 0",
            MC + "server/management/PlayerList.func_152610_b(Lcom/mojang/authlib/GameProfile;)V#after:aload 0").returns(void.class);

    public static void opsChanged(com.mojang.authlib.GameProfile profile) {
        if (!OPS_CHANGED.active()) return;
        var server = legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance();
        var list = server == null ? null : server.getPlayerList();
        if (list != null) OPS_CHANGED.fire(list, profile);
    }

    /** World.updateEntities / updateEntityWithOptionalForce, before an entity's onUpdate: true leaves the update out. Value: the entity. */
    public static final Site ENTITY_UPDATE_START = CoremodSites.site("entity update (start)", new Class<?>[] {ENTITY},
            MC + "world/World.func_72939_s()V#after:aload 2",
            MC + "world/World.func_72866_a(Lnet/minecraft/entity/Entity;Z)V#after:aload 1").returns(boolean.class);
    /** The same methods, after the entity's onUpdate. Value: the entity. */
    public static final Site ENTITY_UPDATE_END = CoremodSites.site("entity update (end)", new Class<?>[] {ENTITY},
            MC + "world/World.func_72939_s()V#after:invokevirtual net/minecraft/entity/Entity.func_70071_h_()V",
            MC + "world/World.func_72866_a(Lnet/minecraft/entity/Entity;Z)V#after:invokevirtual net/minecraft/entity/Entity.func_70071_h_()V").returns(void.class);
    /** NetHandlerPlayServer.update, before the player's onUpdateEntity (the full player tick): true leaves it out. Value: the player. */
    public static final Site PLAYER_UPDATE_START = CoremodSites.site("player update (start)", new Class<?>[] {PLAYER_MP},
            MC + "network/NetHandlerPlayServer.func_73660_a()V#after:getfield net/minecraft/network/NetHandlerPlayServer.field_147369_b Lnet/minecraft/entity/player/EntityPlayerMP;")
            .returns(boolean.class);
    /** The same method, after the player's onUpdateEntity. Value: the player. */
    public static final Site PLAYER_UPDATE_END = CoremodSites.site("player update (end)", new Class<?>[] {PLAYER_MP},
            MC + "network/NetHandlerPlayServer.func_73660_a()V#after:invokevirtual net/minecraft/entity/player/EntityPlayerMP.func_71127_g()V").returns(void.class);

    /** True when a hook of {@code site} answered true for the entity (the update is left out). */
    public static boolean updateCancelled(Site site, Entity entity) {
        if (!site.listed() || !site.active()) return false;
        Object legacy = EntityBridge1122.wrap(entity);
        return legacy != null && site.cancels(legacy);
    }

    // ---- shim classes (called from the 1.12.2 shim, which stands in for the patched class)

    /** TileEntity.validate / invalidate, first thing. Value: the tile entity. */
    public static final Site TILE_VALIDATE = CoremodSites.site("tile entity validated", new Class<?>[] {TILE}, MC + "tileentity/TileEntity.func_145829_t()V#after:aload 0").returns(void.class);
    public static final Site TILE_INVALIDATE = CoremodSites.site("tile entity invalidated", new Class<?>[] {TILE}, MC + "tileentity/TileEntity.func_145843_s()V#after:aload 0").returns(void.class);

    /** ContainerFurnace.transferStackInSlot: a hook that carries the shift click out itself answers the result. Values: container, player, slot index. */
    public static final Site FURNACE_SHIFT_CLICK = CoremodSites.site("furnace shift click", new Class<?>[] {FURNACE_CONTAINER, PLAYER, int.class},
            MC + "inventory/ContainerFurnace.func_82846_b(Lnet/minecraft/entity/player/EntityPlayer;I)Lnet/minecraft/item/ItemStack;#replace:get(I)Ljava/lang/Object;").returns(ITEM_STACK);

    // ---- the start of an entity's own tick, before it moves (a hook changes its motion there, for example the gravity of a mod's planet)

    private static Site tickStart(String label, String type) {
        return CoremodSites.site(label, new Class<?>[] {ENTITY}, MC + "entity/" + type + ".func_70071_h_()V#after:aload 0").returns(void.class);
    }

    /** Entity.onUpdate, first thing: in 1.12.2 every entity whose tick calls up reaches it. Value: the entity. */
    public static final Site TICK_START = tickStart("entity tick (start)", "Entity");
    /** The ticks that do not call Entity.onUpdate, each with its own first instruction. */
    public static final Site TICK_START_FALLING_BLOCK = tickStart("falling block tick (start)", "item/EntityFallingBlock");
    public static final Site TICK_START_TNT = tickStart("primed TNT tick (start)", "item/EntityTNTPrimed");
    public static final Site TICK_START_MINECART = tickStart("minecart tick (start)", "item/EntityMinecart");

    /** The place of an entity of the modern game: the ticks of 1.12.2 that did not call Entity.onUpdate have only their own. */
    static Site tickStartOf(Entity entity) {
        if (entity instanceof net.minecraft.world.entity.item.FallingBlockEntity) return TICK_START_FALLING_BLOCK;
        if (entity instanceof net.minecraft.world.entity.item.PrimedTnt) return TICK_START_TNT;
        if (entity instanceof net.minecraft.world.entity.vehicle.AbstractMinecart) return TICK_START_MINECART;
        return TICK_START;
    }

    /** EntityPlayer.onUpdate, first thing (before Forge's player tick event). Value: the player. */
    public static final Site PLAYER_TICK_START = CoremodSites.site("player tick (start)", new Class<?>[] {PLAYER}, PLAYER_UPDATE + "#head").returns(void.class);
    /** EntityPlayer.updateSize, last thing; onUpdate calls it last. Value: the player. */
    public static final Site PLAYER_SIZE_UPDATED = CoremodSites.site("player size updated", new Class<?>[] {PLAYER},
            MC + "entity/player/EntityPlayer.func_184808_cD()V#tail").returns(void.class);
    /** EntityPlayer.onUpdate, last thing. Value: the player. */
    public static final Site PLAYER_TICK_END = CoremodSites.site("player tick (end)", new Class<?>[] {PLAYER}, PLAYER_UPDATE + "#tail").returns(void.class);

    /** EntityPlayer.getEyeHeight, first thing: an answer other than null is the eye height. Value: the player. */
    public static final Site PLAYER_EYE_HEIGHT = CoremodSites.site("player eye height (given)", new Class<?>[] {PLAYER},
            PLAYER_EYES + "#after:aload 0", PLAYER_EYES + "#head").returns(Float.class);
    /** EntityPlayer.getEyeHeight, last thing: the hooks change the height. Values: the player, the height. */
    public static final Site PLAYER_EYE_HEIGHT_CHANGED = CoremodSites.site("player eye height (changed)", new Class<?>[] {PLAYER, float.class},
            PLAYER_EYES + "#tail").returns(float.class);
    private static final ThreadLocal<Boolean> IN_EYE_HEIGHT = new ThreadLocal<>();

    /** Whether a hook answers a player's eye height. */
    public static boolean eyeHeightListed() {
        return PLAYER_EYE_HEIGHT.listed() || PLAYER_EYE_HEIGHT_CHANGED.listed();
    }

    /**
     * {@link #PLAYER_EYE_HEIGHT}, {@link #PLAYER_EYE_HEIGHT_CHANGED}: the eye height of a player, or {@code height}. A hook that asks for the
     * eye height itself gets the game's.
     */
    public static float playerEyeHeight(Entity entity, float height) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player player) || IN_EYE_HEIGHT.get() != null || !made(player)) return height;
        boolean given = PLAYER_EYE_HEIGHT.active();
        boolean changed = PLAYER_EYE_HEIGHT_CHANGED.active();
        if (!given && !changed) return height;
        IN_EYE_HEIGHT.set(Boolean.TRUE);
        try {
            Object legacy = EntityBridge1122.wrap(entity);
            if (legacy == null) return height;
            Object[] answer = given ? PLAYER_EYE_HEIGHT.answer(legacy) : null;
            if (answer != null && answer[0] instanceof Float f) return Float.isFinite(f) ? f : height; // the patched method returned here
            return changed && PLAYER_EYE_HEIGHT_CHANGED.modify(1, legacy, height) instanceof Float f && Float.isFinite(f) ? f : height;
        } finally {
            IN_EYE_HEIGHT.remove();
        }
    }

    /** Whether a player is past its constructor. It need not be in the world: 1.12.2 asked a mod's fake player and one that logs in the same way. */
    static boolean made(net.minecraft.world.entity.player.Player player) {
        return player.getInventory() != null && player.inventoryMenu != null && (!(player instanceof net.minecraft.server.level.ServerPlayer s) || s.gameMode != null);
    }

    /** Wiring of the places that are an event of the modern game (called from {@link CoremodSites1122#register}). */
    static void register(net.neoforged.bus.api.IEventBus gameBus) {
        if (ENTITY_UPDATE_START.listed()) gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) -> {
            if (updateCancelled(ENTITY_UPDATE_START, e.getEntity())) e.setCanceled(true);
        });
        if (TICK_START.listed() || TICK_START_FALLING_BLOCK.listed() || TICK_START_TNT.listed() || TICK_START_MINECART.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) -> {
                Site site = tickStartOf(e.getEntity());
                if (site.listed() && site.active()) entityFires(site, e.getEntity());
            });
        }
        if (PLAYER_TICK_START.listed()) {
            gameBus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.tick.PlayerTickEvent.Pre e) -> entityFires(PLAYER_TICK_START, e.getEntity()));
        }
        if (PLAYER_SIZE_UPDATED.listed() || PLAYER_TICK_END.listed()) {
            gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e) -> {
                if (PLAYER_SIZE_UPDATED.listed()) entityFires(PLAYER_SIZE_UPDATED, e.getEntity());
                if (PLAYER_TICK_END.listed()) entityFires(PLAYER_TICK_END, e.getEntity());
            });
        }
        if (ENTITY_UPDATE_END.listed()) gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> entityFires(ENTITY_UPDATE_END, e.getEntity()));
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            Client.touch();
            CoremodSitesWhole1122.Client.touch();
            CoremodAsked1122.Client.touch();
            CoremodEnds1122.Client.touch();
            CoremodPackets1122.Client.touch();
            // the other client site classes of 1.12.2 (initialised here so the start report sees their keys)
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesClock1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodNameTags1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodClicks1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.touch();
            CoremodSitesModern1122.Client.touch();
            CoremodSitesWeather1122.touch();
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.Client.touch();
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.touch(); // shared with 1.7.10
        CoremodAsked1122.touch();
        CoremodSitesClicks.touch();
        CoremodEnds1122.touch();
        CoremodPackets1122.touch();
        CoremodSitesLimits1122.touch();
        CoremodSitesWhole1122.touch();
        CoremodSitesViewer1122.touch();
        CoremodSitesWhole1122.Saved.touch();
        CoremodSitesModern1122.touch();
        CoremodSitesGame1122.touch();
        CoremodSitesGame1122b.touch();
        CoremodSitesModern1122b.touch();
        CoremodSitesR8C1122.touch();
        CoremodSitesR9E1122.touch();
        CoremodSitesR9D1122.touch();
        CoremodSitesResults1122.register(gameBus);
    }

    /** The client places (their class is initialised on the client only). */
    public static final class Client {
        private Client() {}

        private static final String ER = MC + "client/renderer/EntityRenderer.";

        /** EntityRenderer.addRainParticles / renderRainSnow, the biome temperature: the hook answers it. Values: world, biome, position. */
        public static final Site RAIN_TEMPERATURE = CoremodSites.site("biome temperature for rain and snow (client)", new Class<?>[] {WORLD, BIOME, BLOCK_POS},
                ER + "func_78484_h()V#replace:func_180626_a(Lnet/minecraft/util/math/BlockPos;)F",
                ER + "func_78474_d(F)V#replace:func_180626_a(Lnet/minecraft/util/math/BlockPos;)F").returns(float.class);
        /** EntityRenderer.addRainParticles, the biome's rain check: the hook answers it. Values: world, biome. */
        public static final Site RAIN_PARTICLES = CoremodSites.site("biome rain particles (client)", new Class<?>[] {WORLD, BIOME},
                ER + "func_78484_h()V#replace:func_76738_d()Z").returns(boolean.class);

        static void touch() {
            RAIN_TEMPERATURE.listed();
        }

        /**
         * The precipitation the rain renderer and the rain sound ticker draw at a position after the hooks: {@code ticking} for the ticker (rain particles
         * and sounds only when the hook says the biome rains), else the renderer.
         */
        public static net.minecraft.world.level.biome.Biome.Precipitation precipitation(net.minecraft.world.level.biome.Biome biome, BlockPos pos,
                net.minecraft.world.level.biome.Biome.Precipitation value, boolean ticking) {
            boolean temperature = RAIN_TEMPERATURE.listed() && RAIN_TEMPERATURE.active();
            boolean particles = ticking && RAIN_PARTICLES.listed() && RAIN_PARTICLES.active();
            if (!temperature && !particles) return value;
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return value;
            try {
                var world = WorldBridge1122.wrap(level);
                var holder = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).wrapAsHolder(biome);
                Object legacyBiome = BiomeBridge1122.legacy(holder);
                if (legacyBiome == null) return value;
                boolean rains = value != net.minecraft.world.level.biome.Biome.Precipitation.NONE;
                if (particles) {
                    Object[] a = RAIN_PARTICLES.answer(world, legacyBiome);
                    if (a != null && a[0] instanceof Boolean b) rains = b;
                }
                if (!rains) return net.minecraft.world.level.biome.Biome.Precipitation.NONE;
                if (temperature && RAIN_TEMPERATURE.replace(null, world, legacyBiome, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos)) instanceof Number t) {
                    return t.floatValue() >= 0.15F ? net.minecraft.world.level.biome.Biome.Precipitation.RAIN : net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
                }
                return value == net.minecraft.world.level.biome.Biome.Precipitation.NONE ? net.minecraft.world.level.biome.Biome.Precipitation.RAIN : value;
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }
    }
}
