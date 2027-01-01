package org.kylebeep.legacyconnector.v1_12_2.bridge;

import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * The places of Minecraft 1.12.2's code where coremods put hooks, on the modern game: the 1.12.2 half of {@link CoremodSites} (same lists, same binding by
 * parameter type; only the offered values are 1.12.2 views). Nothing here knows a mod.
 */
public final class CoremodSites1122 {
    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> WORLD_SERVER = legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class;
    private static final Class<?> TOOL_MATERIAL = legacyconnector.v1_12_2.net.minecraft.item.Item.ToolMaterial.class;
    private static final String MATERIAL = "net/minecraft/item/Item$ToolMaterial.";

    /** Entity.onEntityUpdate, first thing. Values: the entity. */
    public static final Site ENTITY_TICK = CoremodSites.site("entity base tick", new Class<?>[] {ENTITY},
            "net/minecraft/entity/Entity.func_70030_z()V#after:aload 0", "net/minecraft/entity/Entity.func_70030_z()V#head");

    /** FML's SplashProgress.getHex, last thing: the hook answers a colour of the loading screen. Values: the colour, its name. */
    public static final Site SPLASH_COLOUR = CoremodSites.site("loading screen colour", new Class<?>[] {int.class, String.class},
            "net/minecraftforge/fml/client/SplashProgress.getHex(Ljava/lang/String;I)I#tail").returns(int.class);

    /** WorldServer.wakeAllPlayers, first thing. Values: the world. */
    public static final Site PLAYERS_WAKE = CoremodSites.site("all players wake up", new Class<?>[] {WORLD_SERVER},
            "net/minecraft/world/WorldServer.func_73053_d()V#after:aload 0", "net/minecraft/world/WorldServer.func_73053_d()V#head");

    /** The getters of Item.ToolMaterial, last thing: the hook answers the value. Values: the value, the material. */
    public static final Site MATERIAL_MAX_USES = CoremodSites.site("tool material uses", new Class<?>[] {int.class, TOOL_MATERIAL},
            MATERIAL + "func_77997_a()I#tail").returns(int.class);
    public static final Site MATERIAL_HARVEST_LEVEL = CoremodSites.site("tool material harvest level", new Class<?>[] {int.class, TOOL_MATERIAL},
            MATERIAL + "func_77996_d()I#tail").returns(int.class);
    public static final Site MATERIAL_ENCHANTABILITY = CoremodSites.site("tool material enchantability", new Class<?>[] {int.class, TOOL_MATERIAL},
            MATERIAL + "func_77995_e()I#tail").returns(int.class);
    public static final Site MATERIAL_EFFICIENCY = CoremodSites.site("tool material efficiency", new Class<?>[] {float.class, TOOL_MATERIAL},
            MATERIAL + "func_77998_b()F#tail").returns(float.class);
    public static final Site MATERIAL_ATTACK_DAMAGE = CoremodSites.site("tool material attack damage", new Class<?>[] {float.class, TOOL_MATERIAL},
            MATERIAL + "func_78000_c()F#tail").returns(float.class);

    private static final Class<?> WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> ENTITY_ITEM = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class;

    /** Forge's position-sensitive Block.getExplosionResistance, after its base result. */
    public static final Site BLOCK_RESISTANCE = CoremodSites.site("block explosion resistance", new Class<?>[] {float.class, WORLD, BLOCK_POS},
            "net/minecraft/block/Block.getExplosionResistance(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/entity/Entity;Lnet/minecraft/world/Explosion;)F#tail").returns(float.class);

    /** Forge's BlockFire.canCatchFire, after the block's side-sensitive flammability result. */
    public static final Site FIRE_CATCH = CoremodSites.site("block catches fire", new Class<?>[] {boolean.class, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, BLOCK_POS},
            "net/minecraft/block/BlockFire.canCatchFire(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z#after:invokevirtual net/minecraft/block/Block.isFlammable(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z").returns(boolean.class);

    public static final Site FIRE_BURN = CoremodSites.site("block flammability", new Class<?>[] {int.class, WORLD, BLOCK_POS},
            "net/minecraft/block/BlockFire.tryCatchFire(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;ILjava/util/Random;ILnet/minecraft/util/EnumFacing;)V#after:invokevirtual net/minecraft/block/Block.getFlammability(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)I",
            // Forge's Block.getFlammability, last thing (a coremod written against Forge's class hooks the block's method instead of the fire's call);
            // its answer reaches the fire through the same call. Forge's isFlammable (getFlammability > 0, asked by canCatchFire) is not re-asked.
            "net/minecraft/block/Block.getFlammability(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)I#tail").returns(int.class);
    public static final Site FIRE_SPREAD = CoremodSites.site("neighbor fire encouragement", new Class<?>[] {int.class, WORLD, BLOCK_POS, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class},
            "net/minecraft/block/BlockFire.func_176538_m(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)I#after:invokevirtual net/minecraft/block/Block.getFireSpreadSpeed(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)I").returns(int.class);
    /**
     * Forge's Block.getFireSpreadSpeed, last thing: the hook answers the neighbour's encouragement. Values: the value, the world, the NEIGHBOUR's position
     * (the block's own, where {@link #FIRE_SPREAD} gets the fire's), the face of the neighbour towards the fire. Place: the same call of the fire.
     */
    public static final Site FIRE_SPREAD_AT = CoremodSites.site("fire encouragement of a block", new Class<?>[] {int.class, WORLD, BLOCK_POS, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class},
            "net/minecraft/block/Block.getFireSpreadSpeed(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)I#tail").returns(int.class);

    /** World.isRainingAt, last thing: the hook answers the value. Values: the value, the world, the position. */
    public static final Site RAINING_AT = CoremodSites.site("rain at a position", new Class<?>[] {boolean.class, WORLD, BLOCK_POS},
            "net/minecraft/world/World.func_175727_C(Lnet/minecraft/util/math/BlockPos;)Z#tail").returns(boolean.class);

    /** World.canSnowAt, last thing: the hook answers the value. Values: the value, the world, the position. */
    public static final Site SNOW_AT = CoremodSites.site("snow at a position", new Class<?>[] {boolean.class, WORLD, BLOCK_POS},
            "net/minecraft/world/World.func_175708_f(Lnet/minecraft/util/math/BlockPos;Z)Z#tail").returns(boolean.class);

    /** EntityItem.onUpdate, first thing. Values: the item entity. */
    public static final Site ITEM_ENTITY_TICK = CoremodSites.site("item entity tick", new Class<?>[] {ENTITY_ITEM},
            "net/minecraft/entity/item/EntityItem.func_70071_h_()V#after:aload 0", "net/minecraft/entity/item/EntityItem.func_70071_h_()V#head");

    /**
     * The gravity constants themselves, where a hook stands in for the number (0.08 in the living travel, 0.04 item, 0.05 arrow): the modern gravity is scaled by
     * the hook's answer over that number (the same places as {@code CoremodSites.GRAVITY_*}, with 1.12.2 views). A hook put right after the number is loaded
     * gets it and returns the one to use. Values: the entity, the number.
     */
    public static final Site GRAVITY_LIVING = CoremodSites.site("living entity gravity constant (1.12.2)", new Class<?>[] {ENTITY, double.class},
            "net/minecraft/entity/EntityLivingBase.func_191986_a(FFF)V#const:0.08", "net/minecraft/entity/EntityLivingBase.func_191986_a(FFF)V#after:ldc 0.08");
    public static final Site GRAVITY_ITEM = CoremodSites.site("item gravity constant (1.12.2)", new Class<?>[] {ENTITY, double.class},
            "net/minecraft/entity/item/EntityItem.func_70071_h_()V#const:0.03999999910593033",
            "net/minecraft/entity/item/EntityItem.func_70071_h_()V#after:ldc 0.03999999910593033").returns(double.class);
    public static final Site GRAVITY_ARROW = CoremodSites.site("arrow gravity constant (1.12.2)", new Class<?>[] {ENTITY},
            "net/minecraft/entity/projectile/EntityArrow.func_70071_h_()V#const:0.05");

    /** World.getRainStrength: a hook that stands in for the whole answer (a tail hook returning its own value, or a head hook). Values: world, partial tick. */
    public static final Site RAIN_STRENGTH = CoremodSites.site("rain strength (1.12.2)", new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.world.World.class, float.class},
            "net/minecraft/world/World.func_72867_j(F)F#tail", "net/minecraft/world/World.func_72867_j(F)F#after:aload 0").returns(float.class);

    private static final ThreadLocal<Boolean> IN_RAIN = new ThreadLocal<>();

    /** {@link #RAIN_STRENGTH}; a hook that asks the world itself gets the game's answer. */
    public static float rainStrength(net.minecraft.world.level.Level level, float strength, float partialTick) {
        if (!RAIN_STRENGTH.active() || IN_RAIN.get() != null) return strength;
        IN_RAIN.set(Boolean.TRUE);
        try {
            return RAIN_STRENGTH.replace(strength, WorldBridge1122.wrap(level), partialTick) instanceof Number n ? n.floatValue() : strength;
        } finally {
            IN_RAIN.remove();
        }
    }

    /** {@link #GRAVITY_LIVING}, {@link #GRAVITY_ITEM}, {@link #GRAVITY_ARROW}. */
    public static double gravityConstant(net.minecraft.world.entity.Entity entity, double gravity) {
        if (gravity == 0.0) return gravity;
        Site site = entity instanceof net.minecraft.world.entity.LivingEntity ? GRAVITY_LIVING
                : entity instanceof net.minecraft.world.entity.item.ItemEntity ? GRAVITY_ITEM
                : entity instanceof net.minecraft.world.entity.projectile.AbstractArrow ? GRAVITY_ARROW : null;
        if (site == null || !site.active()) return gravity;
        double constant = site == GRAVITY_LIVING ? 0.08 : site == GRAVITY_ITEM ? 0.03999999910593033 : 0.05;
        return CoremodSites.scaleGravity(site, constant, gravity, EntityBridge1122.wrap(entity), constant);
    }

    /** Whether one of the gravity constant sites has a hook (known from the start). */
    public static boolean gravityConstantListed() {
        return GRAVITY_LIVING.listed() || GRAVITY_ITEM.listed() || GRAVITY_ARROW.listed();
    }

    private static final Class<?> LEGACY_WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
    private static final Class<?> LEGACY_VEC3D = legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.class;

    /** EntityRenderer.updateFogColor, after the fog colour vector was computed: the hook answers the colour (client). Values: the world. */
    public static final Site FOG_COLOR = CoremodSites.site("fog colour (1.12.2)", new Class<?>[] {LEGACY_WORLD},
            "net/minecraft/client/renderer/EntityRenderer.func_78466_h(F)V#after:astore 9").returns(LEGACY_VEC3D);

    /** EntityRenderer.updateFogColor, after the sky colour vector was computed (client). Values: the world. */
    public static final Site SKY_COLOR = CoremodSites.site("sky colour (1.12.2)", new Class<?>[] {LEGACY_WORLD},
            "net/minecraft/client/renderer/EntityRenderer.func_78466_h(F)V#after:astore 5").returns(LEGACY_VEC3D);

    /**
     * Forge's World.getSunBrightnessBody (client sky brightness, 1.21: ClientLevel.getSkyDarken), the 0.8 of its result {@code f * 0.8 + 0.2}: the hook
     * answers the scale. Values: none.
     */
    public static final Site SKY_BRIGHTNESS_SCALE = CoremodSites.site("sky brightness scale", new Class<?>[0],
            "net/minecraft/world/World.getSunBrightnessBody(F)F#const:0.8").returns(float.class);
    /**
     * The same method, the 0.2 floor of its result. The key names the first patched 0.2; the method has two (also in {@code cos * 2 + 0.2}), and the
     * place is the floor of the result, the one coremods recorded under this key patch. Values: none.
     */
    public static final Site SKY_BRIGHTNESS_FLOOR = CoremodSites.site("sky brightness floor", new Class<?>[0],
            "net/minecraft/world/World.getSunBrightnessBody(F)F#const:0.2").returns(float.class);

    /** {@link #SKY_BRIGHTNESS_SCALE} and {@link #SKY_BRIGHTNESS_FLOOR}: the constant after the hooks. */
    public static float skyBrightnessConstant(Site site, float value) {
        return site.active() ? ((Number) site.modify(0, value)).floatValue() : value;
    }

    /** EntityRenderer.updateLightmap, the call of {@code World.getSunBrightness}: the hook answers in its place (client). Values: the world. */
    public static final Site WORLD_BRIGHTNESS = CoremodSites.site("sun brightness of the lightmap (1.12.2)", new Class<?>[] {LEGACY_WORLD},
            "net/minecraft/client/renderer/EntityRenderer.func_78472_g(F)V#replace:func_72971_b(F)F").returns(float.class);

    /** EntityRenderer.orientCamera, after the third-person distance was read: the hook answers the distance (client). Values: the distance. */
    public static final Site CAMERA_ZOOM = CoremodSites.site("third-person camera distance (1.12.2)", new Class<?>[] {double.class},
            "net/minecraft/client/renderer/EntityRenderer.func_78467_g(F)V#after:dstore 10").returns(double.class);

    private static final ThreadLocal<Boolean> IN_VIEW = new ThreadLocal<>();

    /** {@link #FOG_COLOR} / {@link #SKY_COLOR}: the hook's colour (a hook that asks the world itself gets the game's answer), or the game's. */
    public static net.minecraft.world.phys.Vec3 viewColor(Site site, net.minecraft.world.level.Level level, net.minecraft.world.phys.Vec3 colour) {
        if (!site.listed() || !site.active() || IN_VIEW.get() != null) return colour;
        IN_VIEW.set(Boolean.TRUE);
        try {
            return site.replace(null, WorldBridge1122.wrap(level)) instanceof legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d v
                    ? new net.minecraft.world.phys.Vec3(v.x, v.y, v.z) : colour;
        } finally {
            IN_VIEW.remove();
        }
    }

    /** {@link #WORLD_BRIGHTNESS}. */
    public static float lightmapBrightness(net.minecraft.world.level.Level level, float brightness) {
        if (!WORLD_BRIGHTNESS.listed() || !WORLD_BRIGHTNESS.active() || IN_VIEW.get() != null) return brightness;
        IN_VIEW.set(Boolean.TRUE);
        try {
            return WORLD_BRIGHTNESS.replace(brightness, WorldBridge1122.wrap(level)) instanceof Number n ? n.floatValue() : brightness;
        } finally {
            IN_VIEW.remove();
        }
    }

    /** {@link #CAMERA_ZOOM}. */
    public static float cameraZoom(float distance) {
        if (!CAMERA_ZOOM.listed() || !CAMERA_ZOOM.active()) return distance;
        return CAMERA_ZOOM.replace((double) distance, (double) distance) instanceof Number n ? n.floatValue() : distance;
    }

    private static final Class<?> LIVING = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> BLOCK_STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;

    /**
     * EntityLivingBase.attackEntityFrom, the damage a falling anvil or block does to the helmet: the hook's factor multiplies it (two places of the same
     * arithmetic, each hook method counted once). Values: the entity.
     */
    public static final Site HELMET_DAMAGE = CoremodSites.site("helmet damage factor", new Class<?>[] {LIVING},
            "net/minecraft/entity/EntityLivingBase.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#after:aload 0",
            "net/minecraft/entity/EntityLivingBase.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#after:fmul").returns(float.class);

    /** {@link #HELMET_DAMAGE}: the damage the game does to the helmet, scaled by the hook's factor. */
    public static float helmetDamage(net.minecraft.world.entity.LivingEntity entity, float damage) {
        if (!HELMET_DAMAGE.listed() || !HELMET_DAMAGE.active()) return damage;
        return HELMET_DAMAGE.replace(1.0F, EntityBridge1122.wrap(entity)) instanceof Number n ? damage * n.floatValue() : damage;
    }

    /** BlockFalling.canFallThrough, last thing: the hook answers the value. Values: the value, the state. */
    public static final Site FALL_THROUGH = CoremodSites.site("block falls through a state", new Class<?>[] {boolean.class, BLOCK_STATE},
            "net/minecraft/block/BlockFalling.func_185759_i(Lnet/minecraft/block/state/IBlockState;)Z#tail").returns(boolean.class);

    /** EntityLivingBase.updatePotionEffects, before the effect particles: a hook answering false ends the method. Values: the entity. */
    public static final Site POTION_PARTICLES = CoremodSites.site("potion effect particles", new Class<?>[] {LIVING},
            "net/minecraft/entity/EntityLivingBase.func_70679_bo()V#after:aload 0").returns(boolean.class);

    /** RenderLivingBase.canRenderName, first thing: what the method returns there is whether the name tag shows (client). Values: the entity. */
    public static final Site NAME_SHOWN = CoremodSites.site("name tag shown", new Class<?>[] {LIVING},
            "net/minecraft/client/renderer/entity/RenderLivingBase.func_177070_b(Lnet/minecraft/entity/EntityLivingBase;)Z#head").returns(boolean.class);

    /**
     * Block.canRenderInLayer, first thing: a hook answers for the block (a connected-texture library: the layers its model's textures ask for), null
     * leaves it to the block. Values: the state, the layer.
     */
    public static final Site RENDER_LAYER = CoremodSites.site("terrain layers of a block",
            new Class<?>[] {BLOCK_STATE, legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer.class},
            "net/minecraft/block/Block.canRenderInLayer(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/BlockRenderLayer;)Z#head").returns(Boolean.class);

    /**
     * {@link #RENDER_LAYER}: {@code own} unless a hook answers. Such hooks look the state's baked model up: not asked before the game baked its models
     * (the layer asks for the layers while it writes the model files) nor on a server.
     */
    public static boolean renderLayer(boolean own, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.util.BlockRenderLayer layer) {
        if (!RENDER_LAYER.listed() || net.neoforged.fml.loading.FMLEnvironment.dist != net.neoforged.api.distmarker.Dist.CLIENT
                || !org.kylebeep.legacyconnector.v1_12_2.client.Models1122.baked() || !RENDER_LAYER.active()) return own;
        return RENDER_LAYER.replace(null, state, layer) instanceof Boolean b ? b : own;
    }

    // ---- third round: values that need converting, paired hooks, places in logic the shim owns, hooks that post their own events

    private static final Class<?> PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> FOOD_STATS = legacyconnector.v1_12_2.net.minecraft.util.FoodStats.class;

    /**
     * The shift-click of the crafting table and the trading screen merges into a slot range (start, end); the hooks of these places get both numbers and
     * answer the new start or the new end. Each merge call of the method is one place, numbered by its position in the method ({@code =} keys: that
     * occurrence only).
     */
    private static final String WORKBENCH = "=net/minecraft/inventory/ContainerWorkbench.func_82846_b(Lnet/minecraft/entity/player/EntityPlayer;I)Lnet/minecraft/item/ItemStack;#after:";
    private static final String MERCHANT = "=net/minecraft/inventory/ContainerMerchant.func_82846_b(Lnet/minecraft/entity/player/EntityPlayer;I)Lnet/minecraft/item/ItemStack;#after:";
    private static final Class<?>[] RANGE = {int.class, int.class};

    public static final Site WORKBENCH_MERGE_START = CoremodSites.site("crafting table shift-click range (start)", RANGE,
            WORKBENCH + "iconst_1", WORKBENCH + "iconst_0", WORKBENCH + "iconst_0@3", WORKBENCH + "iconst_0@5").plain().returns(int.class);
    public static final Site WORKBENCH_MERGE_END = CoremodSites.site("crafting table shift-click range (end)", RANGE,
            WORKBENCH + "iconst_1@2", WORKBENCH + "iconst_0@2", WORKBENCH + "iconst_0@4", WORKBENCH + "iconst_0@6").plain().returns(int.class);
    public static final Site MERCHANT_MERGE_START = CoremodSites.site("trading screen shift-click range (start)", RANGE,
            MERCHANT + "iconst_1", MERCHANT + "iconst_0", MERCHANT + "iconst_0@3", MERCHANT + "iconst_0@5").plain().returns(int.class);
    public static final Site MERCHANT_MERGE_END = CoremodSites.site("trading screen shift-click range (end)", RANGE,
            MERCHANT + "iconst_1@2", MERCHANT + "iconst_0@2", MERCHANT + "iconst_0@4", MERCHANT + "iconst_0@6").plain().returns(int.class);

    /** Entity.move, first thing (a hook notes the motion before the move). */
    public static final Site MOVE_START = CoremodSites.site("entity move (start)", new Class<?>[] {ENTITY},
            "net/minecraft/entity/Entity.func_70091_d(Lnet/minecraft/entity/MoverType;DDD)V#after:aload 0");
    /** Entity.move, after the block collisions. Values: the entity, the movement that happened (x, y, z), the movement that was asked for (x, y, z). */
    public static final Site MOVE_DONE = CoremodSites.site("entity move (done)",
            new Class<?>[] {ENTITY, double.class, double.class, double.class, double.class, double.class, double.class},
            "net/minecraft/entity/Entity.func_70091_d(Lnet/minecraft/entity/MoverType;DDD)V#after:invokevirtual net/minecraft/entity/Entity.func_145775_I()V");

    /** FoodStats: the places of a mod that replaces hunger. Values: the food stats (and the player or the amount). */
    private static final String FOOD = "net/minecraft/util/FoodStats.";
    public static final Site FOOD_TICK = CoremodSites.site("hunger tick", new Class<?>[] {FOOD_STATS, PLAYER},
            FOOD + "func_75118_a(Lnet/minecraft/entity/player/EntityPlayer;)V#head-cancel").returns(boolean.class);
    public static final Site FOOD_NEEDED = CoremodSites.site("food needed", new Class<?>[] {FOOD_STATS}, FOOD + "func_75121_c()Z#const:20").returns(boolean.class);
    public static final Site FOOD_MAX = CoremodSites.site("maximum hunger", new Class<?>[] {FOOD_STATS}, FOOD + "func_75122_a(IF)V#const:20").returns(int.class);
    public static final Site EXHAUSTION_ADDED = CoremodSites.site("exhaustion added", new Class<?>[] {FOOD_STATS, float.class},
            FOOD + "func_75113_a(F)V#after:aload 0").returns(float.class);
    public static final Site EXHAUSTION_CAP = CoremodSites.site("exhaustion cap", new Class<?>[] {FOOD_STATS}, FOOD + "func_75113_a(F)V#const:40.0").returns(float.class);

    /** The exhaustion of the player's actions: the hook gets the action as a constant of its own enum (the place names it) and answers the amount. Values: player, amount. */
    private static final String PLAYER_CLASS = "net/minecraft/entity/player/EntityPlayer.";
    private static final String HARVEST_ARGS = "func_180657_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/math/BlockPos;"
            + "Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/tileentity/TileEntity;Lnet/minecraft/item/ItemStack;)V#const:0.005";
    private static final Class<?>[] EXHAUSTION = {PLAYER, float.class};
    public static final Site EXHAUSTION_JUMP = CoremodSites.site("exhaustion of a jump", EXHAUSTION, PLAYER_CLASS + "func_70664_aZ()V#const:0.05")
            .named("NORMAL_JUMP").returns(float.class);
    public static final Site EXHAUSTION_SPRINT_JUMP = CoremodSites.site("exhaustion of a sprinting jump", EXHAUSTION, PLAYER_CLASS + "func_70664_aZ()V#const:0.2")
            .named("SPRINTING_JUMP").returns(float.class);
    public static final Site EXHAUSTION_ATTACK = CoremodSites.site("exhaustion of an attack", EXHAUSTION, PLAYER_CLASS + "func_71059_n(Lnet/minecraft/entity/Entity;)V#const:0.1")
            .named("ATTACK_ENTITY").returns(float.class);
    public static final Site EXHAUSTION_DAMAGE = CoremodSites.site("exhaustion of damage taken", EXHAUSTION,
            PLAYER_CLASS + "func_70665_d(Lnet/minecraft/util/DamageSource;F)V#after:invokevirtual net/minecraft/util/DamageSource.func_76345_d()F")
            .named("DAMAGE_TAKEN").returns(float.class);
    public static final Site EXHAUSTION_HARVEST = CoremodSites.site("exhaustion of breaking a block", EXHAUSTION, "net/minecraft/block/Block." + HARVEST_ARGS,
            "net/minecraft/block/BlockContainer." + HARVEST_ARGS, "net/minecraft/block/BlockIce." + HARVEST_ARGS).named("HARVEST_BLOCK").returns(float.class);
    public static final Site EXHAUSTION_HUNGER_EFFECT = CoremodSites.site("exhaustion of the hunger effect", EXHAUSTION,
            "net/minecraft/potion/Potion.func_76394_a(Lnet/minecraft/entity/EntityLivingBase;I)V#after:fmul").named("HUNGER_POTION").returns(float.class);

    /** What a shulker box slot or hopper may take: a hook that answers instead of the "no other shulker box" check. Values: the stack. */
    public static final Site SHULKER_INSERT = CoremodSites.site("item put into a shulker box", new Class<?>[] {ITEM_STACK},
            "net/minecraft/inventory/SlotShulkerBox.func_75214_a(Lnet/minecraft/item/ItemStack;)Z#replace:func_77973_b()Lnet/minecraft/item/Item;",
            "net/minecraft/tileentity/TileEntityShulkerBox.func_180462_a(ILnet/minecraft/item/ItemStack;Lnet/minecraft/util/EnumFacing;)Z#replace:func_77973_b()Lnet/minecraft/item/Item;")
            .returns(boolean.class);

    /** TileEntityFurnace.isItemValidForSlot: whether the stack may go into the input slot (false keeps it out). Values: the stack. */
    public static final Site FURNACE_INPUT = CoremodSites.site("furnace input", new Class<?>[] {ITEM_STACK},
            "net/minecraft/tileentity/TileEntityFurnace.func_94041_b(ILnet/minecraft/item/ItemStack;)Z#after:iload 1").returns(boolean.class);

    /** ItemChorusFruit.onItemUseFinish, before the teleport: a hook answering true took the teleport over. Values: the world, the eater. */
    public static final Site CHORUS_EATEN = CoremodSites.site("chorus fruit eaten", new Class<?>[] {WORLD, LIVING},
            "net/minecraft/item/ItemChorusFruit.func_77654_b(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/entity/EntityLivingBase;)Lnet/minecraft/item/ItemStack;#after:aload 3")
            .returns(boolean.class);

    // ---- fourth round: hunger movement, cake, wither, vehicle drops, mob targets, sleeping, liquids, furnace results, banner layers

    private static final Class<?> BLOCK = legacyconnector.v1_12_2.net.minecraft.block.Block.class;
    private static final Class<?> ENTITY_LIVING = legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class;

    /**
     * EntityPlayer.addMovementStat: the exhaustion of moving, one place per call in the order of the method (diving, swimming, sprinting, crouching, walking);
     * as with the other actions the hook is told which one by a constant of its own enum, and answers the amount. Values: player, amount.
     */
    private static final String MOVEMENT = "=net/minecraft/entity/player/EntityPlayer.func_71000_j(DDD)V#after:fmul";
    public static final Site EXHAUSTION_DIVE = CoremodSites.site("exhaustion of diving", EXHAUSTION, MOVEMENT).named("MOVEMENT_DIVE").returns(float.class);
    public static final Site EXHAUSTION_SWIM = CoremodSites.site("exhaustion of swimming", EXHAUSTION, MOVEMENT + "@2").named("MOVEMENT_SWIM").returns(float.class);
    public static final Site EXHAUSTION_SPRINT = CoremodSites.site("exhaustion of sprinting", EXHAUSTION, MOVEMENT + "@3").named("MOVEMENT_SPRINT").returns(float.class);
    public static final Site EXHAUSTION_CROUCH = CoremodSites.site("exhaustion of crouching", EXHAUSTION, MOVEMENT + "@4").named("MOVEMENT_CROUCH").returns(float.class);
    public static final Site EXHAUSTION_WALK = CoremodSites.site("exhaustion of walking", EXHAUSTION, MOVEMENT + "@5").named("MOVEMENT_WALK").returns(float.class);

    /** EntityLivingBase.getItemInUseMaxCount: stands around the use duration of the stack in use. Values: the entity, the duration. */
    public static final Site ITEM_USE_DURATION = CoremodSites.site("duration of the item in use", new Class<?>[] {LIVING, int.class},
            "net/minecraft/entity/EntityLivingBase.func_184612_cw()I#replace:func_77988_m()I").returns(int.class);

    /** BlockCake.eatCake: a hook that stands in for the player's hunger gain of the bite (it adds the hunger itself). Values: the block, the world, the player. */
    public static final Site CAKE_EATEN = CoremodSites.site("cake bite eaten", new Class<?>[] {BLOCK, WORLD, PLAYER},
            "net/minecraft/block/BlockCake.func_180682_b(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;"
                    + "Lnet/minecraft/entity/player/EntityPlayer;)Z#replace:func_71024_bL()Lnet/minecraft/util/FoodStats;");

    /** EntityWither.canDestroyBlock, first thing: the hook answers the block the check goes on with. Values: the block. */
    public static final Site WITHER_BLOCK = CoremodSites.site("block the wither destroys", new Class<?>[] {BLOCK},
            "net/minecraft/entity/boss/EntityWither.func_181033_a(Lnet/minecraft/block/Block;)Z#after:aload 0").returns(BLOCK);

    /** The drops of a destroyed boat and minecart (last thing after the item dropped). Values: the vehicle. */
    public static final Site BOAT_DROPS = CoremodSites.site("boat destroyed", new Class<?>[] {ENTITY},
            "net/minecraft/entity/item/EntityBoat.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#after:invokevirtual net/minecraft/entity/item/EntityBoat.func_145778_a("
                    + "Lnet/minecraft/item/Item;IF)Lnet/minecraft/entity/item/EntityItem;");
    public static final Site MINECART_DROPS = CoremodSites.site("minecart destroyed", new Class<?>[] {ENTITY},
            "net/minecraft/entity/item/EntityMinecart.func_94095_a(Lnet/minecraft/util/DamageSource;)V#after:invokevirtual net/minecraft/entity/item/EntityMinecart.func_70099_a("
                    + "Lnet/minecraft/item/ItemStack;F)Lnet/minecraft/entity/item/EntityItem;");

    /** EntityAITarget.isSuitableTarget, first thing: what the method returns there is whether the target is suitable. Values: the mob, the target. */
    public static final Site TARGET_HIDDEN = CoremodSites.site("mob target hidden", new Class<?>[] {ENTITY_LIVING, LIVING},
            "net/minecraft/entity/ai/EntityAITarget.func_179445_a(Lnet/minecraft/entity/EntityLiving;Lnet/minecraft/entity/EntityLivingBase;ZZ)Z#after:aload 1")
            .returns(boolean.class);

    /** WorldServer.areAllPlayersAsleep, first thing: 0 leaves the answer to the game, 1 answers no, 2 answers yes. Values: the world. */
    public static final Site ALL_ASLEEP = CoremodSites.site("all players asleep", new Class<?>[] {WORLD},
            "net/minecraft/world/WorldServer.func_73056_e()Z#after:aload 0").returns(int.class);

    /** BlockDynamicLiquid.isBlocked: a hook answering true says flowing liquid does not replace the block. Values: the block. */
    public static final Site LIQUID_BLOCKED = CoremodSites.site("block liquids do not replace", new Class<?>[] {BLOCK},
            "net/minecraft/block/BlockDynamicLiquid.func_176372_g(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z#after:iconst_1",
            "net/minecraft/block/BlockDynamicLiquid.func_176372_g(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z#after:iconst_1@2",
            "net/minecraft/block/BlockDynamicLiquid.func_176372_g(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z"
                    + "#after:invokevirtual net/minecraft/block/material/Material.func_76230_c()Z").returns(boolean.class);

    /** TileEntityFurnace.smeltItem, after the recipe's result was looked up: the hook answers the result. Values: the input stack, the result. */
    public static final Site SMELT_RESULT = CoremodSites.site("furnace result", new Class<?>[] {ITEM_STACK, ITEM_STACK},
            "net/minecraft/tileentity/TileEntityFurnace.func_145949_j()V#after:astore 2").returns(ITEM_STACK);

    /** RecipesBanners.RecipeAddPattern.matches: the number of layers as the 6 layer limit sees it. Values: the layer count. */
    public static final Site BANNER_LAYERS = CoremodSites.site("banner layers against the limit", new Class<?>[] {int.class},
            "net/minecraft/item/crafting/RecipesBanners$RecipeAddPattern.func_77569_a(Lnet/minecraft/inventory/InventoryCrafting;Lnet/minecraft/world/World;)Z"
                    + "#after:invokestatic net/minecraft/tileentity/TileEntityBanner.func_175113_c(Lnet/minecraft/item/ItemStack;)I").returns(int.class);

    private static final Class<?> ENUM_FACING = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class;
    private static final Class<?> CHUNK = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.class;
    private static final Class<?> INVENTORY_PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.class;
    private static final Class<?> BOX = legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.class;

    /**
     * World.getStrongPower / getRedstonePower, first thing: a hook answering a number other than 0 is the answer of the method. Values: the world, the
     * position, the side.
     */
    public static final Site STRONG_POWER = CoremodSites.site("redstone strong power", new Class<?>[] {WORLD, BLOCK_POS, ENUM_FACING},
            "net/minecraft/world/World.func_175627_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)I#after:aload 1").returns(int.class);
    public static final Site REDSTONE_POWER = CoremodSites.site("redstone power", new Class<?>[] {WORLD, BLOCK_POS, ENUM_FACING},
            "net/minecraft/world/World.func_175651_c(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)I#after:aload 1").returns(int.class);

    /** EntitySlime.getCanSpawnHere, after the chunk was read: a hook answering 0 or 1 is the answer of the method, -1 leaves it to the game. Values: the world, the chunk. */
    public static final Site SLIME_CHUNK = CoremodSites.site("slime chunk override", new Class<?>[] {WORLD, CHUNK},
            "net/minecraft/entity/monster/EntitySlime.func_70601_bi()Z#after:getfield net/minecraft/entity/monster/EntitySlime.field_70170_p Lnet/minecraft/world/World;")
            .returns(int.class);

    /** EntityLivingBase.travel, after the ground's slipperiness was multiplied by 0.91: the hook answers the value. Values: the value, the entity, the block below. */
    public static final Site SLIPPERINESS = CoremodSites.site("ground slipperiness", new Class<?>[] {float.class, LIVING, BLOCK},
            "net/minecraft/entity/EntityLivingBase.func_191986_a(FFF)V#after:fmul").returns(float.class);

    /**
     * EntityLivingBase.travel, right after Forge's {@code Block.getSlipperiness(state, world, pos, entity)} (both calls of 1.12.2's travel; 1.21 asks the
     * friction once): the hook answers the slipperiness itself, before the 0.91 of {@link #SLIPPERINESS}. Values: the value, the entity, the block below.
     */
    public static final Site SLIPPERINESS_RAW = CoremodSites.site("ground slipperiness (raw)", new Class<?>[] {float.class, LIVING, BLOCK},
            "net/minecraft/entity/EntityLivingBase.func_191986_a(FFF)V#after:invokevirtual net/minecraft/block/Block.getSlipperiness(Lnet/minecraft/block/state/IBlockState;"
                    + "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/entity/Entity;)F").returns(float.class);

    /** InventoryPlayer.dropAllItems, after each non-empty check: a hook answering false keeps the stack. Values: the inventory, the slot, the stack. */
    public static final Site PLAYER_DROPS = CoremodSites.site("stack dropped from a dead player", new Class<?>[] {INVENTORY_PLAYER, int.class, ITEM_STACK},
            "net/minecraft/entity/player/InventoryPlayer.func_70436_m()V#after:aload 0").returns(boolean.class);

    /** WorldGenAbstractTree.setDirtAt, after the dirt check: a hook answering true keeps the ground. Values: the block of the ground. */
    public static final Site TREE_GROUND = CoremodSites.site("ground a tree keeps", new Class<?>[] {BLOCK},
            "net/minecraft/world/gen/feature/WorldGenAbstractTree.func_175921_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)V#after:if_acmpeq")
            .returns(boolean.class);

    /**
     * Block.addCollisionBoxToList, first thing: a hook answering true has added the boxes of the block itself (nothing means no collision). Values: the state,
     * the world, the position, the box asked about (the block's cell), the list, the entity.
     */
    public static final Site COLLISION_BOXES = CoremodSites.site("block collision boxes", new Class<?>[] {BLOCK_STATE, WORLD, BLOCK_POS, BOX, java.util.List.class, ENTITY},
            "net/minecraft/block/Block.func_185477_a(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/util/math/AxisAlignedBB;Ljava/util/List;Lnet/minecraft/entity/Entity;Z)V#cancel-after:aload 5").returns(boolean.class);

    private static final Class<?> POTION = legacyconnector.v1_12_2.net.minecraft.potion.Potion.class;
    private static final Class<?> TEXT = legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent.class;

    /**
     * TileEntityBeacon.addEffectsToPlayers, before the players are looked up: the hook is told what the beacon gives. Values: the world, the area, the primary
     * and the secondary effect, the duration in ticks, the amplifier of the primary effect.
     */
    public static final Site BEACON_EFFECTS = CoremodSites.site("beacon effects", new Class<?>[] {WORLD, BOX, POTION, POTION, int.class, int.class},
            "net/minecraft/tileentity/TileEntityBeacon.func_146000_x()V#after:ifnull");

    /** ItemStack.getTextComponent, last thing: the hook answers the component. Values: the component. */
    public static final Site STACK_COMPONENT = CoremodSites.site("item stack chat component", new Class<?>[] {TEXT},
            "net/minecraft/item/ItemStack.func_151000_E()Lnet/minecraft/util/text/ITextComponent;#tail").returns(TEXT);

    private static final Class<?> RESOURCE_LOCATION = legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class;
    private static final Class<?> NBT_COMPOUND = legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound.class;
    private static final String ARMOR_LAYER = "net/minecraft/client/renderer/entity/layers/LayerArmorBase.";

    /** LayerArmorBase.renderArmorLayer (one slot), after the stack was read: a hook answering true leaves the piece undrawn. Values: the entity, the stack. */
    public static final Site ARMOR_HIDDEN = CoremodSites.site("armour piece hidden", new Class<?>[] {ENTITY, ITEM_STACK},
            ARMOR_LAYER + "func_188361_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFFFLnet/minecraft/inventory/EntityEquipmentSlot;)V#cancel-after:aload 10");

    /** Render.renderEntityOnFire, first thing: a hook answering true has drawn the flames itself. Values: the entity, x, y, z (relative to the camera), the partial
     * tick, the entity's renderer. */
    public static final Site ENTITY_FIRE = CoremodSites.site("burning entity flames", new Class<?>[] {ENTITY, double.class, double.class, double.class, float.class, Object.class},
            "net/minecraft/client/renderer/entity/Render.func_76977_a(Lnet/minecraft/entity/Entity;DDDF)V#head-cancel");

    /** LayerEntityOnShoulder.renderEntityOnShoulder, after the texture was chosen: the hook answers the texture. Values: the texture, the shoulder entity's tag. */
    public static final Site SHOULDER_TEXTURE = CoremodSites.site("shoulder parrot texture", new Class<?>[] {RESOURCE_LOCATION, NBT_COMPOUND},
            "net/minecraft/client/renderer/entity/layers/LayerEntityOnShoulder.func_192864_a(Lnet/minecraft/entity/player/EntityPlayer;Ljava/util/UUID;"
                    + "Lnet/minecraft/nbt/NBTTagCompound;Lnet/minecraft/client/renderer/entity/RenderLivingBase;Lnet/minecraft/client/model/ModelBase;"
                    + "Lnet/minecraft/util/ResourceLocation;Ljava/lang/Class;FFFFFFFZ)Lnet/minecraft/client/renderer/entity/layers/LayerEntityOnShoulder$DataHolder;"
                    + "#after:aload 6").returns(RESOURCE_LOCATION);

    /** ItemBanner.addInformation, the constant 6 (layers listed in the tooltip): the hook answers the limit. Values: the limit. */
    public static final Site BANNER_TOOLTIP_LAYERS = CoremodSites.site("banner layers in the tooltip", new Class<?>[] {int.class},
            "net/minecraft/item/ItemBanner.func_185054_a(Lnet/minecraft/item/ItemStack;Ljava/util/List;)V#const:6").returns(int.class);

    public static int bannerTooltipLayers(int limit) {
        return BANNER_TOOLTIP_LAYERS.active() ? ((Number) BANNER_TOOLTIP_LAYERS.modify(0, limit)).intValue() : limit;
    }

    private static final Class<?> ENCHANTMENT = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.class;

    /** Enchantment.canApply, last thing: a hook answering true makes the item fit (or-ed with the game's answer). Values: the enchantment, the stack. */
    public static final Site ENCHANT_FITS = CoremodSites.site("enchantment fits an item", new Class<?>[] {ENCHANTMENT, ITEM_STACK},
            "net/minecraft/enchantment/Enchantment.func_92089_a(Lnet/minecraft/item/ItemStack;)Z#after:invokevirtual net/minecraft/enchantment/EnumEnchantmentType.func_77557_a("
                    + "Lnet/minecraft/item/Item;)Z",
            // the same edit on Forge's class (canApply asks Forge's canApplyAtEnchantingTable); keys recorded since the scan applies Forge's patches
            "net/minecraft/enchantment/Enchantment.func_92089_a(Lnet/minecraft/item/ItemStack;)Z#after:invokevirtual net/minecraft/enchantment/Enchantment.canApplyAtEnchantingTable("
                    + "Lnet/minecraft/item/ItemStack;)Z");

    /** EnchantmentDamage.canApply (sharpness, smite, bane of arthropods), same: the hook only gets the stack. */
    public static final Site DAMAGE_ENCHANT_FITS = CoremodSites.site("damage enchantment fits an item", new Class<?>[] {ENCHANTMENT, ITEM_STACK},
            "net/minecraft/enchantment/EnchantmentDamage.func_92089_a(Lnet/minecraft/item/ItemStack;)Z#after:iconst_1",
            "net/minecraft/enchantment/EnchantmentDamage.func_92089_a(Lnet/minecraft/item/ItemStack;)Z#after:invokespecial net/minecraft/enchantment/Enchantment.func_92089_a("
                    + "Lnet/minecraft/item/ItemStack;)Z");

    /** True when a hook lets {@code enchantment} apply to {@code stack} although the game says no. */
    public static boolean enchantmentFits(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment, net.minecraft.world.item.ItemStack stack) {
        boolean fits = ENCHANT_FITS.active(), damage = DAMAGE_ENCHANT_FITS.active();
        if (!fits && !damage) return false;
        var key = enchantment.unwrapKey();
        if (key.isEmpty()) return false;
        legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment legacy = legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment
                .getEnchantmentByLocation(key.get().location().toString());
        if (legacy == null) return false;
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack legacyStack = Stacks1122.fromModern(stack);
        if (fits && ENCHANT_FITS.cancels(legacy, legacyStack)) return true;
        // the vanilla damage enchantments are not instances of the shim's EnchantmentDamage (mods' own are)
        String path = key.get().location().getPath();
        boolean damageEnchantment = legacy instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentDamage
                || "minecraft".equals(key.get().location().getNamespace()) && (path.equals("sharpness") || path.equals("smite") || path.equals("bane_of_arthropods"));
        return damage && damageEnchantment && DAMAGE_ENCHANT_FITS.cancels(legacy, legacyStack);
    }

    /** The slot range of one merge call after the hooks of {@code start} and {@code end} had their say. */
    public static int[] mergeRange(Site start, Site end, int from, int to) {
        if (!start.listed() && !end.listed()) return new int[] {from, to};
        int a = start.active() ? ((Number) start.modify(0, from, to)).intValue() : from;
        int b = end.active() ? ((Number) end.modify(1, from, to)).intValue() : to;
        return new int[] {a, b};
    }

    /** {@link #MOVE_START}. */
    public static void moveStart(net.minecraft.world.entity.Entity entity) {
        if (MOVE_START.active()) MOVE_START.fire(EntityBridge1122.wrap(entity));
    }

    /** {@link #MOVE_DONE}. */
    public static void moveDone(net.minecraft.world.entity.Entity entity, double dx, double dy, double dz, double ax, double ay, double az) {
        if (MOVE_DONE.active()) MOVE_DONE.fire(EntityBridge1122.wrap(entity), dx, dy, dz, ax, ay, az);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.FoodStats food(net.minecraft.world.food.FoodData data) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads.foodStats1122(data);
    }

    /** {@link #FOOD_TICK}: whether a hook took the hunger tick over. */
    public static boolean foodTick(net.minecraft.world.food.FoodData data, net.minecraft.world.entity.player.Player player) {
        return FOOD_TICK.active() && FOOD_TICK.cancels(food(data), EntityBridge1122.wrap(player));
    }

    /** {@link #FOOD_NEEDED}. */
    public static boolean foodNeeded(net.minecraft.world.food.FoodData data, boolean value) {
        return FOOD_NEEDED.active() ? Boolean.TRUE.equals(FOOD_NEEDED.replace(value, food(data))) : value;
    }

    /** {@link #FOOD_MAX}. */
    public static int foodMax(net.minecraft.world.food.FoodData data, int value) {
        return FOOD_MAX.active() ? ((Number) FOOD_MAX.replace(value, food(data))).intValue() : value;
    }

    /** {@link #EXHAUSTION_ADDED}. */
    public static float exhaustionAdded(net.minecraft.world.food.FoodData data, float value) {
        return EXHAUSTION_ADDED.active() ? ((Number) EXHAUSTION_ADDED.modify(1, food(data), value)).floatValue() : value;
    }

    /** {@link #EXHAUSTION_CAP}. */
    public static float exhaustionCap(net.minecraft.world.food.FoodData data, float value) {
        return EXHAUSTION_CAP.active() ? ((Number) EXHAUSTION_CAP.replace(value, food(data))).floatValue() : value;
    }

    /** The exhaustion of an action of the player after the hooks of its place (one of the {@code EXHAUSTION_*} sites). */
    public static float exhaustion(Site site, net.minecraft.world.entity.player.Player player, float amount) {
        if (!site.active()) return amount;
        return ((Number) site.modify(1, EntityBridge1122.wrap(player), amount)).floatValue();
    }

    /** {@link #SHULKER_INSERT}: the answer of the hook, or {@code value} when there is none. */
    public static boolean shulkerAllows(net.minecraft.world.item.ItemStack stack, boolean value) {
        if (!SHULKER_INSERT.listed() || !SHULKER_INSERT.active()) return value;
        return SHULKER_INSERT.replace(value, Stacks1122.view(stack)) instanceof Boolean b ? b : value;
    }

    /** {@link #FURNACE_INPUT} for a modern stack. */
    public static boolean furnaceInput(net.minecraft.world.item.ItemStack stack, boolean value) {
        return FURNACE_INPUT.listed() && FURNACE_INPUT.active() ? furnaceInput(Stacks1122.view(stack), value) : value;
    }

    /** {@link #FURNACE_INPUT}: what the method returned at the hook, {@code value} when it went on. */
    public static boolean furnaceInput(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, boolean value) {
        if (!FURNACE_INPUT.listed() || !FURNACE_INPUT.active()) return value;
        Boolean ended = FURNACE_INPUT.answersOr(said -> said ? null : false, stack);
        return ended == null ? value : ended;
    }

    /** {@link #CHORUS_EATEN}: whether a hook took the teleport over. */
    public static boolean chorusEaten(net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity entity) {
        return CHORUS_EATEN.active() && EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living
                && CHORUS_EATEN.cancels(WorldBridge1122.wrap(level), living);
    }

    /** {@link #ITEM_USE_DURATION}. */
    public static int itemUseDuration(net.minecraft.world.entity.LivingEntity entity, int duration) {
        return ITEM_USE_DURATION.active() ? ((Number) ITEM_USE_DURATION.modify(1, EntityBridge1122.wrap(entity), duration)).intValue() : duration;
    }

    /** {@link #CAKE_EATEN}: whether a hook ate the bite (the game's own hunger gain is then left out). */
    public static boolean cakeEaten(net.minecraft.world.level.LevelAccessor level, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!CAKE_EATEN.active()) return false;
        return CAKE_EATEN.stands(StatesBridge1122.legacyBlock(state), WorldBridge1122.wrap(level), EntityBridge1122.wrap(player));
    }

    /** {@link #WITHER_BLOCK}: the state the wither's check goes on with ({@code state} when no hook changed the block). */
    public static net.minecraft.world.level.block.state.BlockState witherBlock(net.minecraft.world.level.block.state.BlockState state) {
        if (!WITHER_BLOCK.active()) return state;
        legacyconnector.v1_12_2.net.minecraft.block.Block block = StatesBridge1122.legacyBlock(state);
        if (block == null || !(WITHER_BLOCK.modify(0, block) instanceof legacyconnector.v1_12_2.net.minecraft.block.Block changed) || changed == block) return state;
        return StatesBridge1122.toModern(changed.getDefaultState());
    }

    /** {@link #BOAT_DROPS} and {@link #MINECART_DROPS}. */
    public static void vehicleDestroyed(net.minecraft.world.entity.Entity vehicle) {
        Site site = vehicle instanceof net.minecraft.world.entity.vehicle.Boat ? BOAT_DROPS
                : vehicle instanceof net.minecraft.world.entity.vehicle.AbstractMinecart ? MINECART_DROPS : null;
        if (site != null && site.active()) site.fire(EntityBridge1122.wrap(vehicle));
    }

    /** {@link #TARGET_HIDDEN}: whether the target is suitable, or null when the game decides. */
    public static Boolean targetSuits(net.minecraft.world.entity.Mob mob, net.minecraft.world.entity.LivingEntity target) {
        return TARGET_HIDDEN.active() ? targetSuits(EntityBridge1122.wrap(mob), EntityBridge1122.wrap(target)) : null;
    }

    static Boolean targetSuits(Object mob, Object target) {
        return TARGET_HIDDEN.answersOr(said -> said ? false : null, mob, target);
    }

    /** {@link #ALL_ASLEEP}: 0 when no hook answers, 1 for no, 2 for yes. */
    public static int allAsleep(net.minecraft.server.level.ServerLevel level) {
        return ALL_ASLEEP.active() ? ((Number) ALL_ASLEEP.replace(0, WorldBridge1122.wrap(level))).intValue() : 0;
    }

    /** {@link #LIQUID_BLOCKED}. */
    public static boolean liquidBlocked(net.minecraft.world.level.block.state.BlockState state) {
        if (!LIQUID_BLOCKED.active()) return false;
        legacyconnector.v1_12_2.net.minecraft.block.Block block = StatesBridge1122.legacyBlock(state);
        return block != null && LIQUID_BLOCKED.cancels(block);
    }

    /** {@link #SMELT_RESULT}: the stack a furnace makes after the hooks changed it. */
    public static net.minecraft.world.item.ItemStack smeltResult(net.minecraft.world.item.ItemStack input, net.minecraft.world.item.ItemStack result) {
        if (!SMELT_RESULT.active()) return result;
        Object changed = SMELT_RESULT.modify(1, Stacks1122.fromModern(input.copy()), Stacks1122.fromModern(result.copy()));
        return changed instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack ? Stacks1122.toModern(stack) : result;
    }

    /** {@link #BANNER_LAYERS}. */
    public static int bannerLayers(int layers) {
        return BANNER_LAYERS.active() ? ((Number) BANNER_LAYERS.modify(0, layers)).intValue() : layers;
    }

    /** {@link #STRONG_POWER} / {@link #REDSTONE_POWER}: what a hook says, 0 when none does. */
    public static int power(Site site, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction side) {
        if (!site.listed() || !site.active()) return 0;
        Object answer = site.replace(0, WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos),
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(side));
        return answer instanceof Number n ? n.intValue() : 0;
    }

    /** {@link #SLIME_CHUNK}: 0 or 1 when a hook answers, -1 when the game decides. */
    public static int slimeChunk(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos) {
        if (!SLIME_CHUNK.active()) return -1;
        legacyconnector.v1_12_2.net.minecraft.world.World world = WorldBridge1122.wrap(level);
        Object answer = SLIME_CHUNK.replace(-1, world, world.getChunk(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos)));
        return answer instanceof Number n ? n.intValue() : -1;
    }

    /** {@link #SLIPPERINESS}: the slipperiness of the ground (the game's value without the 0.91) after the hooks. */
    public static float slipperiness(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.level.block.state.BlockState ground, float slipperiness) {
        if (!SLIPPERINESS.active()) return slipperiness;
        legacyconnector.v1_12_2.net.minecraft.block.Block block = StatesBridge1122.legacyBlock(ground);
        if (block == null) return slipperiness;
        float changed = ((Number) SLIPPERINESS.modify(0, slipperiness * 0.91F, EntityBridge1122.wrap(entity), block)).floatValue();
        return changed / 0.91F;
    }

    /** {@link #SLIPPERINESS_RAW}: the slipperiness of the ground after the hooks that read it as Forge's getSlipperiness returned it. */
    public static float slipperinessRaw(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.level.block.state.BlockState ground, float slipperiness) {
        if (!SLIPPERINESS_RAW.active()) return slipperiness;
        legacyconnector.v1_12_2.net.minecraft.block.Block block = StatesBridge1122.legacyBlock(ground);
        if (block == null) return slipperiness;
        return ((Number) SLIPPERINESS_RAW.modify(0, slipperiness, EntityBridge1122.wrap(entity), block)).floatValue();
    }

    /** {@link #PLAYER_DROPS}: false when a hook keeps the stack. */
    public static boolean playerDrops(net.minecraft.world.entity.player.Player player, int slot, net.minecraft.world.item.ItemStack stack) {
        if (!PLAYER_DROPS.active() || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer legacy)) return true;
        return !Boolean.FALSE.equals(PLAYER_DROPS.replace(Boolean.TRUE, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(legacy), slot,
                Stacks1122.fromModern(stack)));
    }

    /** {@link #TREE_GROUND}: true when a hook keeps the ground under a tree. */
    public static boolean treeKeepsGround(net.minecraft.world.level.block.state.BlockState ground) {
        if (!TREE_GROUND.active()) return false;
        legacyconnector.v1_12_2.net.minecraft.block.Block block = StatesBridge1122.legacyBlock(ground);
        return block != null && Boolean.TRUE.equals(TREE_GROUND.replace(Boolean.FALSE, block));
    }

    /** {@link #COLLISION_BOXES}: the shape a hook gives the block, or null when none does. */
    public static net.minecraft.world.phys.shapes.VoxelShape collisionShape(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter,
            net.minecraft.core.BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        if (!COLLISION_BOXES.active() || !(getter instanceof net.minecraft.world.level.Level level)) return null;
        net.minecraft.world.entity.Entity entity = context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ec ? ec.getEntity() : null;
        // the hooks start by leaving some entities alone (none, or not a player): asked on the entity alone, before the views of the block and the world are built
        Object view = entity == null ? null : EntityBridge1122.wrap(entity);
        if (!COLLISION_BOXES.mayAct(view)) return null;
        legacyconnector.v1_12_2.net.minecraft.world.World world = WorldBridge1122.wrap(level);
        java.util.List<legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB> boxes = new java.util.ArrayList<>();
        legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB cell = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(pos.getX(), pos.getY(),
                pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0);
        if (!COLLISION_BOXES.cancels(StatesBridge1122.toLegacy(state), world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), cell, boxes,
                view)) return null;
        org.kylebeep.legacyconnector.core.BoxShapes shape = new org.kylebeep.legacyconnector.core.BoxShapes();
        for (legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB box : boxes) shape.add(box.mcc$modern(), pos);
        return shape.shape();
    }

    /** {@link #BEACON_EFFECTS}. */
    public static void beaconEffects(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int beaconLevel,
            net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> primary, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> secondary) {
        if (level.isClientSide || primary == null || !BEACON_EFFECTS.active()) return;
        int amplifier = beaconLevel >= 4 && primary.equals(secondary) ? 1 : 0;
        int duration = (9 + beaconLevel * 2) * 20;
        net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(pos).inflate(beaconLevel * 10 + 10).expandTowards(0.0, level.getHeight(), 0.0);
        BEACON_EFFECTS.fire(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.mcc$of(area),
                legacyPotion(primary),
                secondary == null ? null : legacyPotion(secondary), duration, amplifier);
    }

    /** The 1.12.2 effect of a modern one: a mod's own, or the game's of the same name (null when 1.12.2 has none). */
    public static legacyconnector.v1_12_2.net.minecraft.potion.Potion legacyPotion(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        legacyconnector.v1_12_2.net.minecraft.potion.Potion mod = org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.legacy(effect.value());
        if (mod != null) return mod;
        net.minecraft.resources.ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.value());
        return key == null ? null : legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionFromResourceLocation(key.toString());
    }

    /** {@link #STACK_COMPONENT}: the component a hook made of the game's (the game's own component stays where the hook only wrapped it). */
    public static net.minecraft.network.chat.Component stackComponent(net.minecraft.network.chat.Component original) {
        if (!STACK_COMPONENT.active()) return original;
        legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent legacy;
        try {
            net.minecraft.core.HolderLookup.Provider lookup = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
            legacy = legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent.Serializer.jsonToComponent(
                    net.minecraft.network.chat.Component.Serializer.toJson(original, lookup));
        } catch (RuntimeException e) {
            legacy = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(original.getString());
        }
        if (!(STACK_COMPONENT.modify(0, legacy) instanceof legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent changed) || changed == legacy) return original;
        net.minecraft.network.chat.MutableComponent made = changed.mcc$modern();
        java.util.List<net.minecraft.network.chat.Component> siblings = made.getSiblings();
        for (int i = 0; i < siblings.size(); i++) { // the conversion through 1.12's text format drops what it does not know (the item's hover): keep the game's own
            if (siblings.get(i).getString().equals(original.getString())) siblings.set(i, original);
        }
        return made;
    }

    /** The saved tag of the shoulder parrot the layer draws on this thread (set by the client mixin around the draw). */
    public static final ThreadLocal<net.minecraft.nbt.CompoundTag> SHOULDER_TAG = new ThreadLocal<>();

    /** {@link #ARMOR_HIDDEN}. */
    public static boolean armorHidden(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.item.ItemStack stack) {
        return ARMOR_HIDDEN.active() && ARMOR_HIDDEN.cancels(EntityBridge1122.wrap(entity), Stacks1122.fromModern(stack));
    }

    /** {@link #SHOULDER_TEXTURE}: the texture of a parrot on a shoulder after the hooks ({@code texture} when none changed it). */
    public static net.minecraft.resources.ResourceLocation shoulderTexture(net.minecraft.resources.ResourceLocation texture, net.minecraft.nbt.CompoundTag tag) {
        if (!SHOULDER_TEXTURE.active() || tag == null) return texture;
        Object changed = SHOULDER_TEXTURE.modify(0, new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(texture.toString()),
                new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag.copy()));
        if (!(changed instanceof legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation rl)) return texture;
        net.minecraft.resources.ResourceLocation modern = net.minecraft.resources.ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(rl.toString()));
        return modern == null ? texture : modern;
    }

    private static final ThreadLocal<Boolean> IN_WORLD_HOOK = new ThreadLocal<>();
    private static final HookPositionGuard1122 IN_RESISTANCE_HOOK = new HookPositionGuard1122();
    private static final HookPositionGuard1122 IN_FIRE_HOOK = new HookPositionGuard1122();
    private static final HookPositionGuard1122 IN_BURN_HOOK = new HookPositionGuard1122();
    private static final HookPositionGuard1122 IN_SPREAD_HOOK = new HookPositionGuard1122();
    private static final java.util.concurrent.atomic.AtomicInteger CONVERSION_FAILURES = new java.util.concurrent.atomic.AtomicInteger();
    private record PositionDirection(long pos, net.minecraft.core.Direction direction) {}

    private CoremodSites1122() {}

    /** The result of Forge's base block resistance method, with hooks run at the original return site. */
    public static float blockResistance(float value, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (!BLOCK_RESISTANCE.listed() || !BLOCK_RESISTANCE.active() || world == null || pos == null) return value;
        long key = pos.toLong();
        Object identity;
        try { identity = WorldBridge1122.accessIdentity(world); }
        catch (RuntimeException | LinkageError e) { failedConversion(e); return value; }
        if (!IN_RESISTANCE_HOOK.enter(identity, key)) return value;
        try {
            return ((Number) BLOCK_RESISTANCE.modify(0, value, world, pos)).floatValue();
        } finally {
            IN_RESISTANCE_HOOK.leave(identity, key);
        }
    }

    public static float blockResistance(float value, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        if (!(level instanceof net.minecraft.world.level.LevelAccessor access) || !BLOCK_RESISTANCE.listed() || !BLOCK_RESISTANCE.active()) return value;
        try {
            return blockResistance(value, WorldBridge1122.wrap(access), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
        } catch (RuntimeException | LinkageError e) {
            failedConversion(e);
            return value;
        }
    }

    /** The result of Forge's fire-neighbor check; preserves boolean operators inserted by the original transformer. */
    public static boolean canCatchFire(boolean value, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        if (!FIRE_CATCH.listed() || !FIRE_CATCH.active()) return value;
        try {
            return canCatchFire(value, WorldBridge1122.access(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
        } catch (RuntimeException | LinkageError e) {
            failedConversion(e);
            return value;
        }
    }

    public static boolean canCatchFire(boolean value, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess access,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (!FIRE_CATCH.listed() || !FIRE_CATCH.active() || access == null || pos == null) return value;
        long key = pos.toLong();
        Object identity;
        try { identity = WorldBridge1122.accessIdentity(access); }
        catch (RuntimeException | LinkageError e) { failedConversion(e); return value; }
        if (!IN_FIRE_HOOK.enter(identity, key)) return value;
        try {
            return (boolean) FIRE_CATCH.modify(0, value, access, pos);
        } finally {
            IN_FIRE_HOOK.leave(identity, key);
        }
    }

    private static void failedConversion(Throwable error) {
        int n = CONVERSION_FAILURES.incrementAndGet();
        if (n <= 3 || n % 500 == 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/CoremodHooks")
                .warn("Could not convert a block hook context ({} failures): {}", n, error.toString());
    }

    /** Fire rate hooks run against the original fire position and direction. */
    public static int fireRate(Site site, int value, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
            net.minecraft.core.Direction direction) {
        if (!site.listed() || !site.active() || !(level instanceof net.minecraft.world.level.LevelAccessor access) || pos == null) return value;
        HookPositionGuard1122 guard = site == FIRE_BURN ? IN_BURN_HOOK : IN_SPREAD_HOOK;
        Object key = direction == null ? pos.asLong() : new PositionDirection(pos.asLong(), direction);
        if (!guard.enter(level, key)) return value;
        try {
            var world = WorldBridge1122.wrap(access);
            var legacyPos = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
            return direction == null ? ((Number) site.modify(0, value, world, legacyPos)).intValue()
                    : ((Number) site.modify(0, value, world, legacyPos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(direction))).intValue();
        } catch (RuntimeException | LinkageError e) {
            failedConversion(e);
            return value;
        } finally {
            guard.leave(level, key);
        }
    }

    /** {@link #RAINING_AT} / {@link #SNOW_AT} for the shim world {@code world}; hooks that ask the world again get the unhooked answer. */
    public static boolean worldAnswer(Site site, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean value) {
        if (!site.listed() || !site.active() || IN_WORLD_HOOK.get() != null || world == null) return value;
        IN_WORLD_HOOK.set(Boolean.TRUE);
        try {
            return (boolean) site.modify(0, value, world, pos);
        } finally {
            IN_WORLD_HOOK.remove();
        }
    }

    public static boolean raining(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, boolean value) {
        if (!RAINING_AT.listed() || !RAINING_AT.active() || IN_WORLD_HOOK.get() != null) return value;
        return worldAnswer(RAINING_AT, WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), value);
    }

    /** {@link #FALL_THROUGH}. */
    public static boolean fallThrough(net.minecraft.world.level.block.state.BlockState state, boolean value) {
        if (!FALL_THROUGH.listed() || !FALL_THROUGH.active()) return value;
        return (boolean) FALL_THROUGH.modify(0, value, StatesBridge1122.toLegacy(state));
    }

    /** {@link #NAME_SHOWN}: whether the name tag shows (near enough), or null when the game decides. */
    public static Boolean nameShown(net.minecraft.world.entity.LivingEntity entity) {
        return NAME_SHOWN.active() ? nameShown(EntityBridge1122.wrap(entity)) : null;
    }

    static Boolean nameShown(Object entity) {
        return NAME_SHOWN.answersOr(said -> said ? null : false, entity);
    }

    /** {@link #POTION_PARTICLES}: false when a hook says the particles are not drawn. */
    public static boolean potionParticles(net.minecraft.world.entity.LivingEntity entity) {
        return answers(POTION_PARTICLES, entity);
    }

    /** The first hook of a boolean place that asks about an entity: false when it says no, true when it says yes or there is none. */
    public static boolean answers(Site site, net.minecraft.world.entity.LivingEntity entity) {
        return !site.listed() || !site.active() || !Boolean.FALSE.equals(site.replace(Boolean.TRUE, EntityBridge1122.wrap(entity)));
    }

    public static int material(Site site, Object material, int value) {
        return site.listed() && site.active() ? (int) site.modify(0, value, material) : value;
    }

    public static float material(Site site, Object material, float value) {
        return site.listed() && site.active() ? (float) site.modify(0, value, material) : value;
    }

    public static void playersWake(net.minecraft.server.level.ServerLevel level) {
        if (PLAYERS_WAKE.active() && WorldBridge1122.wrap(level) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer world) PLAYERS_WAKE.fire(world);
    }

    /** Wiring of the places that are an event of the modern game. */
    public static void register(net.neoforged.bus.api.IEventBus gameBus) {
        CoremodGetters1122.register(gameBus); // a changed getter needs no hook call to be listed
        if (!CoremodSites.any()) return;
        CoremodSites.reportOnStart(gameBus);
        CoremodSitesMore1122.register(gameBus); // round 6 (also initialises its sites before the start report)
        if (ENTITY_TICK.listed()) gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) -> {
            if (ENTITY_TICK.active()) ENTITY_TICK.fire(EntityBridge1122.wrap(e.getEntity()));
        });
        if (ITEM_ENTITY_TICK.listed()) gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) -> {
            if (e.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity && ITEM_ENTITY_TICK.active()
                    && EntityBridge1122.wrap(e.getEntity()) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem item) ITEM_ENTITY_TICK.fire(item);
        });
    }
}
