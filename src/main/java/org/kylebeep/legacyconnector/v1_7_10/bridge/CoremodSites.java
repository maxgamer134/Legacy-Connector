package org.kylebeep.legacyconnector.v1_7_10.bridge;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.util.OwnMethods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Replays the hooks legacy coremods put into Minecraft 1.7.10's own classes. Those classes are gone, so the transformers cannot run; the loader instead lists
 * what they would have added ({@code CoremodHookScan}: each added static call with its <i>site</i>, the place in 1.7.10's code). A {@link Site} here is such
 * a place offered on the modern game: it names the 1.7.10 site keys it stands for and the values available there, and the code at the modern place (a mixin,
 * or the shim class itself) hands the values over. Nothing here knows a mod: any coremod that hooked a site is called, with the arguments its hook method
 * declares.
 *
 * <p>A hook that changes a value without receiving it (1.7.10 coremods then combined the two with a helper of their own next to the hook, e.g.
 * {@code ASMHelper.multiply(float, float)} or {@code and(boolean, boolean)}) has its result combined with the value through that helper; without one its
 * result replaces the value.
 *
 * <p>Arguments are bound by type: each parameter of a hook takes the first value the site offers that fits and is not taken yet (1.7.10 hooks receive the
 * receiver, the method's arguments and the value being changed in an order of the author's choosing, e.g. {@code getHealRate(EntityPlayer, int)} and
 * {@code getEntityGravity(double, Entity)}). A hook that asks for something a site does not offer is left out and reported, as are hooks at places not offered
 * yet; the report is one log line at start-up ({@code -Dlegacyconnector.coremodHooks.report=full} lists every hook).
 */
public final class CoremodSites {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Coremods");
    private static final String SHIM = "legacyconnector.v1_7_10.";
    private static final String SYNTH = "legacyconnector_synth.v1_7_10.";

    /** A discovered hook call: where, and the static method. */
    /** The loader's op column for a head hook that returns on false (CoremodHookDiscovery.RETURNS_ON_FALSE). */
    static final String RETURNS_ON_FALSE = "ifne_return";
    /** The op prefix of a hook whose answer the method returned, or returned a constant on (CoremodHookDiscovery.ANSWERS). */
    static final String ANSWERS = "answers:";
    /**
     * The op of an instance hook (the loader's {@code CoremodHookDiscovery.INSTANCE}): a method called on what a static getter returned or a static field
     * holds, which the op names. What the patched method did on the answer follows after a space, as the op of a static hook ({@link #use}).
     */
    static final String INSTANCE = "instance:";
    /** Operation of a mixin's handler at a method's return: it takes the result first and answers the one to return ({@code VanillaMixinHooks}). */
    static final String RESULT = "result";

    /**
     * {@code pushed}: the constants the transformer passes for the hook's last parameters, as the loader writes them (separated by a space, strings as
     * {@code "} and the URL-encoded text), or "".
     */
    record Listed(String site, String owner, String name, String desc, String op, String pushed) {
        Listed(String site, String owner, String name, String desc, String op) {
            this(site, owner, name, desc, op, "");
        }
    }

    /**
     * The key prefix the loader gives a hook whose method a coremod replaced and the shim class swaps in place (the loader's CoremodInPlaceSwaps): the swap
     * runs the hook wherever the shim method is called, so places keyed by the method do not take it. A place of the modern game the shim method never
     * reaches lists {@code SWAPPED + key} too.
     */
    public static final String SWAPPED = "swapped:";

    /**
     * The keys, each followed by its {@link #SWAPPED} form: for a place in the modern game (outside the shim's method) whose legacy method consists of
     * what the hook replaces, or does nothing. A coremod's change there leaves none of the method's own calls, so the loader swaps it in place.
     */
    public static String[] withSwapped(String... keys) {
        String[] out = new String[keys.length * 2];
        for (int i = 0; i < keys.length; i++) {
            out[2 * i] = keys[i];
            out[2 * i + 1] = SWAPPED + keys[i];
        }
        return out;
    }

    /** The hook lists the loader wrote, by place key, and which place takes which hook ({@link CoremodHookIndex}). */
    private static final CoremodHookIndex INDEX = new CoremodHookIndex();
    /** Site key (without the {@code @n} of repeats) to the hooks there, as the loader listed them. */
    private static final Map<String, List<Listed>> LISTED = load();
    private static final List<Site> SITES = new ArrayList<>();
    private static volatile boolean ready;

    // ---- the catalog: 1.7.10 places that exist on the modern game. Values are legacy views (EntityBridge.wrap).
    private static final Class<?> ENTITY = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> PLAYER = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> WORLD = legacyconnector.v1_7_10.net.minecraft.world.World.class;

    /** EntityLivingBase.moveEntityWithHeading, first thing: true cancels the vanilla movement. Values: entity, strafe, forward. */
    public static final Site TRAVEL = site("living entity movement", new Class<?>[] {LIVING, float.class, float.class},
            "net/minecraft/entity/EntityLivingBase.func_70612_e(FF)V#head-cancel");

    /** The gravity constant of an entity's movement step. Values: gravity, entity. */
    public static final Site GRAVITY = site("entity gravity", new Class<?>[] {double.class, ENTITY},
            "net/minecraft/entity/EntityLivingBase.func_70612_e(FF)V#after:ldc 0.08",
            "net/minecraft/entity/item/EntityItem.func_70071_h_()V#after:ldc 0.03999999910593033",
            "net/minecraft/entity/item/EntityFallingBlock.func_70071_h_()V#after:ldc 0.03999999910593033",
            "net/minecraft/entity/item/EntityMinecart.func_70071_h_()V#after:ldc 0.03999999910593033",
            "net/minecraft/entity/item/EntityTNTPrimed.func_70071_h_()V#after:ldc 0.03999999910593033",
            "net/minecraft/entity/projectile/EntityArrow.func_70071_h_()V#after:f2d",
            "net/minecraft/entity/projectile/EntityThrowable.func_70071_h_()V#after:invokevirtual net/minecraft/entity/projectile/EntityThrowable.func_70185_h()F");

    /**
     * FoodStats.onUpdate: the ticks between two natural heals (the first 80; the second, between two starvation hits, is
     * {@code CoremodSitesFood.STARVATION_RATE}: a coremod that patches both gets each hook called once, at its own place). Values: player, ticks.
     */
    public static final Site HEAL_RATE = site("natural healing rate", new Class<?>[] {PLAYER, int.class},
            "=net/minecraft/util/FoodStats.func_75118_a(Lnet/minecraft/entity/player/EntityPlayer;)V#const:80");

    /** MinecraftServer.run: the milliseconds of one tick (50). Value: milliseconds. */
    public static final Site TICK_MILLIS = site("server tick length", new Class<?>[] {long.class},
            "net/minecraft/server/MinecraftServer.run()V#const:50");

    /** World.updateWeather, first thing: true skips the weather step. Value: world. */
    public static final Site WEATHER = site("weather step", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.World.class},
            "net/minecraft/world/World.func_72835_b()V#head-cancel");

    /** EntityLivingBase.getArmSwingAnimationEnd: the ticks of an arm swing. Values: ticks, entity. */
    public static final Site SWING_TICKS = site("arm swing length", new Class<?>[] {int.class, LIVING},
            "net/minecraft/entity/EntityLivingBase.func_82166_i()I#tail");

    /** Entity.onEntityUpdate: whether a sprinting entity kicks up particles. Values: sprinting, entity. */
    public static final Site SPRINT_PARTICLES = site("sprint particles", new Class<?>[] {boolean.class, ENTITY},
            "net/minecraft/entity/Entity.func_70030_z()V#after:invokevirtual net/minecraft/entity/Entity.func_70051_ag()Z");

    /** World.removeEntity, last thing. Values: world, entity. */
    public static final Site ENTITY_REMOVED = site("entity removed from the world", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.World.class, ENTITY},
            "net/minecraft/world/World.func_72900_e(Lnet/minecraft/entity/Entity;)V#tail");

    /** EntityPlayer.attackTargetEntityWithCurrentItem: stands in for {@code target.attackEntityFrom(source, amount)}. Values: target, source, amount, attacker. */
    public static final Site PLAYER_ATTACK = site("player attack damage",
            new Class<?>[] {ENTITY, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class, PLAYER},
            "net/minecraft/entity/player/EntityPlayer.func_71059_n(Lnet/minecraft/entity/Entity;)V#replace:func_70097_a(Lnet/minecraft/util/DamageSource;F)Z");

    /** EntityMob.attackEntityAsMob (a hostile mob's melee hit): stands in for {@code target.attackEntityFrom(source, amount)}. Values: target, source, amount, attacker. */
    public static final Site MOB_ATTACK = site("hostile mob melee damage",
            new Class<?>[] {ENTITY, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class, ENTITY},
            "net/minecraft/entity/monster/EntityMob.func_70652_k(Lnet/minecraft/entity/Entity;)Z#replace:func_70097_a(Lnet/minecraft/util/DamageSource;F)Z");

    /**
     * The gravity constants themselves, where a hook stands in for the number (0.08 living, 0.04 item, 0.05 arrow): the modern gravity is scaled by
     * the hook's answer over that number, so attributes and other mods' changes stay. Value: entity.
     */
    public static final Site GRAVITY_LIVING = site("living entity gravity constant", new Class<?>[] {ENTITY},
            "net/minecraft/entity/EntityLivingBase.func_70612_e(FF)V#const:0.08");
    public static final Site GRAVITY_ITEM = site("item gravity constant", new Class<?>[] {ENTITY},
            "net/minecraft/entity/item/EntityItem.func_70071_h_()V#const:0.03999999910593033");
    public static final Site GRAVITY_ARROW = site("arrow gravity constant", new Class<?>[] {ENTITY},
            "net/minecraft/entity/projectile/EntityArrow.func_70071_h_()V#const:0.05");

    /** EntityPlayer.damageEntity: the amount before armour. Values: player, source, amount. */
    public static final Site PLAYER_DAMAGE = site("player damage amount",
            new Class<?>[] {PLAYER, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class},
            "net/minecraft/entity/player/EntityPlayer.func_70665_d(Lnet/minecraft/util/DamageSource;F)V#after:fload 2");

    /** EntityPlayer.damageEntity: the damage armour, enchantments and absorption left, just before it is taken off the health. Values: player, source, amount. */
    public static final Site PLAYER_DAMAGE_LEFT = site("player damage after armour and absorption",
            new Class<?>[] {PLAYER, legacyconnector.v1_7_10.net.minecraft.util.DamageSource.class, float.class},
            "net/minecraft/entity/player/EntityPlayer.func_70665_d(Lnet/minecraft/util/DamageSource;F)V"
                    + "#after:invokevirtual net/minecraft/entity/player/EntityPlayer.func_110149_m(F)V");

    /**
     * NetHandlerPlayServer.processVanilla250Packet, first thing: true leaves the packet out. FML 7.10 handed this method only the payloads of channels no mod
     * registered with it ({@code FmlChannelBridge.deliver} calls the place there, before the game's own {@code MC|} channels). Values: packet, net handler.
     */
    public static final Site SERVER_PAYLOAD = site("custom payload (server)", new Class<?>[] {
            legacyconnector.v1_7_10.net.minecraft.network.play.client.C17PacketCustomPayload.class, legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer.class},
            "net/minecraft/network/NetHandlerPlayServer.func_147349_a(Lnet/minecraft/network/play/client/C17PacketCustomPayload;)V#head-cancel")
            .returns(boolean.class);

    /** EntityPlayer.isInBed (the check that wakes a sleeper whose bed is gone), first thing: the method returning true keeps the player asleep, false wakes it. Value: player. */
    public static final Site IN_BED = site("sleeping without a bed", new Class<?>[] {PLAYER},
            "net/minecraft/entity/player/EntityPlayer.func_71065_l()Z#after:aload 0");

    /** World.isBlockIndirectlyGettingPowered, last thing. Values: powered, world, x, y, z. */
    public static final Site NEIGHBOR_POWERED = site("redstone: block powered by its neighbours",
            new Class<?>[] {boolean.class, legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class},
            "net/minecraft/world/World.func_72864_z(III)Z#tail").returns(boolean.class);

    /** World.getIndirectPowerLevelTo, last thing. Values: power, world, block at the position, x, y, z, direction. */
    public static final Site POWER_LEVEL = site("redstone: power level at a side",
            new Class<?>[] {int.class, legacyconnector.v1_7_10.net.minecraft.world.World.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class, int.class, int.class,
                    int.class, int.class},
            "net/minecraft/world/World.func_72878_l(IIII)I#tail").returns(int.class);

    /** EntityTracker.addEntityToTracker: the range (blocks) an entity is tracked at. Values: range, entity, update frequency. */
    public static final Site TRACKING_RANGE = site("entity tracking range", new Class<?>[] {int.class, ENTITY, int.class},
            "net/minecraft/entity/EntityTracker.func_72785_a(Lnet/minecraft/entity/Entity;IIZ)V#after:iload 2").returns(int.class);

    /** Entity.moveEntity: the distance one footstep counts (1). Values: entity, step. The hook answers the new step length. */
    public static final Site STEP_DISTANCE = site("footstep distance", new Class<?>[] {ENTITY, int.class},
            "net/minecraft/entity/Entity.func_70091_d(DDD)V#const:1").returns(float.class);

    /**
     * Item.getMovingObjectPositionFromPlayer, first thing: the hook answers with its own ray trace of the player's reach (a coremod that rotates the eye
     * and look direction for the entity's gravity); no answer (null) leaves the game's trace. Values: world, player, whether liquids are hit.
     */
    public static final Site ITEM_RAY_TRACE = site("item ray trace from the player",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.World.class, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, boolean.class},
            "net/minecraft/item/Item.func_77621_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Z)Lnet/minecraft/util/MovingObjectPosition;#head");

    /** {@link #ITEM_RAY_TRACE}: the hook's trace (a legacy result, the shim's {@code Item.getMovingObjectPositionFromPlayer} returns it), or null. */
    public static legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition itemRayTrace(
            legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, boolean liquids) {
        if (!ITEM_RAY_TRACE.listed() || !ITEM_RAY_TRACE.active()) return null;
        return ITEM_RAY_TRACE.replace(null, world, player, liquids) instanceof legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition m ? m : null;
    }

    /** World.getRainStrength: a hook that stands in for the whole answer (dimensions without rain). Values: world, partial tick. */
    public static final Site RAIN_STRENGTH = site("rain strength", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.world.World.class, float.class},
            "net/minecraft/world/World.func_72867_j(F)F#after:aload 0").returns(float.class);

    /** Block.onBlockDestroyedByExplosion, last thing (blocks that keep the base method). Values: block, world, x, y, z. */
    public static final Site BLOCK_EXPLODED = site("block destroyed by an explosion",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.Block.class, legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class},
            withSwapped("net/minecraft/block/Block.func_149723_a(Lnet/minecraft/world/World;IIILnet/minecraft/world/Explosion;)V#tail"));

    /** EntityXPOrb.onUpdate, last thing. Values: the orb. */
    public static final Site XP_ORB_TICK = site("experience orb tick", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb.class},
            "net/minecraft/entity/item/EntityXPOrb.func_70071_h_()V#tail");

    /** BlockFarmland.onFallenUpon: a hook that stands in for turning the farmland to dirt (it does that itself). Values: world, x, y, z, entity, fall distance. */
    public static final Site FARMLAND_TRAMPLE = site("farmland trampled",
            new Class<?>[] {WORLD, int.class, int.class, int.class, ENTITY, float.class},
            "net/minecraft/block/BlockFarmland.func_149746_a(Lnet/minecraft/world/World;IIILnet/minecraft/entity/Entity;F)V#replace:func_147449_b(IIILnet/minecraft/block/Block;)Z");

    /** WorldType.hasVoidParticles: a hook that answers instead of its "yes" (a switch for the particles and the fog at the bottom of the world). No values. */
    public static final Site VOID_PARTICLES = site("void particles", new Class<?>[0], "net/minecraft/world/WorldType.hasVoidParticles(Z)Z#const:1").returns(boolean.class);

    /** EntityLiving.canDespawn: a hook that answers instead of the base "yes". Values: the mob. */
    public static final Site FAR_DESPAWN = site("mob despawns far from players", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving.class},
            withSwapped("net/minecraft/entity/EntityLiving.func_70692_ba()Z#const:1")).returns(boolean.class);

    /** ItemStack.updateAnimation (the inventory tick of a stack), last thing. Values: stack, entity, slot, held. */
    public static final Site ITEM_TICK = site("item stack inventory tick",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, ENTITY, int.class, boolean.class},
            "net/minecraft/item/ItemStack.func_77945_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;IZ)V#tail");

    /** ItemStack.tryPlaceItemIntoWorld, after a use that counted. Values: stack, player, world, x, y, z, side, hit x, hit y, hit z. */
    public static final Site ITEM_USED = site("item used on a block",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, PLAYER, WORLD, int.class, int.class, int.class, int.class,
                    float.class, float.class, float.class},
            "net/minecraft/item/ItemStack.func_77943_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;IIIIFFF)Z"
                    + "#after:invokevirtual net/minecraft/entity/player/EntityPlayer.func_71064_a(Lnet/minecraft/stats/StatBase;I)V");

    /** The server's entity action packet, after it started the player's sprint. Values: player. */
    public static final Site SPRINT_STARTED = site("player started sprinting (server)", new Class<?>[] {PLAYER},
            "net/minecraft/network/NetHandlerPlayServer.func_147357_a(Lnet/minecraft/network/play/client/C0BPacketEntityAction;)V"
                    + "#after:invokevirtual net/minecraft/entity/player/EntityPlayerMP.func_70031_b(Z)V");

    /** The 40 levels above which the anvil refuses (container and screen). Values: none. */
    public static final Site ANVIL_MAX_COST = site("anvil maximum cost", new Class<?>[0],
            "net/minecraft/inventory/ContainerRepair.func_82848_d()V#const:40", "net/minecraft/inventory/ContainerRepair.func_82848_d()V#const:40@2", "net/minecraft/client/gui/GuiRepair.func_146979_b(II)V#const:40").returns(int.class);

    /** EntityArrow.onUpdate, first thing. Values: the arrow (as an entity: a hook for arrows is only called with the legacy arrow class). */
    public static final Site ARROW_TICK = site("arrow tick", new Class<?>[] {ENTITY},
            "net/minecraft/entity/projectile/EntityArrow.func_70071_h_()V#after:aload 0", "net/minecraft/entity/projectile/EntityArrow.func_70071_h_()V#head");

    /** EntityLiving.updateAITasks, first thing: a hook that answers true runs instead of the mob's AI. Values: the mob. */
    public static final Site AI_TASKS = site("mob AI tasks", new Class<?>[] {LIVING},
            "net/minecraft/entity/EntityLiving.func_70619_bc()V#head-cancel");

    /** EnchantmentHelper.calcItemStackEnchantability, the enchantability of the item. Values: stack, enchantability. */
    public static final Site ENCHANTABILITY = site("item enchantability", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class},
            "net/minecraft/enchantment/EnchantmentHelper.func_77514_a(Ljava/util/Random;IILnet/minecraft/item/ItemStack;)I#after:iload 5").returns(int.class);

    /** InventoryPlayer.getCurrentItem, last thing: the hook answers the stack. Values: the stack, the inventory. */
    public static final Site CURRENT_ITEM = site("held item of a player inventory",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer.class},
            "net/minecraft/entity/player/InventoryPlayer.func_70448_g()Lnet/minecraft/item/ItemStack;#tail").returns(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);

    /** ItemStack.readFromNBT, last thing. Values: the stack, the tag it was read from. */
    public static final Site STACK_READ = site("item stack read from NBT",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound.class},
            "net/minecraft/item/ItemStack.func_77963_c(Lnet/minecraft/nbt/NBTTagCompound;)V#tail");

    /** ItemStack.getRarity: a hook that answers instead of {@code getItem().getRarity(stack)}. Values: the stack. */
    public static final Site ITEM_RARITY = site("item rarity", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class},
            "net/minecraft/item/ItemStack.func_77953_t()Lnet/minecraft/item/EnumRarity;#replace:func_77973_b()Lnet/minecraft/item/Item;")
            .returns(legacyconnector.v1_7_10.net.minecraft.item.EnumRarity.class);

    /**
     * ContainerFurnace.transferStackInSlot (shift click): a hook that carries the whole method out instead of the base one (coremods that repair
     * the furnace's shift click). Values: the container, the player, the slot index.
     */
    public static final Site FURNACE_SHIFT_CLICK = site("furnace shift click",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.inventory.ContainerFurnace.class, PLAYER, int.class},
            "net/minecraft/inventory/ContainerFurnace.func_82846_b(Lnet/minecraft/entity/player/EntityPlayer;I)Lnet/minecraft/item/ItemStack;#replace:get(I)Ljava/lang/Object;")
            .returns(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);

    /**
     * Explosion.doExplosionA: a hook that stands in for {@code EnchantmentProtection.getBlastDamageReduction(entity, knockback)} for each living
     * entity in the blast. Values: the entity, the knockback factor before the entity's protection.
     */
    public static final Site EXPLOSION_KNOCKBACK = site("explosion knockback reduction", new Class<?>[] {ENTITY, double.class},
            "net/minecraft/world/Explosion.func_77278_a()V#replace:func_92092_a(Lnet/minecraft/entity/Entity;D)D").returns(double.class);

    /** World.checkBlockCollision, last thing: a hook answering true adds a collision the blocks do not have. Values: the world, the box. */
    public static final Site BLOCK_COLLISION_EXTRA = site("extra block collision",
            new Class<?>[] {WORLD, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class},
            "net/minecraft/world/World.func_72829_c(Lnet/minecraft/util/AxisAlignedBB;)Z#tail").returns(boolean.class);

    /** TileEntity.validate and invalidate, first thing (tile entities that keep or call the base method). Values: the tile entity. */
    public static final Site TILE_VALIDATE = site("tile entity validated", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.class},
            "net/minecraft/tileentity/TileEntity.func_145829_t()V#after:aload 0");
    public static final Site TILE_INVALIDATE = site("tile entity invalidated", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.class},
            "net/minecraft/tileentity/TileEntity.func_145843_s()V#after:aload 0");

    /** World.notifyBlocksOfNeighborChange, around the six updates. Values: world, x, y, z of the block that changed. */
    public static final Site NEIGHBORS_START = site("neighbour updates (start)", new Class<?>[] {WORLD, int.class, int.class, int.class},
            "net/minecraft/world/World.func_147459_d(IIILnet/minecraft/block/Block;)V#after:iload 1", "net/minecraft/world/World.func_147459_d(IIILnet/minecraft/block/Block;)V#head");
    public static final Site NEIGHBORS_STOP = site("neighbour updates (end)", new Class<?>[] {WORLD, int.class, int.class, int.class},
            "net/minecraft/world/World.func_147459_d(IIILnet/minecraft/block/Block;)V#tail");

    /** World.notifyBlockOfNeighborChange, first thing. Values: world, x, y, z of the block that is told. */
    public static final Site NEIGHBOR_NOTIFIED = site("neighbour update of one block", new Class<?>[] {WORLD, int.class, int.class, int.class},
            "net/minecraft/world/World.func_147460_e(IIILnet/minecraft/block/Block;)V#after:aload 0", "net/minecraft/world/World.func_147460_e(IIILnet/minecraft/block/Block;)V#head");

    /** EntityLivingBase.updatePotionEffects: the name of the particle an effect gives off ("mobSpell", "mobSpellAmbient"). Values: entity, name. */
    public static final Site POTION_PARTICLE_NAME = site("potion effect particle name", new Class<?>[] {ENTITY, String.class},
            "net/minecraft/entity/EntityLivingBase.func_70679_bo()V#const:\"mobSpell\"", "net/minecraft/entity/EntityLivingBase.func_70679_bo()V#const:\"mobSpellAmbient\"")
            .returns(String.class);

    /**
     * Entity.getShadowSize, its result (half the entity's height; Render.renderShadow measured the shadow from posY plus it), as hooks answer it (Fisk's
     * Superheroes scales it by a hero's size). Values: size, entity. The shim's Entity.getShadowSize (hosted entities) and the shadow source of the
     * other entities ({@link #shadowShift}).
     */
    public static final Site SHADOW_SIZE = site("shadow size", new Class<?>[] {float.class, ENTITY}, "net/minecraft/entity/Entity.func_70053_R()F#tail")
            .returns(float.class);

    /**
     * {@link #SHADOW_SIZE} for an entity that is not a hosted 1.7.10 one: how far the hooks move its shadow source (their answer minus the size they
     * were given), 0 without hooks.
     */
    public static double shadowShift(net.minecraft.world.entity.Entity entity) {
        if (!SHADOW_SIZE.active()) return 0.0D;
        legacyconnector.v1_7_10.net.minecraft.entity.Entity view = EntityBridge.wrap(entity);
        if (view == null) return 0.0D;
        float size = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$height(view) / 2.0F;
        return SHADOW_SIZE.modify(0, size, view) instanceof Number n && Float.isFinite(n.floatValue()) ? n.floatValue() - size : 0.0D;
    }

    private static final String SPAWN_PARTICLE = "net/minecraft/client/renderer/RenderGlobal.func_72726_b(Ljava/lang/String;DDDDDD)Lnet/minecraft/client/particle/EntityFX;";
    /**
     * RenderGlobal.doSpawnParticle, a spell particle made: the factor its size is multiplied by, from the particle's name (Fisk's Superheroes reads a hero's
     * size from the potion particle name its POTION_PARTICLE_NAME hook gave). Value: the name. Used for the potion effect particles of
     * {@link #POTION_PARTICLE_NAME}, scaled in the client's particle engine.
     */
    public static final Site POTION_PARTICLE_SCALE = site("potion particle scale", new Class<?>[] {String.class},
            SPAWN_PARTICLE + "#after:invokespecial net/minecraft/client/particle/EntitySpellParticleFX.<init>(Lnet/minecraft/world/World;DDDDDD)V").returns(float.class);
    /**
     * RenderGlobal.doSpawnParticle, the block of a "blockcrack_" / "blockdust_" particle read: false from a hook drops the particle (sprint and fall
     * particles of that block). Value: the block. The client's block and dust pillar particles.
     */
    public static final Site BLOCK_PARTICLE = site("block particle", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.Block.class},
            SPAWN_PARTICLE + "#after:istore 24");

    /** EntityPlayer.getArmorVisibility: the share of armour pieces worn (what mobs see of the player), as the hook answers it. Values: amount, player. */
    public static final Site ARMOR_VISIBILITY = site("armour visibility", new Class<?>[] {float.class, PLAYER},
            "net/minecraft/entity/player/EntityPlayer.func_82243_bO()F#after:fdiv").returns(float.class);

    /** EntityPlayer.getHurtSound: the name of the sound ("game.player.hurt"). Values: player, name. */
    public static final Site PLAYER_HURT_SOUND = site("player hurt sound", new Class<?>[] {PLAYER, String.class},
            withSwapped("net/minecraft/entity/player/EntityPlayer.func_70621_aR()Ljava/lang/String;#const:\"game.player.hurt\"")).returns(String.class);

    /** BlockLiquid.onBlockAdded, first thing: true skips the method (the liquid is not scheduled to flow). Values: block, world, x, y, z. */
    public static final Site LIQUID_ADDED = site("liquid block added",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.Block.class, WORLD, int.class, int.class, int.class},
            "net/minecraft/block/BlockLiquid.func_149726_b(Lnet/minecraft/world/World;III)V#cancel-after:iload 4");

    /** EntityFireworkRocket.onUpdate: the upward push per tick (0.04). Values: push, rocket. */
    public static final Site FIREWORK_LIFT = site("firework rocket lift", new Class<?>[] {double.class, ENTITY},
            "net/minecraft/entity/item/EntityFireworkRocket.func_70071_h_()V#after:ldc 0.04").returns(double.class);

    /** EntityLivingBase.moveEntityWithHeading: the horizontal distance moved in the tick, which drives the limb swing. Values: distance, entity. */
    public static final Site LIMB_SWING = site("limb swing distance", new Class<?>[] {float.class, LIVING},
            "net/minecraft/entity/EntityLivingBase.func_70612_e(FF)V#after:invokestatic net/minecraft/util/MathHelper.func_76133_a(D)F").returns(float.class);

    /** EntityFlying.moveEntityWithHeading, last thing (ghasts and other flying mobs). Values: the mob. */
    public static final Site FLYING_TRAVEL_END = site("flying mob movement (end)", new Class<?>[] {LIVING},
            "net/minecraft/entity/EntityFlying.func_70612_e(FF)V#tail");

    /** EntitySquid.onLivingUpdate, last thing. Values: the squid. */
    public static final Site SQUID_TICK = site("squid update", new Class<?>[] {LIVING},
            "net/minecraft/entity/passive/EntitySquid.func_70636_d()V#tail");

    /** ItemBow.onPlayerStoppedUsing: the ticks of a full draw (20). Values: ticks, player. */
    public static final Site BOW_DRAW_TIME = site("bow draw time", new Class<?>[] {float.class, PLAYER},
            "net/minecraft/item/ItemBow.func_77615_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;I)V#const:20.0")
            .returns(float.class);

    /** BlockPressurePlate.getPower: stands in for {@code world.getEntitiesWithinAABB(class, box)}. Values: world, entity class, box. */
    public static final Site PRESSURE_ENTITIES = site("entities on a pressure plate",
            new Class<?>[] {WORLD, Class.class, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class},
            "net/minecraft/block/BlockPressurePlate.func_150065_e(Lnet/minecraft/world/World;III)I#replace:func_72872_a(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;")
            .returns(List.class);

    /** BlockPressurePlate.getPower, after {@code entity.doesEntityNotTriggerPressurePlate()}: the answer is true for an entity that does not press. Values: answer, entity, sensitivity. */
    public static final Site PRESSURE_IGNORED = site("entity ignored by a pressure plate",
            new Class<?>[] {boolean.class, ENTITY, legacyconnector.v1_7_10.net.minecraft.block.BlockPressurePlate.Sensitivity.class},
            "net/minecraft/block/BlockPressurePlate.func_150065_e(Lnet/minecraft/world/World;III)I#after:invokevirtual net/minecraft/entity/Entity.func_145773_az()Z")
            .returns(boolean.class);

    /** World.setBlock: the block that is placed. Values: world, x, y, z, block, metadata, flags. */
    public static final Site SET_BLOCK_REPLACE = site("block placed in the world",
            new Class<?>[] {WORLD, int.class, int.class, int.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class, int.class, int.class},
            "net/minecraft/world/World.func_147465_d(IIILnet/minecraft/block/Block;II)Z#after:aload 4", "net/minecraft/world/World.func_147465_d(IIILnet/minecraft/block/Block;II)Z#after:iload 5")
            .returns(legacyconnector.v1_7_10.net.minecraft.block.Block.class);

    /** World.setBlock: the build height (256) above which nothing is placed. Values: height, world, x, y, z, block, metadata, flags. */
    public static final Site SET_BLOCK_LIMIT = site("build height of block placement",
            new Class<?>[] {int.class, WORLD, int.class, int.class, int.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class, int.class, int.class},
            "net/minecraft/world/World.func_147465_d(IIILnet/minecraft/block/Block;II)Z#after:sipush 256").returns(int.class);

    /** EntityAINearestAttackableTarget.shouldExecute: stands in for {@code world.selectEntitiesWithinAABB(class, box, selector)}. Values: the mob, entity class, box, selector. */
    public static final Site TARGET_CANDIDATES = site("mob target candidates",
            new Class<?>[] {LIVING, Class.class, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class, legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector.class},
            "net/minecraft/entity/ai/EntityAINearestAttackableTarget.func_75250_a()Z#replace:func_82733_a(Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;Lnet/minecraft/command/IEntitySelector;)Ljava/util/List;")
            .returns(List.class);

    /** NetHandlerPlayServer.processUseEntity: the squared distance within which a player may use an entity (36). Values: the connection, squared distance. */
    public static final Site USE_ENTITY_REACH = site("server reach of using an entity",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer.class, double.class},
            "net/minecraft/network/NetHandlerPlayServer.func_147340_a(Lnet/minecraft/network/play/client/C02PacketUseEntity;)V#after:dload 5").returns(double.class);

    /** EntityTracker.addEntityToTracker: the most blocks any entity is tracked at (the view distance). Values: range, entity. */
    public static final Site TRACKING_MAX = site("entity tracking range limit", new Class<?>[] {int.class, ENTITY},
            "net/minecraft/entity/EntityTracker.func_72785_a(Lnet/minecraft/entity/Entity;IIZ)V#after:getfield net/minecraft/entity/EntityTracker.field_72792_d I").returns(int.class);

    /** BlockFence.addCollisionBoxesToList, first thing: a hook that answers true added the boxes itself and the block's own are left out. Values: fence, world, x, y, z, box, list, entity. */
    public static final Site FENCE_BOXES = site("fence collision boxes",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.BlockFence.class, WORLD, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class, List.class, ENTITY},
            "net/minecraft/block/BlockFence.func_149743_a(Lnet/minecraft/world/World;IIILnet/minecraft/util/AxisAlignedBB;Ljava/util/List;Lnet/minecraft/entity/Entity;)V#cancel-after:iload 4");

    /** BlockPane.addCollisionBoxesToList, first thing: true gives the entity no collision with the pane. Values: pane, entity. */
    public static final Site PANE_IGNORED = site("pane collision ignored",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.BlockPane.class, ENTITY},
            "net/minecraft/block/BlockPane.func_149743_a(Lnet/minecraft/world/World;IIILnet/minecraft/util/AxisAlignedBB;Ljava/util/List;Lnet/minecraft/entity/Entity;)V#head-cancel");

    /**
     * BlockLiquid.addCollisionBoxesToList (a coremod override; the game's own is inherited from Block): the hook adds boxes to the list, which stand in for
     * the liquid's collision shape of that entity (a speedster running over water). Values: liquid, world, x, y, z, box, list, entity.
     */
    public static final Site LIQUID_BOXES = site("liquid collision boxes",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid.class, WORLD, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class, List.class, ENTITY},
            "net/minecraft/block/BlockLiquid.func_149743_a(Lnet/minecraft/world/World;IIILnet/minecraft/util/AxisAlignedBB;Ljava/util/List;Lnet/minecraft/entity/Entity;)V#head",
            "net/minecraft/block/BlockLiquid.func_149743_a(Lnet/minecraft/world/World;IIILnet/minecraft/util/AxisAlignedBB;Ljava/util/List;Lnet/minecraft/entity/Entity;)V#tail");

    /** BlockBasePressurePlate.updateTick, last thing. Values: plate, world, x, y, z. */
    public static final Site PLATE_TICK = site("pressure plate tick",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.BlockBasePressurePlate.class, WORLD, int.class, int.class, int.class},
            "net/minecraft/block/BlockBasePressurePlate.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#tail");

    /** Entity.moveEntity: the vertical movement after the collisions. Values: entity, movement after collisions, movement asked for. */
    public static final Site STEP_DOWN = site("entity step down", new Class<?>[] {ENTITY, double.class, double.class},
            "net/minecraft/entity/Entity.func_70091_d(DDD)V#after:aload 0").returns(double.class);

    /** Entity.moveEntity of an entity without collisions: a hook stands in for moving the bounding box. Values: entity, x, y, z. */
    public static final Site NOCLIP_MOVE = site("entity movement without collisions", new Class<?>[] {ENTITY, double.class, double.class, double.class},
            "net/minecraft/entity/Entity.func_70091_d(DDD)V#replace:func_72317_d(DDD)Lnet/minecraft/util/AxisAlignedBB;").plain();

    /** World.getClosestVulnerablePlayerToEntity: stands in for the closest player the mob may attack. Values: the mob, x, y, z, distance. */
    public static final Site CLOSEST_VULNERABLE = site("closest vulnerable player",
            new Class<?>[] {ENTITY, double.class, double.class, double.class, double.class},
            "net/minecraft/world/World.func_72856_b(Lnet/minecraft/entity/Entity;D)Lnet/minecraft/entity/player/EntityPlayer;#replace:func_72846_b(DDDD)Lnet/minecraft/entity/player/EntityPlayer;")
            .returns(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class);

    /** NetHandlerPlayServer.processUseEntity: stands in for the "is this entity an arrow" check that keeps players from attacking it. Values: the entity. */
    public static final Site ARROW_TARGET = site("entity counted as an arrow when attacked", new Class<?>[] {ENTITY},
            "net/minecraft/network/NetHandlerPlayServer.func_147340_a(Lnet/minecraft/network/play/client/C02PacketUseEntity;)V#before:ifne").returns(boolean.class);

    /** TileEntityFurnace.updateEntity, first thing: true skips the furnace's own update (another block took the furnace over). Values: the furnace. */
    public static final Site FURNACE_TAKEN_OVER = site("furnace taken over",
            new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace.class},
            "net/minecraft/tileentity/TileEntityFurnace.func_145845_h()V#head-cancel");

    /**
     * Entity.getBrightnessForRender: replaces the block height the light of a rendered entity is read at (the hook receives the entity and answers the
     * height, as the number {@code floor(posY - yOffset + height * 0.66)} the game computes there). Value: entity.
     */
    public static final Site BRIGHTNESS_Y = site("height of an entity's light look-up", new Class<?>[] {ENTITY},
            "net/minecraft/entity/Entity.func_70070_b(F)I#replace:func_76128_c(D)I").returns(int.class);

    /**
     * EntityLivingBase.moveEntityWithHeading, client: a hook after the "is this the client" check; answering false takes the entity out of the slow fall
     * the game applies in chunks that are not loaded yet (normal gravity applies instead).
     */
    public static final Site SLOW_FALL = site("slow fall in chunks not loaded yet", new Class<?>[0],
            "net/minecraft/entity/EntityLivingBase.func_70612_e(FF)V#after:ifeq").returns(boolean.class);

    /**
     * World.getCollidingBoundingBoxes: a hook that takes the whole method over and answers the boxes an entity collides with in a region (instead of
     * the blocks' and entities' own boxes). Values: world, entity, the region (a query without an entity keeps the game's answer).
     */
    public static final Site COLLISION_BOXES = site("boxes an entity collides with",
            new Class<?>[] {WORLD, ENTITY, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class},
            "net/minecraft/world/World.func_72945_a(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;#replace:func_72314_b(DDD)Lnet/minecraft/util/AxisAlignedBB;")
            .returns(List.class);

    /** The model sites: client classes, so apart from the rest. Values: model, entity, the six animation numbers. */
    public static final class Client {
        /**
         * EntityRenderer.getMouseOver, right after it cleared the entity looked at: a hook answering true leaves the picking out (the hook set the
         * target to nothing: a miss).
         */
        public static final Site MOUSE_OVER = site("what the crosshair points at", new Class<?>[0],
                "net/minecraft/client/renderer/EntityRenderer.func_78473_a(F)V#cancel-after:putfield net/minecraft/client/Minecraft.field_147125_j Lnet/minecraft/entity/Entity;")
                .returns(boolean.class);

        private static final Class<?>[] MODEL = {legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped.class, ENTITY, float.class, float.class, float.class,
                float.class, float.class, float.class};
        private static final String BIPED = "net/minecraft/client/model/ModelBiped.";
        /** ModelBiped.render, first and last thing. */
        public static final Site RENDER_PRE = site("biped model render (start)", MODEL, BIPED + "func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V#after:aload 0",
                BIPED + "func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V#head").ofModel();
        public static final Site RENDER_POST = site("biped model render (end)", MODEL, BIPED + "func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V#tail").ofModel();
        /** ModelBiped.render, right after its setRotationAngles call (a pose applied over the vanilla one, before the parts are drawn). */
        public static final Site RENDER_POSED = site("biped model render (after the pose)", MODEL,
                BIPED + "func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V#after:invokevirtual net/minecraft/client/model/ModelBiped.func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V").ofModel();
        /** ModelBiped.setRotationAngles, first and last thing. */
        public static final Site ANGLES_PRE = site("biped model pose (start)", MODEL, BIPED + "func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V#after:aload 0",
                BIPED + "func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V#head").ofModel();
        public static final Site ANGLES_POST = site("biped model pose (end)", MODEL, BIPED + "func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V#tail").ofModel();

        /**
         * EntityPlayerSP.onLivingUpdate, right after the keyboard was read (MovementInput.updatePlayerMoveState), before the slowdown of an item in use.
         * Values: player, its movement input.
         */
        public static final Site MOVEMENT_INPUT = site("movement input",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP.class, legacyconnector.v1_7_10.net.minecraft.util.MovementInput.class},
                "net/minecraft/client/entity/EntityPlayerSP.func_70636_d()V#after:invokevirtual net/minecraft/util/MovementInput.func_78898_a()V");
        /** Minecraft.rightClickMouse, first thing: true drops the click. */
        public static final Site USE_CLICK = site("right click", new Class<?>[0], "net/minecraft/client/Minecraft.func_147121_ag()V#head-cancel");
        /** Minecraft.startGame, last thing. */
        public static final Site GAME_STARTED = site("game started", new Class<?>[0], "net/minecraft/client/Minecraft.func_71384_a()V#tail");

        private static final Class<?> PLAYER_SP = legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP.class;
        private static final String MC = "net/minecraft/client/Minecraft.";

        /** Minecraft.clickMouse and sendClickBlockToController, first thing: true skips the left click (attack, block breaking). */
        public static final Site LEFT_CLICK = site("left click", new Class<?>[0], MC + "func_147116_af()V#head-cancel", MC + "func_147115_a(Z)V#head-cancel");
        /** Minecraft.rightClickMouse: the ticks before the next right click (4). */
        public static final Site RIGHT_CLICK_DELAY = site("right click delay", new Class<?>[] {int.class}, MC + "func_147121_ag()V#const:4").returns(int.class);
        /**
         * NetHandlerPlayClient.handleCustomPayload, first thing: true leaves the packet out. FML 7.10 handed this method only the payloads of channels no mod
         * registered with it ({@code FmlChannelBridge.deliver} calls the place there). Values: packet, net handler.
         */
        public static final Site CUSTOM_PAYLOAD = site("custom payload (client)", new Class<?>[] {
                legacyconnector.v1_7_10.net.minecraft.network.play.server.S3FPacketCustomPayload.class,
                legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.class},
                "net/minecraft/client/network/NetHandlerPlayClient.func_147240_a(Lnet/minecraft/network/play/server/S3FPacketCustomPayload;)V#head-cancel")
                .returns(boolean.class);
        /**
         * Minecraft.loadWorld(world, message), early (after the achievement toast is cleared): it ran on joining, on every dimension change and on leaving
         * (null world). The modern place is {@code updateLevelInEngines}, which the game calls on each of those.
         */
        public static final Site WORLD_CHANGE = site("client world loaded or left", new Class<?>[0],
                MC + "func_71353_a(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V#after:invokevirtual net/minecraft/client/gui/achievement/GuiAchievement.func_146257_b()V");
        /** SkinManager.loadSkin(texture, type, callback), first thing (the shim's own method). Values: texture, type, callback. */
        public static final Site SKIN_LOAD = site("skin texture load", new Class<?>[] {com.mojang.authlib.minecraft.MinecraftProfileTexture.class,
                com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.class,
                legacyconnector.v1_7_10.net.minecraft.client.resources.SkinManager.SkinAvailableCallback.class},
                "net/minecraft/client/resources/SkinManager.func_152789_a(Lcom/mojang/authlib/minecraft/MinecraftProfileTexture;Lcom/mojang/authlib/minecraft/MinecraftProfileTexture$Type;Lnet/minecraft/client/resources/SkinManager$SkinAvailableCallback;)Lnet/minecraft/util/ResourceLocation;#head");
        /** PlayerControllerMP.onPlayerDestroyBlock, first thing: when the method returns there, the block is left. */
        public static final Site BLOCK_DESTRUCTION = site("block destruction", new Class<?>[0], "net/minecraft/client/multiplayer/PlayerControllerMP.func_78751_a(IIII)Z#head");
        /** EntityPlayerSP.setSprinting: true keeps the player from sprinting. Values: player, sprinting. */
        public static final Site SPRINT = site("sprinting", new Class<?>[] {PLAYER_SP, boolean.class},
                "net/minecraft/client/entity/EntityPlayerSP.func_70031_b(Z)V#cancel-after:iload 1");
        /** EntityPlayerSP.getFOVMultiplier: stands in for {@code capabilities.getWalkSpeed()}. Values: capabilities, player. */
        public static final Site FOV_WALK_SPEED = site("field of view walk speed",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.class, PLAYER_SP},
                "net/minecraft/client/entity/EntityPlayerSP.func_71151_f()F#replace:func_75094_b()F");
        /** EntityRenderer.updateLightmap: whether the player has night vision. Value: has it. */
        public static final Site NIGHT_VISION_ACTIVE = site("night vision (light map)", new Class<?>[] {boolean.class},
                "net/minecraft/client/renderer/EntityRenderer.func_78472_g(F)V#after:invokevirtual net/minecraft/client/entity/EntityClientPlayerMP.func_70644_a(Lnet/minecraft/potion/Potion;)Z")
                .returns(boolean.class);
        /**
         * EntityRenderer.getNightVisionBrightness, first thing: whether the night vision effect counts. A hook that answers false gives the amount without the
         * effect (nothing, then the amount hooks). Value: the player.
         */
        public static final Site NIGHT_VISION_GATE = site("night vision (has the effect)", new Class<?>[] {PLAYER},
                "net/minecraft/client/renderer/EntityRenderer.func_82830_a(Lnet/minecraft/entity/player/EntityPlayer;F)F#after:aload 1").returns(boolean.class);
        /** EntityRenderer.getNightVisionBrightness. Values: amount, player, partial tick. */
        public static final Site NIGHT_VISION_AMOUNT = site("night vision amount", new Class<?>[] {float.class, PLAYER, float.class},
                "net/minecraft/client/renderer/EntityRenderer.func_82830_a(Lnet/minecraft/entity/player/EntityPlayer;F)F#after:aload 1",
                "net/minecraft/client/renderer/EntityRenderer.func_82830_a(Lnet/minecraft/entity/player/EntityPlayer;F)F#tail").returns(float.class);

        /** GuiSleepMP.wakeFromSleep (the "Leave Bed" button), last thing. */
        public static final Site SLEEP_CANCELLED = site("leave bed button", new Class<?>[0], "net/minecraft/client/gui/GuiSleepMP.func_146418_g()V#tail");

        /** GuiContainer.keyTyped, last thing. Values: character, 1.7.10 key code. */
        public static final Site CONTAINER_KEY = site("key typed in a container screen", new Class<?>[] {char.class, int.class},
                "net/minecraft/client/gui/inventory/GuiContainer.func_73869_a(CI)V#tail");

        /** {@link #MOUSE_OVER}: whether a hook took the picking over (the target is then a miss). */
        public static boolean mouseOverTaken() {
            if (!MOUSE_OVER.active()) return false;
            Object[] answer = MOUSE_OVER.answer();
            return answer != null && Boolean.TRUE.equals(answer[0]);
        }

        /** {@link #LEFT_CLICK}. */
        public static boolean leftClick() {
            return LEFT_CLICK.active() && LEFT_CLICK.cancels();
        }

        /** {@link #RIGHT_CLICK_DELAY}. */
        public static int rightClickDelay(int ticks) {
            return RIGHT_CLICK_DELAY.active() ? ((Number) RIGHT_CLICK_DELAY.modify(0, ticks)).intValue() : ticks;
        }

        /** {@link #BLOCK_DESTRUCTION}: what the method returned at its start, or null when the block is destroyed as usual. */
        public static Boolean blockDestruction() {
            return BLOCK_DESTRUCTION.active() ? BLOCK_DESTRUCTION.answersOr(said -> said ? false : null) : null;
        }

        /** {@link #SPRINT}: whether a hook keeps this entity from sprinting (only the local player is a client player). */
        public static boolean sprintCancelled(net.minecraft.world.entity.LivingEntity entity, boolean sprinting) {
            if (!sprinting || !SPRINT.active() || !(entity instanceof net.minecraft.client.player.LocalPlayer)) return false;
            return SPRINT.cancels(EntityBridge.wrap(entity), true);
        }

        /** {@link #FOV_WALK_SPEED}. */
        public static float fovWalkSpeed(net.minecraft.client.player.AbstractClientPlayer player, float walkSpeed) {
            if (!FOV_WALK_SPEED.active() || !(player instanceof net.minecraft.client.player.LocalPlayer)
                    || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer view)) return walkSpeed;
            return FOV_WALK_SPEED.replace(walkSpeed, view.capabilities, view) instanceof Number n ? n.floatValue() : walkSpeed;
        }

        /** {@link #NIGHT_VISION_ACTIVE}. */
        public static boolean nightVisionActive(boolean active) {
            return NIGHT_VISION_ACTIVE.active() ? Boolean.TRUE.equals(NIGHT_VISION_ACTIVE.modify(0, active)) : active;
        }

        /** {@link #NIGHT_VISION_GATE}: whether the player's night vision effect counts. */
        public static boolean nightVisionCounts(net.minecraft.world.entity.LivingEntity entity) {
            if (!NIGHT_VISION_GATE.active() || !(EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer view)) return true;
            return !NIGHT_VISION_GATE.vetoes(view);
        }

        /** {@link #NIGHT_VISION_AMOUNT}. */
        public static float nightVisionAmount(net.minecraft.world.entity.LivingEntity entity, float amount, float partialTick) {
            if (!NIGHT_VISION_AMOUNT.active() || !(EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer view)) return amount;
            return ((Number) NIGHT_VISION_AMOUNT.modify(0, amount, view, partialTick)).floatValue();
        }

        private static final String ER = "net/minecraft/client/renderer/EntityRenderer.";

        /** Minecraft.runTick, after the pick block key was handled. */
        /**
         * Minecraft.runTick: every read of the attack key ({@code keyBindAttack}) while it handles the mouse buttons; a hook answers the key that counts
         * (Fisk's Superheroes swaps attack and use for some heroes). Place: the reads of {@code keyAttack} in 1.21's {@code handleKeybinds}. Value: the key.
         */
        public static final Site ATTACK_KEY = site("attack key read", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding.class},
                MC + "func_71407_l()V#after:getfield net/minecraft/client/settings/GameSettings.field_74312_F Lnet/minecraft/client/settings/KeyBinding;")
                .returns(legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding.class);
        /** Minecraft.runTick: every read of the use key ({@code keyBindUseItem}), as {@link #ATTACK_KEY}. Value: the key. */
        public static final Site USE_KEY = site("use key read", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding.class},
                MC + "func_71407_l()V#after:getfield net/minecraft/client/settings/GameSettings.field_74313_G Lnet/minecraft/client/settings/KeyBinding;")
                .returns(legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding.class);

        /** {@link #ATTACK_KEY} and {@link #USE_KEY}: the modern key mapping of the legacy key a hook answers ({@code key} without a hook or view). */
        public static net.minecraft.client.KeyMapping clickKey(Site site, net.minecraft.client.KeyMapping key) {
            if (!site.active()) return key;
            var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
            var settings = mc == null ? null : legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$gameSettings(mc);
            if (settings == null) return key;
            var legacy = site == ATTACK_KEY ? settings.keyBindAttack : settings.keyBindUseItem;
            if (legacy == null || legacy.mcc$modern() != key) return key;
            return site.modify(0, legacy) instanceof legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding answer ? answer.mcc$modern() : key;
        }

        public static final Site PICK_BLOCK = site("pick block key", new Class<?>[0], MC + "func_71407_l()V#after:invokespecial net/minecraft/client/Minecraft.func_147112_ai()V");
        /** EntityRenderer.updateCameraAndRender: a hook answering true takes the mouse look over (the game's own turning is left out). */
        public static final Site MOUSE_OVERRIDE = site("mouse look override", new Class<?>[0], ER + "func_78480_b(F)V#after:ifeq");
        /**
         * ItemRenderer.renderItemInFirstPerson: the held stack it draws, passed through hooks (a hero's suit hiding the item). Place: the main hand stack
         * of 1.21's {@code renderHandsWithItems} (1.7.10 drew one hand). Values: the stack, the player.
         */
        public static final Site HAND_ITEM = site("first person held item", new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, LIVING},
                "net/minecraft/client/renderer/ItemRenderer.func_78440_a(F)V#after:getfield net/minecraft/client/renderer/ItemRenderer.field_78453_b"
                        + " Lnet/minecraft/item/ItemStack;").returns(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);
        /**
         * ItemRenderer.renderItemInFirstPerson: each read of the player's swing progress, passed through hooks (Fisk's Superheroes swings the hand for its
         * own punches). Place: the attack animation 1.21's {@code renderHandsWithItems} reads once for both hands. Values: the swing, the player, partial tick.
         */
        public static final Site HAND_SWING = site("first person swing", new Class<?>[] {float.class, LIVING, float.class},
                "net/minecraft/client/renderer/ItemRenderer.func_78440_a(F)V#after:invokevirtual net/minecraft/client/entity/EntityClientPlayerMP.func_70678_g(F)F")
                .returns(float.class);

        /**
         * EntityPlayerSP.onLivingUpdate: how far sneaking lowers the player's eyes (ySize 0.2), as hooks answer it. Values: drop, player. 1.21 lowers
         * the camera by the crouching pose's eye height; that drop is scaled by the hooks' answer over 0.2.
         */
        public static final Site SNEAK_EYE_DROP = site("sneaking eye drop", new Class<?>[] {double.class, LIVING},
                "net/minecraft/client/entity/EntityPlayerSP.func_70636_d()V#after:ldc 0.2").returns(double.class);

        /** {@link #SNEAK_EYE_DROP}: the eye height the camera moves to for the local player while it crouches. */
        public static float sneakEyeHeight(net.minecraft.world.entity.Entity entity, float eyeHeight) {
            if (!SNEAK_EYE_DROP.active() || !(entity instanceof net.minecraft.client.player.LocalPlayer player) || !player.isCrouching()) return eyeHeight;
            double factor = sneakFactor(SNEAK_EYE_DROP, 0.2D, player);
            if (factor == 1.0D) return eyeHeight;
            float standing = org.kylebeep.legacyconnector.core.LegacyEntitySizes.standingEye(player); // with the size a mod gave the player, as eyeHeight has it
            return (float) (standing - (standing - eyeHeight) * factor);
        }

        private static double sneakFactor(Site site, double drop, net.minecraft.world.entity.LivingEntity entity) {
            return site.modify(0, drop, EntityBridge.wrap(entity)) instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() >= 0.0D
                    ? n.doubleValue() / drop : 1.0D;
        }

        /**
         * World.getSkyBlockTypeBrightness, its result (the stored light of one type at a block), as hooks answer it (Fisk's Superheroes darkens the sky
         * light inside its shadow domes). Values: light, world, light type, x, y, z. 1.21 reads the client's light through
         * {@code BlockAndTintGetter.getBrightness} (chunk meshing, entity light; Sodium's level slice has its own); the hooks answer the sky light there.
         * ChunkCache's hooks of the same method name a class the coremod adds to ChunkCache and come back to this one.
         */
        public static final Site SKY_LIGHT = site("sky light", new Class<?>[] {int.class, WORLD, legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.class,
                int.class, int.class, int.class}, "net/minecraft/world/World.func_72925_a(Lnet/minecraft/world/EnumSkyBlock;III)I#tail").returns(int.class);

        /**
         * Block.shouldSideBeRendered (the base method, tail): whether a face shows, as hooks answer it (Fisk's Superheroes shows the faces a phasing
         * player looks through). Values: answer, block, world, x, y, z of the neighbour, side. The shim's Block.shouldSideBeRendered, and 1.21's face
         * culling ({@code Block.shouldRenderFace}, Sodium's occlusion cache) for blocks whose legacy class keeps the base method.
         */
        public static final Site SIDE_RENDERED = site("block side rendered", new Class<?>[] {boolean.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class,
                legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class, int.class},
                "net/minecraft/block/Block.func_149646_a(Lnet/minecraft/world/IBlockAccess;IIII)Z#tail").returns(boolean.class);

        /** Legacy block classes that keep the base shouldSideBeRendered (the one the coremods patched). */
        private static final ClassValue<Boolean> BASE_SIDE_RULE = new ClassValue<>() {
            @Override
            protected Boolean computeValue(Class<?> type) {
                return !org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(type, "shouldSideBeRendered");
            }
        };

        /** {@link #SIDE_RENDERED} for 1.21's face culling: whether the face of {@code state} toward {@code neighbour} is drawn. */
        public static boolean sideRendered(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
                net.minecraft.core.BlockPos neighbour, net.minecraft.core.Direction face, boolean drawn) {
            if (!SIDE_RENDERED.active()) return drawn;
            legacyconnector.v1_7_10.net.minecraft.block.Block block = BlockBridge.legacyBlock(state);
            if (block == null || !BASE_SIDE_RULE.get(block.getClass())) return drawn;
            return meshing(SIDE_RENDERED, drawn, block, BlockAccessView.of(level), neighbour.getX(), neighbour.getY(), neighbour.getZ(),
                    face.get3DDataValue()) instanceof Boolean b ? b : drawn;
        }

        /** {@link #SKY_LIGHT}: the client's sky light at a block as the hooks answer it. */
        public static int skyLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int light) {
            if (level == null || !level.isClientSide() || !SKY_LIGHT.active()) return light;
            return meshing(SKY_LIGHT, light, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level),
                    legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, pos.getX(), pos.getY(), pos.getZ()) instanceof Number n
                    ? Math.max(0, Math.min(15, n.intValue())) : light;
        }

        /** Serializes the calls of places that chunk meshing threads reach ({@link #SKY_LIGHT}, {@link #SIDE_RENDERED}). */
        private static final Object MESHING_LOCK = new Object();
        /** Until when (System.currentTimeMillis) such places answer their own value off the client thread after a hook failed there. */
        private static volatile long meshingPausedUntil;
        private static volatile long meshingLastLog;

        /**
         * A place 1.7.10 reached only on the client thread (it meshed chunks there) that 1.21's meshing threads (vanilla's and Sodium's) now reach: its
         * hooks run one call at a time, so two threads never walk (and clean up) a mod's map at once; a hook that fails off the client thread makes the
         * place answer its own value there for 10 s (a map another thread was changing; logged at most once a minute). Value 0 is the place's own answer.
         */
        static Object meshing(Site site, Object... values) {
            boolean clientThread = isClientThread();
            if (!clientThread && System.currentTimeMillis() < meshingPausedUntil) return values[0];
            synchronized (MESHING_LOCK) {
                int before = site.failureCount();
                Object own = values[0];
                Object answer = site.modify(0, values);
                if (clientThread || site.failureCount() == before) return answer;
                long now = System.currentTimeMillis();
                meshingPausedUntil = now + 10_000L;
                if (now - meshingLastLog > 60_000L) {
                    meshingLastLog = now;
                    LOG.warn("A coremod hook failed on a chunk meshing thread ({}); its place answers its own value there for 10 s", site.label);
                }
                return own;
            }
        }

        /** Whether the meshing place is in a pause (tests). */
        public static boolean meshingPaused() {
            return System.currentTimeMillis() < meshingPausedUntil;
        }

        private static boolean isClientThread() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            return mc == null || mc.isSameThread();
        }

        private static final String PARTICLES = "net/minecraft/client/particle/EffectRenderer.";
        /**
         * EffectRenderer.renderParticles: the step from one unlit layer to the next, answered by hooks (Fisk's Superheroes draws its own layer 4 there and
         * steps over the lit layer 3). With such a hook, particles of layers past 3 keep their own list and the unlit pass goes up to the last list, as the
         * mods' patched loop did. Value: the layer just drawn. Answer: the next one.
         */
        public static final Site PARTICLE_NEXT_LAYER = site("particle layer step", new Class<?>[] {int.class},
                PARTICLES + "func_78874_a(Lnet/minecraft/entity/Entity;F)V#after:invokestatic org/lwjgl/opengl/GL11.glAlphaFunc(IF)V").returns(int.class);
        /** EffectRenderer.renderParticles, a layer's batch started: hooks bind the texture of their own layers. Value: the layer. */
        public static final Site PARTICLE_LAYER_TEXTURE = site("particle layer texture", new Class<?>[] {int.class},
                PARTICLES + "func_78874_a(Lnet/minecraft/entity/Entity;F)V#after:invokevirtual net/minecraft/client/renderer/Tessellator.func_78382_b()V");
        /** EffectRenderer.getStatistics: the particle count shown, from hooks (every layer counted). Value: the layer lists. */
        public static final Site PARTICLE_COUNT = site("particle count", new Class<?>[] {java.util.List[].class},
                PARTICLES + "func_78869_b()Ljava/lang/String;#replace:size()I").returns(int.class);

        /** The client made a particle: scales it when it is the potion particle a {@link CoremodSites#POTION_PARTICLE_SCALE} hook sized. */
        public static void particleMade(net.minecraft.core.particles.ParticleOptions options, net.minecraft.client.particle.Particle particle) {
            if (scaledOptions == null || options != scaledOptions) return;
            scaledOptions = null;
            if (particle != null) particle.scale(scale);
        }

        /** {@link #PARTICLE_NEXT_LAYER}: the unlit layer after {@code layer} (the next index without a hook). */
        public static int nextParticleLayer(int layer) {
            return PARTICLE_NEXT_LAYER.active() && PARTICLE_NEXT_LAYER.modify(0, layer) instanceof Number n && n.intValue() > layer ? n.intValue() : layer + 1;
        }

        private static final String ITEM_ICON = "net/minecraft/entity/player/EntityPlayer.func_70620_b(Lnet/minecraft/item/ItemStack;I)Lnet/minecraft/util/IIcon;";
        /**
         * EntityPlayer.getItemIcon, the bow drawn by the player: the use time from which the fully drawn icon shows (18 ticks), passed through hooks (a hero
         * drawing faster). Place: the bow's {@code pull} item property, whose model overrides show the stages ({@link #bowPull}). Values: the player, 18.
         */
        public static final Site BOW_FULL_DRAW = site("bow fully drawn icon time", new Class<?>[] {PLAYER, int.class}, ITEM_ICON + "#const:18").returns(int.class);
        /** The same for the half drawn icon (shown after 13 ticks). Values: the player, 13. */
        public static final Site BOW_HALF_DRAW = site("bow half drawn icon time", new Class<?>[] {PLAYER, int.class}, ITEM_ICON + "#const:13").returns(int.class);

        /**
         * {@link #BOW_FULL_DRAW} / {@link #BOW_HALF_DRAW} on 1.21's bow {@code pull} (use ticks / 20; the bow model shows the half drawn stage from 0.65 = 13
         * ticks, the full one from 0.9 = 18): with the hooks' times the pull is moved into the bracket 1.7.10 showed for that use time (half drawn past the
         * half time, full from the full time); unchanged when the hooks keep 13 and 18.
         */
        public static float bowPull(float pull, int useTicks, net.minecraft.world.entity.player.Player player) {
            if (!(BOW_FULL_DRAW.active() || BOW_HALF_DRAW.active())
                    || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer view)) return pull;
            int full = BOW_FULL_DRAW.active() && BOW_FULL_DRAW.modify(1, view, 18) instanceof Number n ? n.intValue() : 18;
            int half = BOW_HALF_DRAW.active() && BOW_HALF_DRAW.modify(1, view, 13) instanceof Number n ? n.intValue() : 13;
            if (full == 18 && half == 13) return pull;
            if (useTicks >= full) return Math.max(pull, 0.9F);
            if (useTicks > half) {
                float span = Math.max(1, full - half);
                return 0.65F + 0.24F * Math.min(1.0F, (useTicks - half) / span);
            }
            return Math.min(0.64F, 0.64F * useTicks / Math.max(1, half));
        }

        /** {@link #HAND_ITEM}: the main hand stack to draw. */
        public static net.minecraft.world.item.ItemStack handItem(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player) {
            if (!HAND_ITEM.active() || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase view)) return stack;
            var legacy = stack == null || stack.isEmpty() ? null : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
            Object answer = HAND_ITEM.modify(0, legacy, view);
            if (answer == legacy) return stack;
            return answer instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack s ? legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(s)
                    : net.minecraft.world.item.ItemStack.EMPTY;
        }

        /** {@link #HAND_SWING}: the swing progress the hands are drawn with. */
        public static float handSwing(float swing, net.minecraft.world.entity.player.Player player, float partialTick) {
            if (!HAND_SWING.active() || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase view)) return swing;
            return HAND_SWING.modify(0, swing, view, partialTick) instanceof Number n ? n.floatValue() : swing;
        }

        /** ItemRenderer.renderItemInFirstPerson, last thing. Values: the item renderer, partial tick. */
        public static final Site HAND_ITEMS_END = site("first person items (end)",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer.class, float.class},
                "net/minecraft/client/renderer/ItemRenderer.func_78440_a(F)V#tail");
        /** EntityRenderer.updateFogColor: the sky colour as a hook gives it. Value: world. */
        public static final Site SKY_COLOR_HOOK = site("sky colour", new Class<?>[] {WORLD}, ER + "func_78466_h(F)V#after:astore 5")
                .returns(legacyconnector.v1_7_10.net.minecraft.util.Vec3.class);
        /** EntityRenderer.updateFogColor: the fog colour as a hook gives it. Value: world. */
        public static final Site FOG_COLOR_HOOK = site("fog colour", new Class<?>[] {WORLD}, ER + "func_78466_h(F)V#after:astore 9")
                .returns(legacyconnector.v1_7_10.net.minecraft.util.Vec3.class);
        /**
         * EntityRenderer.setupCameraTransform, right before orientCamera (after the nausea wobble's last GL rotation): hooks turn the view with GL calls before
         * the camera's own pitch and yaw, a turn in view space (a flight bank, a camera shake). Values: the renderer, partial tick.
         */
        public static final Site CAMERA_START = site("camera orientation (start)",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class, float.class},
                ER + "func_78479_a(FI)V#after:invokestatic org/lwjgl/opengl/GL11.glRotatef(FFFF)V");
        /**
         * EntityRenderer.setupCameraTransform, right after {@code gluPerspective} (the projection matrix): hooks turn the projection with GL calls, outside
         * every view transform (an upside-down view). Place: the projection matrix of 1.21's {@code renderLevel}, before the hurt and bob transforms are
         * multiplied in, as 1.7.10 multiplied them in the model view after it. Value: partial tick.
         */
        public static final Site PROJECTION_TURN = site("projection turn", new Class<?>[] {float.class},
                ER + "func_78479_a(FI)V#after:invokestatic org/lwjgl/util/glu/Project.gluPerspective(FFFF)V");
        /**
         * EntityRenderer.setupCameraTransform, right after {@code setupViewBobbing} (inside its view bobbing check): hooks move the view with GL calls after
         * the bob. Place: after 1.21's {@code bobView} in {@code renderLevel}, on the same pose stack. Value: partial tick.
         */
        public static final Site VIEW_SHIFT = site("view shift after bobbing", new Class<?>[] {float.class},
                ER + "func_78479_a(FI)V#after:invokespecial net/minecraft/client/renderer/EntityRenderer.func_78475_f(F)V");
        /**
         * EntityRenderer.setupViewBobbing: the player's walked distance as the bob reads it (both reads of distanceWalkedModified and the one of
         * prevDistanceWalkedModified; a size mod scales the stride). Place: the same three reads ({@code walkDist}, {@code walkDistO}) in 1.21's
         * {@code bobView}. Values: the distance, the player, partial tick.
         */
        public static final Site VIEW_BOB_DISTANCE = site("view bob walked distance", new Class<?>[] {float.class, PLAYER, float.class},
                ER + "func_78475_f(F)V#after:getfield net/minecraft/entity/player/EntityPlayer.field_70140_Q F",
                ER + "func_78475_f(F)V#after:getfield net/minecraft/entity/player/EntityPlayer.field_70141_P F").returns(float.class);
        /**
         * EntityRenderer.setupViewBobbing: the sideways sway factor (0.5) and the height of the bob ({@code Math.abs} of the first translation). Place: the
         * same constant and the first {@code Math.abs} of 1.21's {@code bobView}. Values: the value, the player, partial tick.
         */
        public static final Site VIEW_BOB_AMOUNT = site("view bob amount", new Class<?>[] {float.class, PLAYER, float.class},
                ER + "func_78475_f(F)V#after:ldc 0.5",
                "=" + ER + "func_78475_f(F)V#after:invokestatic java/lang/Math.abs(F)F").returns(float.class);
        /**
         * EntityRenderer.orientCamera, last thing (or right after its call in setupCameraTransform): hooks rotate the view (GL calls). Values: partial tick,
         * the renderer.
         */
        public static final Site CAMERA_END = site("camera orientation (end)",
                new Class<?>[] {float.class, legacyconnector.v1_7_10.net.minecraft.client.renderer.EntityRenderer.class}, ER + "func_78467_g(F)V#tail",
                ER + "func_78479_a(FI)V#after:invokespecial net/minecraft/client/renderer/EntityRenderer.func_78467_g(F)V");

        /** {@link #VIEW_BOB_DISTANCE} and {@link #VIEW_BOB_AMOUNT}. */
        public static float viewBob(Site site, net.minecraft.world.entity.player.Player player, float value, float partialTick) {
            if (!site.active() || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer view)) return value;
            return ((Number) site.modify(0, value, view, partialTick)).floatValue();
        }
        /** PlayerControllerMP.getBlockReachDistance, last thing. Values: distance, the controller (always null here). */
        public static final Site BLOCK_REACH = site("block reach distance",
                new Class<?>[] {float.class, legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP.class},
                "net/minecraft/client/multiplayer/PlayerControllerMP.func_78757_d()F#tail").returns(float.class);

        /** EntityRenderer.renderHand, last thing. Values: partial tick, render pass. */
        public static final Site HAND_RENDERED = site("hand rendered", new Class<?>[] {float.class, int.class}, ER + "func_78476_b(FI)V#tail");
        /** EffectRenderer.renderParticles, first thing (world space, before the particles). Value: partial tick. */
        public static final Site BEFORE_PARTICLES = site("before the particles", new Class<?>[] {float.class},
                "net/minecraft/client/particle/EffectRenderer.func_78874_a(Lnet/minecraft/entity/Entity;F)V#head");
        /** ItemRenderer.renderOverlays: hooks draw their own liquid overlay first. Value: partial tick. */
        public static final Site SCREEN_OVERLAYS = site("screen overlays (start)", new Class<?>[] {float.class},
                "net/minecraft/client/renderer/ItemRenderer.func_78447_b(F)V#after:sipush 3008");

        private static final String RLE = "net/minecraft/client/renderer/entity/RendererLivingEntity.func_76986_a(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V";
        /** RendererLivingEntity.doRender: the limb swing (distance walked) the model is posed with. Values: swing, entity. */
        public static final Site LIMB_SWING_RENDER = site("rendered limb swing", new Class<?>[] {float.class, LIVING}, RLE + "#after:fsub").returns(float.class);
        /** RendererLivingEntity.doRender: the limb swing amount (speed) the model is posed with. Values: amount, entity. */
        public static final Site LIMB_AMOUNT_RENDER = site("rendered limb swing amount", new Class<?>[] {float.class, LIVING}, RLE + "#after:fadd").returns(float.class);
        /** RenderPlayer.rotateCorpse, last thing: legacy GL rotations of the player model. Values: player, partial tick. */
        public static final Site ROTATE_CORPSE = site("player model rotations", new Class<?>[] {PLAYER, float.class},
                "net/minecraft/client/renderer/entity/RenderPlayer.func_77043_a(Lnet/minecraft/client/entity/AbstractClientPlayer;FFF)V#tail");

        /**
         * RenderPlayer.renderLivingAt: the translation to the player (and, for a mod's giant or small characters, the scale of the model) that replaced the
         * call of {@code RenderPlayer.renderPlayerAt}. 1.7.10 drew relative to the camera, here the pose is already at the player: the hook is given zeros.
         * Values: the render (null here), the player, x, y, z.
         * The replaced call is all that method does, so the loader counts it as swapped in place on the shim's RenderPlayer; the modern player renderer never
         * calls that method, so this place takes the hook under its swapped key as well.
         */
        private static final String PLAYER_TRANSLATION_KEY = "net/minecraft/client/renderer/entity/RenderPlayer.func_77039_a(Lnet/minecraft/entity/EntityLivingBase;DDD)V"
                + "#replace:func_77039_a(Lnet/minecraft/client/entity/AbstractClientPlayer;DDD)V";
        public static final Site PLAYER_TRANSLATION = site("player render translation",
                new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.class,
                        legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer.class, double.class, double.class, double.class},
                PLAYER_TRANSLATION_KEY, SWAPPED + PLAYER_TRANSLATION_KEY);

        /**
         * RenderPlayer.renderFirstPersonArm, first thing: a hook that answers true has drawn the arm itself and the game's own is left out (Legends swaps in its
         * own arm renderer). Values: the player renderer, the player.
         */
        public static final Site FIRST_PERSON_ARM = site("first person arm", new Class<?>[] {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.class, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class},
                "net/minecraft/client/renderer/entity/RenderPlayer.func_82441_a(Lnet/minecraft/entity/player/EntityPlayer;)V#head-cancel").ofModel();
        /**
         * RenderPlayer.renderFirstPersonArm, first thing, the other way round: a hook that answers false leaves the game's own arm out, the method goes
         * on after it (Fisk's Superheroes draws a suit's arm there). Values: the player renderer, the player.
         */
        public static final Site FIRST_PERSON_ARM_DRAWS = site("first person arm (whether the game draws it)", new Class<?>[] {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.class, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class},
                "net/minecraft/client/renderer/entity/RenderPlayer.func_82441_a(Lnet/minecraft/entity/player/EntityPlayer;)V#head").returns(boolean.class).ofModel();
        /** RenderPlayer.renderFirstPersonArm, last thing (after the arm is drawn). Values: the player renderer, the player. */
        public static final Site FIRST_PERSON_ARM_END = site("first person arm (end)", new Class<?>[] {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.class, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class},
                "net/minecraft/client/renderer/entity/RenderPlayer.func_82441_a(Lnet/minecraft/entity/player/EntityPlayer;)V#tail").ofModel();
        /**
         * RenderPlayer.renderFirstPersonArm, first thing, for hooks that answer nothing (a mod binds its own model parts to the renderer's main model there;
         * the arm is then drawn through those parts, see {@code CoremodClientSites}). Values: the player renderer, the player.
         */
        public static final Site FIRST_PERSON_ARM_START = site("first person arm (start)", new Class<?>[] {
                legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.class, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class},
                "net/minecraft/client/renderer/entity/RenderPlayer.func_82441_a(Lnet/minecraft/entity/player/EntityPlayer;)V#head").returns(void.class).ofModel();

        private static final Class<?> LIVING_RENDERER = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RendererLivingEntity.class;
        private static final Class<?> PLAYER_RENDERER = legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer.class;
        private static final String RP = "net/minecraft/client/renderer/entity/RenderPlayer.";
        private static final Class<?>[] COLOR3 = {float.class, float.class, float.class};
        private static final Class<?>[] COLOR4 = {float.class, float.class, float.class, float.class};

        /**
         * RendererLivingEntity.doRender, first thing: the shim's method, which draws the living entities and players the legacy renderers draw. Values: the
         * renderer, the entity, x, y, z, yaw, partial tick.
         */
        public static final Site LIVING_RENDER_START = site("living entity render (start)", new Class<?>[] {LIVING_RENDERER, LIVING, double.class, double.class,
                double.class, float.class, float.class}, RLE + "#head");
        /**
         * RendererLivingEntity.doRender's render pass model calls, in 1.7.10's order: the pass, its second layer (the overlay of dyed armour), the
         * enchantment glint. A hook stands in for the call (it draws the model itself). Values: the model, the entity, the six render arguments, the
         * renderer, which call it is (0, 1, 2). The calls 4 to 7 (the model drawn again with the hurt and the colour tint) have no place: the modern
         * overlay texture tints in the one draw.
         */
        public static final Site[] PASS_MODEL_RENDER = occurrences("render pass model draw", new Class<?>[] {
                legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase.class, ENTITY, float.class, float.class, float.class, float.class, float.class,
                float.class, LIVING_RENDERER, int.class}, RLE + "#replace:func_78088_a(Lnet/minecraft/entity/Entity;FFFFFF)V", 3);
        /**
         * RendererLivingEntity.doRender's colour calls of the enchantment glint, in 1.7.10's order (before the glint, each glint layer, after it). A hook
         * stands in for the call (a coremod that tracks the colour sets it itself). Values: red, green, blue, alpha. The calls 4 to 7 (the hurt and the colour
         * tint) have no place, as above.
         */
        public static final Site[] LIVING_COLOR = occurrences("living entity render colour", COLOR4, RLE + "#replace:glColor4f(FFFF)V", 3);
        /** RenderPlayer.doRender's colour reset before the player is drawn. Values: red, green, blue. */
        public static final Site PLAYER_COLOR = site("player render colour", COLOR3,
                RP + "func_76986_a(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDFF)V#replace:glColor3f(FFF)V");
        /** RenderPlayer.shouldRenderPass's colours: dyed armour's colour, then plain armour's white. Values: red, green, blue. */
        public static final Site[] ARMOR_COLOR = occurrences("armour pass colour", COLOR3,
                RP + "func_77032_a(Lnet/minecraft/client/entity/AbstractClientPlayer;IF)I#replace:glColor3f(FFF)V", 2);
        /** RenderPlayer.func_82408_c's colour (the overlay layer of dyed armour). Values: red, green, blue. */
        public static final Site ARMOR_OVERLAY_COLOR = site("armour overlay colour", COLOR3,
                RP + "func_82408_c(Lnet/minecraft/client/entity/AbstractClientPlayer;IF)V#replace:glColor3f(FFF)V");
        /**
         * RenderPlayer.renderEquippedItems' colour reset before the specials. Values: red, green, blue. (Its two colour calls of the held item have no place:
         * the modern item renderer that draws it tints each layer itself.)
         */
        public static final Site SPECIALS_COLOR = site("player specials colour", COLOR3,
                RP + "func_77029_c(Lnet/minecraft/client/entity/AbstractClientPlayer;F)V#replace:glColor3f(FFF)V");
        /** RenderPlayer.renderFirstPersonArm's colour reset. Values: red, green, blue. */
        public static final Site ARM_COLOR = site("first person arm colour", COLOR3,
                RP + "func_82441_a(Lnet/minecraft/entity/player/EntityPlayer;)V#replace:glColor3f(FFF)V");
        /**
         * RenderPlayer.renderEquippedItems' read of {@code Specials.Pre.renderCape}: the hook's answer is whether the cape is drawn. Values: the flag, the
         * renderer, the player, partial tick.
         */
        public static final Site CAPE_FLAG = site("whether the cape is drawn", new Class<?>[] {boolean.class, PLAYER_RENDERER,
                legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer.class, float.class},
                RP + "func_77029_c(Lnet/minecraft/client/entity/AbstractClientPlayer;F)V#after:getfield net/minecraftforge/client/event/RenderPlayerEvent$Specials$Pre.renderCape Z")
                .returns(boolean.class);

        /**
         * RenderPlayer.renderModel, an override a transformer adds to the player renderer (1.7.10's RenderPlayer inherited it): a hook that answers true
         * has drawn the model itself (a player-model mod draws invisible players see-through for those allowed to see them). Place: the shim's
         * {@code RenderPlayer.renderModel}, first thing. Values: the renderer, the entity, the six render arguments.
         */
        public static final Site PLAYER_MODEL_RENDER = site("player model render", new Class<?>[] {PLAYER_RENDERER, LIVING, float.class, float.class,
                float.class, float.class, float.class, float.class},
                RP + "func_77036_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V#head-cancel",
                // the loader lists an added override's hook at the head (CoremodHookDiscovery.inherited)
                RP + "func_77036_a(Lnet/minecraft/entity/EntityLivingBase;FFFFFF)V#head").returns(boolean.class);

        private static final String SKULL = "net/minecraft/client/renderer/tileentity/TileEntitySkullRenderer.func_152674_a(FFFIFILcom/mojang/authlib/GameProfile;)V";
        private static final Class<?>[] SKULL_VALUES = {legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase.class, com.mojang.authlib.GameProfile.class,
                float.class, float.class, float.class, int.class, float.class, int.class};
        /** TileEntitySkullRenderer.func_152674_a, right before the head model is drawn. Values: the model, the profile, x, y, z, face, rotation, type. */
        public static final Site SKULL_MODEL = site("skull model (before it is drawn)", SKULL_VALUES, SKULL + "#after:aload 8");
        /** TileEntitySkullRenderer.func_152674_a, last thing. Values as {@link #SKULL_MODEL}. */
        public static final Site SKULL_END = site("skull drawn", SKULL_VALUES, SKULL + "#tail");

        /** One place per occurrence of a call in a method: the first key without a number, the others {@code @2}, {@code @3}... */
        private static Site[] occurrences(String label, Class<?>[] offered, String key, int count) {
            Site[] out = new Site[count];
            for (int i = 0; i < count; i++) out[i] = site(label + " (" + (i + 1) + ")", offered, i == 0 ? key : key + "@" + (i + 1));
            return out;
        }

        /** A colour call of a legacy renderer: through the hooks that stand in for it, or GL's own. */
        public static void color3(Site site, float r, float g, float b) {
            if (site.active() && site.stands(r, g, b)) return;
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor3f(r, g, b);
        }

        /** {@link #color3} with alpha. */
        public static void color4(Site site, float r, float g, float b, float a) {
            if (site.active() && site.stands(r, g, b, a)) return;
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(r, g, b, a);
        }

        /**
         * RenderPlayer.doRender: how far a sneaking player is drawn lower (0.125; a size mod scales it). Place: 1.21's crouch offset of the player renderer
         * (2/16 times the player's scale), scaled by the hook's answer over 0.125. Values: the player, the offset.
         */
        public static final Site SNEAK_RENDER_OFFSET = site("sneaking player render offset", new Class<?>[] {PLAYER, double.class},
                "net/minecraft/client/renderer/entity/RenderPlayer.func_76986_a(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDFF)V#const:0.125")
                .returns(double.class);

        /**
         * RenderBiped.doRender: how far a sneaking biped mob is drawn lower (0.125; a size mod scales it). Place: the shim's RenderBiped.doRender, which
         * draws legacy biped mobs as 1.7.10 did. Values: the entity, the offset.
         */
        public static final Site BIPED_SNEAK_OFFSET = site("sneaking biped render offset", new Class<?>[] {LIVING, double.class},
                "net/minecraft/client/renderer/entity/RenderBiped.func_76986_a(Lnet/minecraft/entity/EntityLiving;DDDFF)V#const:0.125")
                .returns(double.class);

        /** {@link #BIPED_SNEAK_OFFSET}: how far a sneaking legacy biped mob is drawn lower (0.125 without a hook). */
        public static double bipedSneakOffset(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
            if (!BIPED_SNEAK_OFFSET.active()) return 0.125;
            return BIPED_SNEAK_OFFSET.modify(1, entity, 0.125) instanceof Number n && Double.isFinite(n.doubleValue()) ? n.doubleValue() : 0.125;
        }

        /** {@link #SNEAK_RENDER_OFFSET}: the factor for the modern crouch offset (1 without a hook). */
        public static double sneakRenderFactor(net.minecraft.world.entity.player.Player player) {
            if (!SNEAK_RENDER_OFFSET.active() || !(EntityBridge.wrap(player) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer view)) return 1.0;
            return ((Number) SNEAK_RENDER_OFFSET.modify(1, view, 0.125)).doubleValue() / 0.125;
        }

        private static final String GUI_ENTITY = "net/minecraft/client/gui/inventory/GuiInventory.func_147046_a(IIIFFLnet/minecraft/entity/EntityLivingBase;)V";
        /**
         * GuiInventory.drawEntityOnScreen: the size the entity is drawn at (each argument of its glScalef; a size mod keeps a giant in the box). Place:
         * the scale 1.21's {@code renderEntityInInventoryFollowsAngle} starts from (before it divides by the entity's own scale). Values: the scale, the
         * entity.
         */
        public static final Site INVENTORY_ENTITY_SCALE = site("inventory entity scale", new Class<?>[] {int.class, LIVING},
                GUI_ENTITY + "#before:iload 2", GUI_ENTITY + "#before:invokestatic org/lwjgl/opengl/GL11.glScalef(FFF)V").returns(float.class);
        /** GuiInventory.drawEntityOnScreen: the x the entity is drawn at. Values: x, y (the feet), the entity. */
        public static final Site INVENTORY_ENTITY_X = site("inventory entity x", new Class<?>[] {int.class, int.class, LIVING},
                GUI_ENTITY + "#before:ldc 50.0").returns(float.class);
        /**
         * GuiInventory.drawEntityOnScreen, right after the scale: how far a hook moves the model (glTranslatef(0, answer, 0); Fisk's Superheroes answers
         * yOffset - 1.62, 0 for the local player). 1.7.10 then moved it by the entity's yOffset (eye-level posY), which 1.21's feet-level origin needs
         * no more, so the whole answer is added to the post-scale model translation. Values: x, y (the feet), the entity.
         */
        public static final Site INVENTORY_ENTITY_LIFT = site("inventory entity lift", new Class<?>[] {int.class, int.class, LIVING},
                GUI_ENTITY + "#after:invokestatic org/lwjgl/opengl/GL11.glScalef(FFF)V").returns(float.class);

        /** {@link #INVENTORY_ENTITY_LIFT}: the model lift a hook answers (0 without one). */
        public static float inventoryLift(net.minecraft.world.entity.LivingEntity entity, float x, float feetY) {
            if (!INVENTORY_ENTITY_LIFT.active() || !(EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase view)) return 0.0F;
            return INVENTORY_ENTITY_LIFT.replace(0.0F, Math.round(x), Math.round(feetY), view) instanceof Number n && Float.isFinite(n.floatValue()) ? n.floatValue() : 0.0F;
        }

        /** {@link #INVENTORY_ENTITY_SCALE}. */
        public static float inventoryScale(net.minecraft.world.entity.LivingEntity entity, int scale) {
            if (!INVENTORY_ENTITY_SCALE.active() || !(EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase view)) return scale;
            return ((Number) INVENTORY_ENTITY_SCALE.modify(0, scale, view)).floatValue();
        }

        /** {@link #INVENTORY_ENTITY_X}. */
        public static float inventoryX(net.minecraft.world.entity.LivingEntity entity, float x, float feetY) {
            if (!INVENTORY_ENTITY_X.active() || !(EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase view)) return x;
            return ((Number) INVENTORY_ENTITY_X.modify(0, Math.round(x), Math.round(feetY), view)).floatValue();
        }

        /** {@link #LIMB_SWING_RENDER} and {@link #LIMB_AMOUNT_RENDER}. */
        public static float limb(Site site, net.minecraft.world.entity.LivingEntity entity, float value) {
            return site.active() ? ((Number) site.modify(0, value, EntityBridge.wrap(entity))).floatValue() : value;
        }

        /** {@link #MOUSE_OVERRIDE}. */
        public static boolean mouseOverride() {
            return MOUSE_OVERRIDE.active() && MOUSE_OVERRIDE.cancels();
        }

        /** {@link #BLOCK_REACH}. */
        public static double blockReach(double reach) {
            return BLOCK_REACH.active() ? ((Number) BLOCK_REACH.modify(0, (float) reach, null)).doubleValue() : reach;
        }

        private static final ThreadLocal<Boolean> IN_COLOR = new ThreadLocal<>();

        /** {@link #SKY_COLOR_HOOK} and {@link #FOG_COLOR_HOOK}: the colour a hook gives, or null. */
        public static net.minecraft.world.phys.Vec3 colorHook(Site site, net.minecraft.world.level.Level level) {
            if (!site.active() || IN_COLOR.get() != null) return null;
            IN_COLOR.set(Boolean.TRUE); // the hooks ask the world for the vanilla colour themselves
            try {
                return site.replace(null, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level)) instanceof legacyconnector.v1_7_10.net.minecraft.util.Vec3 v
                        ? new net.minecraft.world.phys.Vec3(v.xCoord, v.yCoord, v.zCoord) : null;
            } finally {
                IN_COLOR.remove();
            }
        }

        private Client() {}
    }

    // ---- what the modern places call (mixins): the values as legacy views

    /** {@link #TRAVEL}: whether a hook took the movement step over (the travel vector is strafe, up, forward). */
    public static boolean travel(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.phys.Vec3 travel) {
        return TRAVEL.active() && TRAVEL.cancels(EntityBridge.wrap(entity), (float) travel.x, (float) travel.z);
    }

    /** {@link #GRAVITY}. Boats and experience orbs fell by constants of their own in 1.7.10, which none of the place's methods holds. */
    public static double gravity(net.minecraft.world.entity.Entity entity, double gravity) {
        if (gravity == 0.0 || !GRAVITY.active()) return gravity;
        if (entity instanceof net.minecraft.world.entity.ExperienceOrb || entity instanceof net.minecraft.world.entity.vehicle.Boat) return gravity;
        return ((Number) GRAVITY.modify(0, gravity, EntityBridge.wrap(entity))).doubleValue();
    }

    /**
     * The gravity of an entity whose 1.7.10 {@code onUpdate} is the shim's own (a mod's throwable, arrow, falling block, minecart or TNT): the modern game
     * never asks such an entity for its gravity, so the constant in the shim's method comes here. {@link #GRAVITY} and {@link #GRAVITY_ARROW}.
     */
    public static double ownGravity(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, double gravity) {
        if (gravity == 0.0) return gravity;
        if (GRAVITY.active()) gravity = ((Number) GRAVITY.modify(0, gravity, entity)).doubleValue();
        if (GRAVITY_ARROW.active() && entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow) gravity = scaleGravity(GRAVITY_ARROW, 0.05, gravity, entity);
        return gravity;
    }

    /** {@link #TICK_MILLIS}: the nanoseconds of a server tick, by the hooks' answers for the 50 ms the old loop had there. */
    public static long tickNanos(long nanos) {
        if (!TICK_MILLIS.active()) return nanos;
        long millis = ((Number) TICK_MILLIS.modify(0, 50L)).longValue();
        return millis <= 0L || millis == 50L ? nanos : nanos / 50L * millis;
    }

    /** {@link #HEAL_RATE}. */
    public static int healRate(net.minecraft.world.entity.player.Player player, int ticks) {
        if (player.level().isClientSide || !HEAL_RATE.active()) return ticks;
        return ((Number) HEAL_RATE.modify(1, EntityBridge.wrap(player), ticks)).intValue();
    }

    /** {@link #WEATHER}: whether a hook skips this weather step. */
    public static boolean skipsWeather(net.minecraft.world.level.Level level) {
        return WEATHER.active() && WEATHER.cancels(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level));
    }

    /** {@link #SWING_TICKS}. */
    public static int swingTicks(net.minecraft.world.entity.LivingEntity entity, int ticks) {
        if (!SWING_TICKS.active()) return ticks;
        return ((Number) SWING_TICKS.modify(0, ticks, EntityBridge.wrap(entity))).intValue();
    }

    /** {@link #SPRINT_PARTICLES}. */
    public static boolean sprintParticles(net.minecraft.world.entity.Entity entity, boolean sprinting) {
        if (!SPRINT_PARTICLES.active()) return sprinting;
        return Boolean.TRUE.equals(SPRINT_PARTICLES.modify(0, sprinting, EntityBridge.wrap(entity)));
    }

    /** {@link #PLAYER_ATTACK}: the hook's answer, or null when there is none (the game then damages the target itself). */
    public static Boolean playerAttack(net.minecraft.world.entity.player.Player attacker, net.minecraft.world.entity.Entity target,
            net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!PLAYER_ATTACK.active()) return null;
        return PLAYER_ATTACK.replace(null, EntityBridge.wrap(target), EventBridge1710.legacySource(source), amount, EntityBridge.wrap(attacker)) instanceof Boolean b ? b : null;
    }

    /** {@link #MOB_ATTACK}: the hook's answer, or null when there is none (the game then damages the target itself). */
    public static Boolean mobAttack(net.minecraft.world.entity.Mob attacker, net.minecraft.world.entity.Entity target,
            net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!MOB_ATTACK.active()) return null;
        return MOB_ATTACK.replace(null, EntityBridge.wrap(target), EventBridge1710.legacySource(source), amount, EntityBridge.wrap(attacker)) instanceof Boolean b ? b : null;
    }

    /** {@link #GRAVITY_LIVING}, {@link #GRAVITY_ITEM}, {@link #GRAVITY_ARROW}. */
    public static double gravityConstant(net.minecraft.world.entity.Entity entity, double gravity) {
        if (gravity == 0.0) return gravity;
        Site site = entity instanceof net.minecraft.world.entity.LivingEntity ? GRAVITY_LIVING
                : entity instanceof net.minecraft.world.entity.item.ItemEntity ? GRAVITY_ITEM
                : entity instanceof net.minecraft.world.entity.projectile.AbstractArrow ? GRAVITY_ARROW : null;
        if (site == null || !site.active()) return gravity;
        double constant = site == GRAVITY_LIVING ? 0.08 : site == GRAVITY_ITEM ? 0.03999999910593033 : 0.05;
        return scaleGravity(site, constant, gravity, EntityBridge.wrap(entity));
    }

    /** The modern gravity scaled by each hook's answer over the constant it stands in for (shared with the other legacy versions' sites). */
    public static double scaleGravity(Site site, double constant, double gravity, Object... values) {
        for (Bound b : site.bound()) {
            if (!b.combiner && site.call(b, values) instanceof Number n) gravity *= n.doubleValue() / constant;
        }
        return gravity;
    }

    /** Whether one of the gravity constant sites has a hook (known from the start). */
    public static boolean gravityConstantListed() {
        return GRAVITY_LIVING.listed() || GRAVITY_ITEM.listed() || GRAVITY_ARROW.listed();
    }

    /** {@link #NEIGHBOR_POWERED}. */
    public static boolean neighborPowered(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, boolean powered) {
        if (!NEIGHBOR_POWERED.active()) return powered;
        return Boolean.TRUE.equals(NEIGHBOR_POWERED.modify(0, powered, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ()));
    }

    /** {@link #POWER_LEVEL}. */
    public static int powerLevel(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction side, int power) {
        if (!POWER_LEVEL.active()) return power;
        legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        return ((Number) POWER_LEVEL.modify(0, power, world, world.getBlock(pos.getX(), pos.getY(), pos.getZ()), pos.getX(), pos.getY(), pos.getZ(), side.get3DDataValue()))
                .intValue();
    }

    /** {@link #TRACKING_RANGE}: the range in blocks. */
    public static int trackingRange(net.minecraft.world.entity.Entity entity, int range) {
        if (!TRACKING_RANGE.active()) return range;
        return ((Number) TRACKING_RANGE.modify(0, range, EntityBridge.wrap(entity), 3)).intValue();
    }

    /** {@link #STEP_DISTANCE}: Entity.nextStep returns (int) distance + 1; the hook replaces that 1. */
    public static float stepDistance(net.minecraft.world.entity.Entity entity, float next) {
        if (!STEP_DISTANCE.active()) return next;
        return next - 1.0F + ((Number) STEP_DISTANCE.modify(1, EntityBridge.wrap(entity), 1)).floatValue();
    }

    public static void itemTick(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.Entity entity, int slot, boolean held) {
        if (ITEM_TICK.active()) ITEM_TICK.fire(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack), EntityBridge.wrap(entity), slot, held);
    }

    public static void itemUsed(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.context.UseOnContext context) {
        if (context.getPlayer() == null || !ITEM_USED.active()) return;
        net.minecraft.core.BlockPos pos = context.getClickedPos();
        net.minecraft.world.phys.Vec3 hit = context.getClickLocation();
        ITEM_USED.fire(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack), EntityBridge.wrap(context.getPlayer()),
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(context.getLevel()), pos.getX(), pos.getY(), pos.getZ(),
                context.getClickedFace().get3DDataValue(), (float) (hit.x - pos.getX()), (float) (hit.y - pos.getY()), (float) (hit.z - pos.getZ()));
    }

    public static void sprintStarted(net.minecraft.world.entity.player.Player player) {
        if (SPRINT_STARTED.active()) SPRINT_STARTED.fire(EntityBridge.wrap(player));
    }

    public static int anvilMaxCost(int cost) {
        return ANVIL_MAX_COST.active() ? ((Number) ANVIL_MAX_COST.modify(0, cost)).intValue() : cost;
    }

    public static boolean aiTasks(net.minecraft.world.entity.Mob mob) {
        return AI_TASKS.active() && AI_TASKS.cancels(EntityBridge.wrap(mob));
    }

    public static int enchantability(net.minecraft.world.item.ItemStack stack, int value) {
        if (!ENCHANTABILITY.active()) return value;
        return ((Number) ENCHANTABILITY.modify(1, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack), value)).intValue();
    }

    /** {@link #EXPLOSION_KNOCKBACK}: the factor after the hook (the game's own protection is applied to it afterwards, as the shim's reduction is the identity). */
    public static double explosionKnockback(net.minecraft.world.entity.LivingEntity entity, double factor) {
        if (!EXPLOSION_KNOCKBACK.active()) return factor;
        return ((Number) EXPLOSION_KNOCKBACK.modify(1, EntityBridge.wrap(entity), factor)).doubleValue();
    }

    /** {@link #BLOCK_COLLISION_EXTRA}. */
    public static boolean blockCollisionExtra(legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box) {
        return BLOCK_COLLISION_EXTRA.active() && BLOCK_COLLISION_EXTRA.cancels(world, box);
    }

    public static void neighbors(Site site, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (site.active()) site.fire(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
    }

    private static final ThreadLocal<Boolean> IN_RAIN = new ThreadLocal<>();

    /** {@link #RAIN_STRENGTH}. */
    public static float rainStrength(net.minecraft.world.level.Level level, float strength, float partialTick) {
        if (!RAIN_STRENGTH.active() || IN_RAIN.get() != null) return strength;
        IN_RAIN.set(Boolean.TRUE); // a hook that asks the world itself gets the game's answer
        try {
            return RAIN_STRENGTH.replace(strength, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), partialTick) instanceof Number n ? n.floatValue() : strength;
        } finally {
            IN_RAIN.remove();
        }
    }

    /** {@link #BLOCK_EXPLODED}. */
    public static void blockExploded(net.minecraft.world.level.block.Block block, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (!BLOCK_EXPLODED.active()) return;
        BLOCK_EXPLODED.fire(BlockBridge.legacyBlock(block.defaultBlockState()), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
    }

    /** {@link #POTION_PARTICLE_NAME}: the particle the game picked, or the one the hook named instead. */
    public static net.minecraft.core.particles.ParticleOptions potionParticle(net.minecraft.world.entity.LivingEntity entity, net.minecraft.core.particles.ParticleOptions original) {
        scaledOptions = null;
        String name = POTION_PARTICLE_NAME.active() && POTION_PARTICLE_NAME.modify(1, EntityBridge.wrap(entity), "mobSpell") instanceof String s ? s : "mobSpell";
        net.minecraft.core.particles.ParticleOptions chosen = original;
        if (!name.equals("mobSpell") && !name.equals("mobSpellAmbient")) {
            net.minecraft.core.particles.ParticleOptions named = SoundBridge.particle(name, 0.0, 0.0, 0.0);
            if (named != null) chosen = named;
        }
        if (POTION_PARTICLE_SCALE.active() && entity.level().isClientSide() && POTION_PARTICLE_SCALE.modify(0, name) instanceof Number n
                && n.floatValue() != 1.0F && Float.isFinite(n.floatValue()) && n.floatValue() > 0.0F) {
            scaledOptions = chosen;
            scale = n.floatValue();
        }
        return chosen;
    }

    /** The potion particle {@link #potionParticle} just chose on the client, to be scaled when the particle engine makes it (client thread only). */
    static net.minecraft.core.particles.ParticleOptions scaledOptions;
    static float scale;

    /** {@link #BLOCK_PARTICLE}: whether a hook drops a block or dust pillar particle of this state. */
    public static boolean blockParticleDropped(net.minecraft.core.particles.ParticleOptions options) {
        if (!(options instanceof net.minecraft.core.particles.BlockParticleOption block) || !BLOCK_PARTICLE.active()) return false;
        if (block.getType() != net.minecraft.core.particles.ParticleTypes.BLOCK && block.getType() != net.minecraft.core.particles.ParticleTypes.DUST_PILLAR) return false;
        return BLOCK_PARTICLE.vetoes(BlockBridge.legacyBlock(block.getState()));
    }

    /** {@link #ARMOR_VISIBILITY}. */
    public static float armorVisibility(net.minecraft.world.entity.LivingEntity entity, float amount) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player) || !ARMOR_VISIBILITY.active()) return amount;
        return ((Number) ARMOR_VISIBILITY.modify(0, amount, EntityBridge.wrap(entity))).floatValue();
    }

    /** {@link #PLAYER_HURT_SOUND}: the sound the game picked, or the one the hook named instead. */
    public static net.minecraft.sounds.SoundEvent playerHurtSound(net.minecraft.world.entity.player.Player player, net.minecraft.sounds.SoundEvent original) {
        if (!PLAYER_HURT_SOUND.active()) return original;
        if (!(PLAYER_HURT_SOUND.modify(1, EntityBridge.wrap(player), "game.player.hurt") instanceof String name) || name.equals("game.player.hurt")) return original;
        net.minecraft.sounds.SoundEvent named = SoundBridge.soundOrSilence(name);
        return named != null ? named : original;
    }

    /** {@link #LIQUID_ADDED}: whether a hook skips the liquid's own start-up. */
    public static boolean liquidAdded(net.minecraft.world.level.block.Block block, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        return LIQUID_ADDED.active() && LIQUID_ADDED.cancels(BlockBridge.legacyBlock(block.defaultBlockState()), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level),
                pos.getX(), pos.getY(), pos.getZ());
    }

    /** {@link #FIREWORK_LIFT}. */
    public static double fireworkLift(net.minecraft.world.entity.Entity rocket, double lift) {
        if (!FIREWORK_LIFT.active()) return lift;
        return ((Number) FIREWORK_LIFT.modify(0, lift, EntityBridge.wrap(rocket))).doubleValue();
    }

    /** {@link #LIMB_SWING}. */
    public static float limbSwing(net.minecraft.world.entity.LivingEntity entity, float distance) {
        if (!LIMB_SWING.active()) return distance;
        return ((Number) LIMB_SWING.modify(0, distance, EntityBridge.wrap(entity))).floatValue();
    }

    /** {@link #FLYING_TRAVEL_END}. */
    public static void flyingTravelEnd(net.minecraft.world.entity.Mob mob) {
        if (FLYING_TRAVEL_END.active()) FLYING_TRAVEL_END.fire(EntityBridge.wrap(mob));
    }

    // ---- Fisk-style server places (pressure plates, block placement, mob targets, reach)

    /** {@link #PRESSURE_ENTITIES} and {@link #PRESSURE_IGNORED}: the count of entities that press a plate, or null when no hook is listed. */
    public static Integer pressureCount(net.minecraft.world.level.Level level, net.minecraft.world.phys.AABB box, Class<? extends net.minecraft.world.entity.Entity> cls) {
        boolean list = PRESSURE_ENTITIES.active();
        boolean ignore = PRESSURE_IGNORED.active();
        if (!list && !ignore) return null;
        boolean mobs = cls != net.minecraft.world.entity.Entity.class; // PressurePlateBlock: EVERYTHING reads Entity, MOBS reads LivingEntity
        legacyconnector.v1_7_10.net.minecraft.block.BlockPressurePlate.Sensitivity sensitivity = mobs
                ? legacyconnector.v1_7_10.net.minecraft.block.BlockPressurePlate.Sensitivity.mobs
                : legacyconnector.v1_7_10.net.minecraft.block.BlockPressurePlate.Sensitivity.everything;
        if (list && PRESSURE_ENTITIES.replace(null, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), mobs ? LIVING : ENTITY,
                legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of(box)) instanceof List<?> found) {
            int n = 0;
            for (Object o : found) {
                // BlockPressurePlate.func_150065_e asked each entity of the list itself first (bats, a mod's spirits), the hook got that answer
                boolean skip = o instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity e && e.doesEntityNotTriggerPressurePlate();
                if (ignore) skip = Boolean.TRUE.equals(PRESSURE_IGNORED.modify(0, skip, o, sensitivity));
                if (!skip) n++;
            }
            return n;
        }
        int n = 0;
        for (net.minecraft.world.entity.Entity e : level.getEntitiesOfClass(cls, box)) {
            boolean skip = e.isIgnoringBlockTriggers();
            if (ignore) skip = Boolean.TRUE.equals(PRESSURE_IGNORED.modify(0, skip, EntityBridge.wrap(e), sensitivity));
            if (!skip) n++;
        }
        return n;
    }

    private static final ThreadLocal<Boolean> IN_SET_BLOCK = new ThreadLocal<>();

    /**
     * {@link #SET_BLOCK_REPLACE} and {@link #SET_BLOCK_LIMIT}: the state to place instead (the same one when nothing changes), or null when the height limit
     * a hook set keeps the block from being placed.
     */
    public static net.minecraft.world.level.block.state.BlockState setBlock(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {
        if (!(SET_BLOCK_REPLACE.active() || SET_BLOCK_LIMIT.active()) || IN_SET_BLOCK.get() != null) return state;
        IN_SET_BLOCK.set(Boolean.TRUE);
        try {
            legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
            legacyconnector.v1_7_10.net.minecraft.block.Block block = BlockBridge.legacyBlock(state);
            int meta = BlockBridge.legacyMeta(state);
            if (SET_BLOCK_LIMIT.active()) {
                int limit = ((Number) SET_BLOCK_LIMIT.modify(0, 256, world, pos.getX(), pos.getY(), pos.getZ(), block, meta, 3)).intValue();
                if (limit != 256 && pos.getY() >= limit) return null;
            }
            if (SET_BLOCK_REPLACE.active()) {
                Object r = SET_BLOCK_REPLACE.modify(4, world, pos.getX(), pos.getY(), pos.getZ(), block, meta, 3);
                if (r instanceof legacyconnector.v1_7_10.net.minecraft.block.Block replacement && replacement != block) return BlockBridge.toModern(replacement, meta);
            }
            return state;
        } finally {
            IN_SET_BLOCK.remove();
        }
    }

    /**
     * {@link #TARGET_CANDIDATES}: whether the hook's candidate list for a box around the target leaves the target out (the mob does not see it). The hook is
     * asked for the entities of that box as {@code world.selectEntitiesWithinAABB} would give them.
     */
    public static boolean targetLeftOut(net.minecraft.world.entity.Mob mob, net.minecraft.world.entity.LivingEntity target) {
        if (!TARGET_CANDIDATES.active()) return false;
        Object found = TARGET_CANDIDATES.replace(null, EntityBridge.wrap(mob), LIVING, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of(target.getBoundingBox()), null);
        return found instanceof List<?> list && !list.contains(EntityBridge.wrap(target));
    }

    private static final Map<net.minecraft.world.entity.player.Player, legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer> HANDLERS =
            new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap(); // identity: a respawned ServerPlayer keeps the old one's id; the handler holds its player

    /** {@link #USE_ENTITY_REACH}: the entity interaction range (blocks) after the hook: what it answers is the square of the whole distance
     *  allowed (1.7.10: 36), not a factor; left alone, the game's own range stays. */
    public static double useEntityReach(net.minecraft.world.entity.player.Player player, double range) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer) || !USE_ENTITY_REACH.active()) return range;
        legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer handler = HANDLERS.computeIfAbsent(player,
                p -> new legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer(
                        (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP) EntityBridge.wrap(p)));
        double squared = ((Number) USE_ENTITY_REACH.modify(1, handler, 36.0)).doubleValue();
        return reach(squared, range);
    }

    /** The range for a hook's squared distance: the game adds one block to the range it asks for. */
    static double reach(double squared, double range) {
        return squared == 36.0 ? range : Math.max(0.0, Math.sqrt(Math.max(0.0, squared)) - 1.0);
    }

    /** {@link #TRACKING_MAX}: the largest tracking range in blocks (the game's own is the player's view distance). */
    public static int trackingMax(net.minecraft.world.entity.Entity entity, int max) {
        if (!TRACKING_MAX.active()) return max;
        int hooked = ((Number) TRACKING_MAX.modify(0, max, EntityBridge.wrap(entity))).intValue();
        return Math.max(hooked, max);
    }

    private static net.minecraft.world.phys.shapes.VoxelShape shapeOf(List<?> boxes, net.minecraft.core.BlockPos pos) {
        org.kylebeep.legacyconnector.core.BoxShapes shape = new org.kylebeep.legacyconnector.core.BoxShapes();
        for (Object o : boxes) if (o instanceof legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box) shape.add(box.mcc$modern(), pos);
        return shape.shape();
    }

    /**
     * {@link #FENCE_BOXES} and {@link #PANE_IGNORED}: the collision shape a hook put in place of the fence's or the pane's, or null (the block's own).
     * Only collisions of entities are asked (the hooks look at the entity).
     */
    public static net.minecraft.world.phys.shapes.VoxelShape crossShape(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter,
            net.minecraft.core.BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        if (!(context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ec) || ec.getEntity() == null
                || !(getter instanceof net.minecraft.world.level.LevelAccessor level)) return null;
        boolean fence = state.getBlock() instanceof net.minecraft.world.level.block.FenceBlock;
        if (fence ? !FENCE_BOXES.active() : !(state.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock && PANE_IGNORED.active())) return null;
        legacyconnector.v1_7_10.net.minecraft.entity.Entity entity = EntityBridge.wrap(ec.getEntity());
        if (!(fence ? FENCE_BOXES : PANE_IGNORED).mayAct(entity)) return null; // the hooks start by leaving this entity alone
        legacyconnector.v1_7_10.net.minecraft.block.Block block = BlockBridge.legacyBlock(state);
        if (!fence) return PANE_IGNORED.cancels(block, entity) ? net.minecraft.world.phys.shapes.Shapes.empty() : null;
        List<Object> boxes = new ArrayList<>();
        legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB mask = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of(new net.minecraft.world.phys.AABB(pos).inflate(3.0));
        return FENCE_BOXES.cancels(block, legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), mask, boxes, entity)
                ? shapeOf(boxes, pos) : null;
    }

    /** {@link #LIQUID_BOXES}: the boxes a hook put into the liquid's collision list for this entity, as a shape, or null (the game's own shape). */
    public static net.minecraft.world.phys.shapes.VoxelShape liquidShape(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter,
            net.minecraft.core.BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        if (!(context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ec) || ec.getEntity() == null
                || !(getter instanceof net.minecraft.world.level.LevelAccessor level) || !LIQUID_BOXES.active()) return null;
        legacyconnector.v1_7_10.net.minecraft.entity.Entity entity = EntityBridge.wrap(ec.getEntity());
        List<Object> boxes = new ArrayList<>();
        legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB mask = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of(new net.minecraft.world.phys.AABB(pos).inflate(3.0));
        LIQUID_BOXES.fire(BlockBridge.legacyBlock(state), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), mask, boxes, entity);
        return boxes.isEmpty() ? null : shapeOf(boxes, pos);
    }

    /** {@link #PLATE_TICK}. */
    public static void plateTick(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (PLATE_TICK.active()) PLATE_TICK.fire(BlockBridge.legacyBlock(state), legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
    }

    /** {@link #STEP_DOWN}: the vertical movement the hook leaves after the collisions. */
    public static double stepDown(net.minecraft.world.entity.Entity entity, double collided, double asked) {
        if (!STEP_DOWN.active()) return collided;
        return ((Number) STEP_DOWN.modify(1, EntityBridge.wrap(entity), collided, asked)).doubleValue();
    }

    /**
     * {@link #NOCLIP_MOVE}: whether a hook moved the entity. In 1.7.10 the replaced call was {@code boundingBox.offset(x, y, z)} inside
     * {@code if (this.noClip)} and {@code Entity.moveEntity} set {@code posX/posY/posZ} from the moved box right after; mirror that when a hook
     * offsets {@code boundingBox} without updating the modern position. Spectators are skipped because 1.7.10 had no spectator mode.
     */
    public static boolean noClipMove(net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.Vec3 move) {
        if (entity.isSpectator() || !NOCLIP_MOVE.active()) return false;
        var legacy = EntityBridge.wrap(entity);
        var box = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$boundingBox(legacy);
        double oldMinX = box.minX, oldMinY = box.minY, oldMinZ = box.minZ;
        double oldMaxX = box.maxX, oldMaxY = box.maxY, oldMaxZ = box.maxZ;
        double oldX = entity.getX(), oldY = entity.getY(), oldZ = entity.getZ();
        if (!legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$movedByHook(legacy, () -> NOCLIP_MOVE.stands(legacy, move.x, move.y, move.z))) return false;
        if (entity.getX() == oldX && entity.getY() == oldY && entity.getZ() == oldZ
                && (box.minX != oldMinX || box.minY != oldMinY || box.minZ != oldMinZ
                        || box.maxX != oldMaxX || box.maxY != oldMaxY || box.maxZ != oldMaxZ)) {
            entity.setPos((box.minX + box.maxX) * 0.5D, box.minY, (box.minZ + box.maxZ) * 0.5D);
            legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$boundingBox(legacy);
        }
        return true;
    }

    /** {@link #CLOSEST_VULNERABLE}: the hook's player (or none) as the only element, or null when no hook answered. */
    public static Object[] closestVulnerable(legacyconnector.v1_7_10.net.minecraft.entity.Entity mob, double x, double y, double z, double distance) {
        if (!CLOSEST_VULNERABLE.active()) return null;
        return CLOSEST_VULNERABLE.answer(mob, x, y, z, distance);
    }

    /**
     * The mobs whose search for a player was {@code World.getClosestVulnerablePlayerToEntity} in 1.7.10. Every other mob picked its target with
     * {@code EntityAINearestAttackableTarget}, which never called it ({@link #TARGET_CANDIDATES} is that one's place), or is newer.
     */
    static boolean searchedTheWorld(net.minecraft.world.entity.Mob mob) {
        return mob instanceof net.minecraft.world.entity.monster.Blaze || mob instanceof net.minecraft.world.entity.monster.EnderMan
                || mob instanceof net.minecraft.world.entity.monster.Ghast || mob instanceof net.minecraft.world.entity.monster.Silverfish
                || mob instanceof net.minecraft.world.entity.monster.Slime || mob instanceof net.minecraft.world.entity.monster.Spider
                || mob instanceof net.minecraft.world.entity.monster.ZombifiedPiglin;
    }

    /**
     * {@link #CLOSEST_VULNERABLE} where a mob of the game looks for a player: the target, or null. A hook that names the player the unchanged lookup names
     * changed nothing, and the game's own choice {@code found} stays. Else its player is the target only if the mob may attack them: 1.7.10 asked that
     * after the lookup too (in sight, looked at by them, angry at them), and the game keeps it in {@code allowed}.
     */
    public static net.minecraft.world.entity.player.Player closestVulnerable(net.minecraft.world.entity.Mob mob, double distance,
            net.minecraft.world.entity.player.Player found, java.util.function.Predicate<net.minecraft.world.entity.LivingEntity> allowed) {
        if (!CLOSEST_VULNERABLE.active() || !searchedTheWorld(mob)) return found;
        var legacy = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) EntityBridge.wrap(mob);
        Object[] answer = closestVulnerable(legacy, mob.getX(), mob.getY(), mob.getZ(), distance);
        if (answer == null) return found;
        Object unchanged = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(mob.level()).mcc$closestVulnerable(legacy, mob.getX(), mob.getY(), mob.getZ(), distance);
        if (answer[0] == unchanged) return found;
        return answer[0] instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity named && named.mcc$entity instanceof net.minecraft.world.entity.player.Player player
                && allowed.test(player) ? player : null;
    }

    /** {@link #ARROW_TARGET}: the hook's answer (true when there is none). */
    public static boolean isArrowTarget(net.minecraft.world.entity.Entity entity) {
        return !ARROW_TARGET.active() || !Boolean.FALSE.equals(ARROW_TARGET.replace(Boolean.TRUE, EntityBridge.wrap(entity)));
    }

    /** {@link #FURNACE_TAKEN_OVER}. */
    public static boolean furnaceTakenOver(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (!FURNACE_TAKEN_OVER.active()) return false;
        if (!(TileEntityBridge.legacyAt(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace furnace)) return false;
        return FURNACE_TAKEN_OVER.cancels(furnace);
    }

    /**
     * {@link #BRIGHTNESS_Y}: the point the light of a rendered entity is read at. The modern game reads it at the eye; 1.7.10 read the block at
     * {@code posY - yOffset + height * 0.66}, which a hook then changed (a phasing or scaled entity). The game's own point is kept unless the hook
     * answers another block height than 1.7.10's own formula would.
     */
    public static net.minecraft.world.phys.Vec3 lightProbe(net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.Vec3 probe) {
        if (!BRIGHTNESS_Y.active()) return probe;
        if (!(BRIGHTNESS_Y.replace(null, EntityBridge.wrap(entity)) instanceof Number answer)) return probe;
        int y = answer.intValue();
        if (y == net.minecraft.util.Mth.floor(entity.getY() + entity.getBbHeight() * 0.66D)) return probe;
        return new net.minecraft.world.phys.Vec3(probe.x, y + 0.5D, probe.z);
    }

    /** {@link #SLOW_FALL}: whether a hook takes this entity out of the slow fall in chunks that are not loaded yet. */
    public static boolean noSlowFall() {
        if (!SLOW_FALL.active()) return false;
        Object[] answer = SLOW_FALL.answer();
        return answer != null && Boolean.FALSE.equals(answer[0]);
    }

    private static final ThreadLocal<Boolean> IN_COLLISION_HOOK = new ThreadLocal<>();

    /** Set while an entity's movement collects its collisions ({@code Entity.collide}): the only queries {@link #COLLISION_BOXES} answers. */
    private static final ThreadLocal<Boolean> IN_MOVEMENT = new ThreadLocal<>();

    /**
     * {@code Entity.collide} starts ({@code true}) or ends: 1.7.10 asked {@code getCollidingBoundingBoxes} almost only from {@code Entity.moveEntity}. The
     * modern game asks for block collisions from many more places (an item's free-space check every tick, every node a mob's pathfinder considers,
     * spawn and teleport checks), where 1.7.10 read blocks directly ({@code pushOutOfBlocks}, the path finder's block checks). A hook that took the
     * method over (block loops, an entity search per call) then ran several times per entity and tick, and a few hundred items or mobs stalled the
     * server for seconds. The hook answers the movement queries; the others keep the game's own answer, as they kept vanilla's in 1.7.10.
     */
    /** Whether an entity's movement is collecting its collisions on this thread ({@link #movement}). */
    static boolean inMovement() {
        return IN_MOVEMENT.get() != null;
    }

    public static void movement(boolean start) {
        if (!COLLISION_BOXES.listed() && !CoremodSitesCollision.EXTRA_BOXES.listed()) return;
        if (start) IN_MOVEMENT.set(Boolean.TRUE);
        else IN_MOVEMENT.remove();
    }

    /**
     * {@link #COLLISION_BOXES}: the shapes a hook answers for the block collisions of a region, or null when no hook answers (the game's own apply). A
     * hook that asks the world for the collisions itself gets the game's answer.
     */
    public static java.util.List<net.minecraft.world.phys.shapes.VoxelShape> collisionShapes(net.minecraft.world.level.Level level,
            net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.AABB region) {
        // 1.7.10's getCollidingBoundingBoxes always had an entity (entity-less block queries, a spawn position check, went through
        // func_147461_a, which the hooks never replaced): a query without one keeps the game's answer
        if (entity == null || !COLLISION_BOXES.active() || IN_MOVEMENT.get() == null || IN_COLLISION_HOOK.get() != null) return null;
        IN_COLLISION_HOOK.set(Boolean.TRUE);
        try {
            Object[] answer = COLLISION_BOXES.answer(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), EntityBridge.wrap(entity),
                    legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of(region));
            if (answer == null || !(answer[0] instanceof List<?> boxes)) return null;
            List<net.minecraft.world.phys.shapes.VoxelShape> out = new ArrayList<>(boxes.size());
            for (Object box : boxes) {
                // 1.7.10 lists could hold boxes that enclose nothing; the modern callers take every shape's bounds, which an empty shape has none of
                if (box instanceof legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB b) {
                    var shape = org.kylebeep.legacyconnector.core.FlatBoxes.collision(b.mcc$modern());
                    if (!shape.isEmpty()) out.add(shape);
                }
            }
            return out;
        } finally {
            IN_COLLISION_HOOK.remove();
        }
    }

    private CoremodSites() {}

    static boolean booleanOperation(String op, boolean current, boolean result) {
        return switch (op) {
            case "iand" -> current & result;
            case "ior" -> current | result;
            case "ixor" -> current ^ result;
            default -> result;
        };
    }

    /** One place of 1.7.10's code on the modern game. */
    public static final class Site {
        private final String label;
        private final Class<?>[] offered;
        /** The keys the place asks for. */
        private final String[] keys;
        private final List<Listed> listed = new ArrayList<>();
        /** The hooks of {@link #listed} this place reached only through their earlier key (see {@link CoremodHookIndex}). */
        private final java.util.Set<Listed> viaFallback = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        /** {@code !listed.isEmpty()}, fixed at construction: {@link #listed()} is on the hot paths of the game (collision, movement, block placement). */
        private final boolean any;
        private volatile Bound[] hooks;
        private int failures;

        /** How many hook calls here have failed (each failure falls back to the place's own value). */
        public int failureCount() {
            return failures;
        }

        private int cancelAsked;
        private int cancelAnswered;

        /** How many times {@link #cancels} was asked here, and how many of those a hook answered "cancel" (diagnostics; scenarios read it). */
        public int[] cancelCounts() {
            return new int[] {cancelAsked, cancelAnswered};
        }
        private Class<?> result;
        private boolean besideShim;
        private boolean plain;
        private boolean ofModel;
        private String constant;

        private Site(String label, Class<?>[] offered, String[] keys) {
            this.label = label;
            this.offered = offered;
            this.keys = keys;
            listed.addAll(INDEX.take(keys, viaFallback));
            this.any = !listed.isEmpty();
        }

        /** Only hooks returning this type answer here (a place can be listed by hooks of other shapes, which stand for other changes). */
        public Site returns(Class<?> type) {
            this.result = type;
            return this;
        }

        /** A place where the modern game does what the legacy method did without the shim's method being called: that one runs the hook as well when it is ({@link #taken}). */
        public Site besideShim() {
            this.besideShim = true;
            return this;
        }

        /**
         * Hooks here are never value joiners: a hook of the shape {@code (II)I} (or {@code (FF)F}...) is otherwise taken for the helper that combines a value with
         * another hook's result, which is right where a hook changes a value without receiving it, and wrong where the place offers two numbers.
         */
        public Site plain() {
            this.plain = true;
            return this;
        }

        /** Hooks that pose or draw the player (the biped model, the first person arm): worn armor 1.7.10 did not have reads as a piece it had ({@link ModelHookArmor}). */
        Site ofModel() {
            this.ofModel = true;
            return this;
        }

        /**
         * The constant a hook parameter of an enum type takes when the place offers no value of that type: coremods tell their hook which action it is for by
         * passing a constant of their own enum, chosen by the place they patched (for example "the jump of a sprinting player").
         */
        public Site named(String constantName) {
            this.constant = constantName;
            return this;
        }

        /** Whether the loader listed a hook here (known from the start; the hooks may not be callable yet). */
        public boolean listed() {
            return any;
        }

        /** Whether there is a hook to call: check before building the values. */
        public boolean active() {
            if (listed.isEmpty()) return false;
            Bound[] h = hooks;
            if (h == null) {
                if (!ready()) return false;
                h = resolve();
            }
            return h.length > 0;
        }

        /** Calls every hook; true when one answered true (a head hook that cancels the method). */
        public boolean cancels(Object... values) {
            boolean cancel = false;
            for (Bound b : bound()) {
                if (b.apart()) continue;
                // a coremod that jumps over its return on true (ifne) returns on false
                if (RETURNS_ON_FALSE.equals(b.op) ? Boolean.FALSE.equals(call(b, values)) : Boolean.TRUE.equals(call(b, values))) cancel = true;
            }
            cancelAsked++;
            if (cancel) cancelAnswered++;
            return cancel;
        }

        /** Whether a hook here takes offered value {@code index}: one that is dear to make is made only then. */
        public boolean wants(int index) {
            for (Bound b : bound()) if (CoremodSites.takes(b, index)) return true;
            return false;
        }

        /**
         * For a head hook in a method that answers true or false: what the method returned because of the hook (its own answer, or the constant the transformer
         * returns on it, see {@link #ANSWERS}), or null when the method went on. The first hook that ends the method is the last one asked.
         */
        public Boolean answers(Object... values) {
            return answersOr(said -> null, values);
        }

        /**
         * {@link #answers} for a place that knows what its hooks mean: {@code otherwise} says what the method returned on the answer of a hook the loader lists
         * without that (the answer is used in a way of its own, not to return), or null when it went on.
         */
        public Boolean answersOr(java.util.function.Function<Boolean, Boolean> otherwise, Object... values) {
            for (Bound b : bound()) {
                if (b.apart()) continue;
                Object[] answered = attempt(b, values);
                if (answered == null || !(answered[0] instanceof Boolean said)) continue;
                Boolean ended = b.op.startsWith(ANSWERS) ? returned(b.op, said) : otherwise.apply(said);
                if (ended != null) return ended;
            }
            return null;
        }

        /**
         * For a head hook that answers true or false in a method that returns a number: the number the method returned because of the hook (the constant the
         * transformer returns on it, or the hook's own), or null when the method went on. The first hook that ends the method is the last one asked.
         */
        public Number constant(Object... values) {
            for (Bound b : bound()) {
                if (b.apart()) continue;
                Object[] answered = attempt(b, values);
                if (answered == null || !b.op.startsWith(ANSWERS)) continue;
                String how = b.op.substring(ANSWERS.length());
                if (how.equals("itself")) {
                    if (answered[0] instanceof Number own) return own;
                    continue;
                }
                String ended = answered[0] instanceof Boolean said ? on(b.op, said) : null;
                if (ended != null) return Double.valueOf(ended);
            }
            return null;
        }

        /** The first answer that is something, as the only element of an array, or null when every hook left the matter alone. */
        public Object[] first(Object... values) {
            for (Bound b : bound()) {
                if (b.apart()) continue;
                Object[] answered = attempt(b, values);
                if (answered != null && answered[0] != null) return answered;
            }
            return null;
        }

        /** Calls every hook; true when one answered false (a hook after which the patched method gave up: "may this happen" asked of the mod). */
        public boolean vetoes(Object... values) {
            boolean veto = false;
            for (Bound b : bound()) if (!b.apart() && Boolean.FALSE.equals(call(b, values))) veto = true;
            return veto;
        }

        /** Calls every hook, ignoring results. */
        public void fire(Object... values) {
            for (Bound b : bound()) if (!b.apart()) call(b, values);
        }

        /**
         * Calls the hooks that stand in for a call of the game: true when one of them ran through, so the game's own call is left out. A hook that fails (or
         * is for another subclass) does not count, the game's call then still happens.
         */
        public boolean stands(Object... values) {
            boolean ran = false;
            for (Bound b : bound()) {
                if (b.apart()) continue;
                try {
                    Object[] args = new Object[b.from.length];
                    boolean fits = true;
                    for (int i = 0; i < args.length && fits; i++) {
                        Object v = b.from[i] < 0 ? b.fixed[i] : values[b.from[i]];
                        fits = b.narrowed[i] == null || v == null || b.narrowed[i].isInstance(v);
                        args[i] = v;
                    }
                    if (!fits) continue;
                    run(b, args);
                    ran = true;
                } catch (Throwable t) {
                    if (failures++ < 3) LOG.warn("A coremod hook failed ({}, {})", label, b.name, t);
                }
            }
            return ran;
        }

        /** Passes {@code values[index]} through every hook (each result replaces it) and returns it. */
        public Object modify(int index, Object... values) {
            Bound[] all = bound();
            for (Bound b : all) {
                if (b.combiner) continue;
                if (RESULT.equals(b.op)) {
                    Object[] answered = attempt(b, values);
                    if (answered != null) values[index] = answered[0];
                    continue;
                }
                Object r = call(b, values);
                if (r == null) continue;
                boolean duplicated = b.op.endsWith("_dup");
                String op = RETURNS_ON_FALSE.equals(b.op) || b.op.startsWith(ANSWERS) ? "" : duplicated ? b.op.substring(0, b.op.length() - 4) : b.op;
                boolean useOp = !op.isEmpty() && (duplicated || !takes(b, index));
                Bound combine = takes(b, index) || useOp ? null : combiner(all, b);
                if (useOp && values[index] instanceof Boolean v && r instanceof Boolean n) {
                    values[index] = booleanOperation(op, v, n);
                } else if (useOp && values[index] instanceof Number v && r instanceof Number n) {
                    values[index] = arithmetic(op, v, n);
                } else if (combine != null) {
                    Object joined = call(combine, new Object[] {values[index], r});
                    if (joined != null) values[index] = joined;
                } else {
                    values[index] = r;
                }
            }
            return values[index];
        }

        /**
         * Whether a call with this entity (a legacy view, or null) can do anything: false when every hook here starts by leaving such an entity alone (see
         * {@link CoremodHookGuard}); asked before the other values are built. Only for places whose hooks answer a boolean.
         */
        public boolean mayAct(Object entity) {
            for (Bound b : bound()) {
                if (!b.combiner && (b.guard == null || b.guard.allows(entity))) return true;
            }
            return false;
        }

        /**
         * The result a mixin's handler returned the method with, as the only element of an array (null inside for "nothing"), or null when none did: the
         * method then goes on. The first handler that does ends it, as in the patched method. For places keyed {@code #head-result} and {@code #after:<call>}.
         */
        public Object[] result(Object... values) {
            for (Bound b : bound()) {
                if (b.apart()) continue;
                Object[] answered = attempt(b, values);
                if (answered != null && answered[0] instanceof Object[] set) return set;
            }
            return null;
        }

        /** What a hook answered, as the only element of an array, or null when it failed or is for another subclass. */
        private Object[] attempt(Bound b, Object[] values) {
            try {
                Object[] args = new Object[b.from.length];
                for (int i = 0; i < args.length; i++) {
                    Object v = b.from[i] < 0 ? b.fixed[i] : values[b.from[i]];
                    if (b.narrowed[i] != null && v != null && !b.narrowed[i].isInstance(v)) return null;
                    args[i] = v;
                }
                return new Object[] {run(b, args)};
            } catch (Throwable t) {
                if (failures++ < 3) LOG.warn("A coremod hook failed ({}, {})", label, b.name, t);
                return null;
            }
        }

        /** The answer of the first hook that ran, as the only element of an array (null inside for "nothing"), or null when no hook ran. */
        public Object[] answer(Object... values) {
            for (Bound b : bound()) {
                if (b.apart()) continue;
                try {
                    Object[] args = new Object[b.from.length];
                    boolean fits = true;
                    for (int i = 0; i < args.length && fits; i++) {
                        Object v = b.from[i] < 0 ? b.fixed[i] : values[b.from[i]];
                        fits = b.narrowed[i] == null || v == null || b.narrowed[i].isInstance(v);
                        args[i] = v;
                    }
                    if (fits) return new Object[] {run(b, args)};
                } catch (Throwable t) {
                    if (failures++ < 3) LOG.warn("A coremod hook failed ({}, {})", label, b.name, t);
                }
            }
            return null;
        }

        /**
         * The type a hook here declares for offered value {@code index}, when it is narrower than the place's (null otherwise): a place that offers
         * {@code Object} for a value the patched class built itself (an object of the coremod's own API, made from the game's numbers) makes it of this type.
         */
        public Class<?> typeOf(int index) {
            for (Bound b : bound()) {
                if (b.apart()) continue;
                for (int i = 0; i < b.from.length; i++) if (b.from[i] == index && b.narrowed[i] != null && b.narrowed[i] != offered[index]) return b.narrowed[i];
            }
            return null;
        }

        /** The result of the first hook (one that stands in for a call), or {@code fallback} when it failed. */
        public Object replace(Object fallback, Object... values) {
            for (Bound b : bound()) {
                if (b.apart()) continue;
                Object r = call(b, values);
                return r != null ? r : fallback;
            }
            return fallback;
        }

        private Bound[] bound() {
            Bound[] h = hooks;
            return h != null ? h : active() ? hooks : NONE;
        }

        private Object call(Bound b, Object[] values) {
            if (!ofModel) return invoke(b, values);
            Object[] answer = new Object[1];
            ModelHookArmor.during(() -> answer[0] = invoke(b, values));
            return answer[0];
        }

        /** One hook; what a failing one left of its drawing is taken back. */
        private static Object run(Bound b, Object[] args) throws Throwable {
            var guard = org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.drawGuard;
            Object drawing = guard == null ? null : guard.before();
            try {
                return b.handle.invoke(args);
            } catch (Throwable t) {
                if (drawing != null) guard.failed(drawing);
                throw t;
            }
        }

        private Object invoke(Bound b, Object[] values) {
            try {
                Object[] args = new Object[b.from.length];
                for (int i = 0; i < args.length; i++) {
                    Object v = b.from[i] < 0 ? b.fixed[i] : values[b.from[i]];
                    if (b.narrowed[i] != null && v != null && !b.narrowed[i].isInstance(v)) return null; // the hook is for a subclass
                    args[i] = v;
                }
                return run(b, args);
            } catch (Throwable t) {
                if (failures++ < 3) LOG.warn("A coremod hook failed ({}, {})", label, b.name, t);
                return null;
            }
        }

        private synchronized Bound[] resolve() {
            if (hooks != null) return hooks;
            List<Bound> out = new ArrayList<>();
            for (Listed l : listed) {
                // a hook this place has only by its earlier key runs at the place that asks for its real key, when there is one, never at both
                // (the start report makes every place and resolves such places again)
                if (!INDEX.usable(l, viaFallback) || !INDEX.applies(l, CoreModPlugins::listsMixin)) continue;
                Class<?> joins = plain || l.op.startsWith(INSTANCE) || l.op.equals(RESULT) || !l.pushed.isEmpty() ? null : combines(l.desc);
                Bound b = joins != null ? bind(l, new Class<?>[] {joins, joins}, true, null, null) : bind(l, offered, false, result, constant);
                if (b != null) out.add(b);
            }
            return hooks = out.toArray(NONE);
        }
    }

    private record Bound(String name, MethodHandle handle, int[] from, Class<?>[] narrowed, Object[] fixed, boolean combiner, ClassLoader mod, CoremodHookGuard guard, String op) {
        /** Not a hook to call for its effect: a helper that joins values, or a handler whose answer is the method's result, which only {@link Site#modify} keeps. */
        boolean apart() {
            return combiner || RESULT.equals(op);
        }
    }

    /** What a method returned on this answer of its hook, by the hook's op ({@link #ANSWERS}), or null when it went on. */
    static Boolean returned(String op, boolean said) {
        if (op.endsWith(":itself")) return said;
        String ended = on(op, said);
        return ended == null ? null : !ended.equals("0");
    }

    /** The constant a method returned on this answer of its hook ({@code answers:true:5,false:3} has one for both), or null when it went on. */
    static String on(String op, boolean said) {
        String key = said + ":";
        for (String one : op.substring(ANSWERS.length()).split(",")) if (one.startsWith(key)) return one.substring(key.length());
        return null;
    }

    /** What the patched method did on a hook's answer: the op, for an instance hook the part after its getter. */
    static String use(String op) {
        if (!op.startsWith(INSTANCE)) return op;
        int space = op.indexOf(' ');
        return space < 0 ? "" : op.substring(space + 1);
    }

    /** The guard of a hook on its entity parameter (the one the place fills from its entity value), or null. */
    private static CoremodHookGuard guardOf(Class<?> owner, OwnMethods.Sig method, int[] from, Class<?>[] offered) {
        for (int i = 0; i < from.length; i++) {
            if (from[i] >= 0 && offered[from[i]].getName().endsWith(".net.minecraft.entity.Entity")) return CoremodHookGuard.of(owner, method, i);
        }
        return null;
    }

    private static boolean takes(Bound b, int index) {
        for (int from : b.from) if (from == index) return true;
        return false;
    }

    /** {@code value op result} for the instruction a transformer put after a hook call (fmul, iadd, ddiv...). */
    static Object arithmetic(String op, Number a, Number b) {
        char kind = op.charAt(0);
        String what = op.substring(1);
        if (kind == 'i') {
            int x = a.intValue(), y = b.intValue();
            return switch (what) {
                case "mul" -> x * y; case "div" -> y == 0 ? x : x / y; case "add" -> x + y;
                case "and" -> x & y; case "or" -> x | y; case "xor" -> x ^ y; default -> x - y;
            };
        }
        if (kind == 'f') {
            float x = a.floatValue(), y = b.floatValue();
            return switch (what) { case "mul" -> x * y; case "div" -> x / y; case "add" -> x + y; default -> x - y; };
        }
        double x = a.doubleValue(), y = b.doubleValue();
        return switch (what) { case "mul" -> x * y; case "div" -> x / y; case "add" -> x + y; default -> x - y; };
    }

    /** The helper of the same mod that joins a value with a hook's result. */
    private static Bound combiner(Bound[] all, Bound hook) {
        for (Bound b : all) if (b.combiner && b.mod == hook.mod) return b;
        return null;
    }

    /** The type a helper like {@code multiply(FF)F} joins, or null when the descriptor is not of that form. */
    private static Class<?> combines(String desc) {
        return switch (desc) {
            case "(ZZ)Z" -> boolean.class;
            case "(II)I" -> int.class;
            case "(FF)F" -> float.class;
            case "(DD)D" -> double.class;
            case "(JJ)J" -> long.class;
            default -> null;
        };
    }

    private static final Bound[] NONE = new Bound[0];

    /** A place; other legacy versions declare theirs with their own types ({@code CoremodSites1122}), the lists and the binding are shared. */
    public static Site site(String label, Class<?>[] offered, String... keys) {
        Site s = new Site(label, offered, keys);
        SITES.add(s);
        return s;
    }

    /** The keys the loader listed hooks under (without the {@code @n} of repeats), for places made from the list. */
    public static java.util.Set<String> listedKeys() {
        return java.util.Collections.unmodifiableSet(LISTED.keySet());
    }

    /** Whether the loader listed a hook anywhere in this method ({@code owner.name(}); a look through the whole list: for a constant or a registration. */
    public static boolean lists(String method) {
        return lists(LISTED.keySet(), method);
    }

    static boolean lists(java.util.Set<String> keys, String method) {
        for (String key : keys) if (key.startsWith(method) || key.startsWith(SWAPPED) && key.startsWith(method, SWAPPED.length())) return true;
        return false;
    }

    /** Whether the loader listed any hook at all (cheap; false in a pack without coremods that patch Minecraft). */
    public static boolean any() {
        return !LISTED.isEmpty();
    }

    /** Server side wiring of the sites that are not a place in code: the tick length goes to the game's tick rate manager (which tells the clients too). */
    public static void register(net.neoforged.bus.api.IEventBus gameBus) {
        if (LISTED.isEmpty()) return;
        reportOnStart(gameBus);
        CoremodSitesWorld.register(gameBus);
        CoremodSitesMobs.register(gameBus);
        CoremodSitesEdits.register(gameBus);
        if (ENTITY_REMOVED.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> {
                net.minecraft.world.entity.Entity entity = e.getEntity();
                // 1.7.10 removed entities that died, were discarded or logged out through this method; a chunk unload went another way
                net.minecraft.world.entity.Entity.RemovalReason reason = entity.getRemovalReason();
                if (reason == null || !(reason.shouldDestroy() || entity instanceof net.minecraft.world.entity.player.Player)) return;
                if (ENTITY_REMOVED.active()) ENTITY_REMOVED.fire(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(e.getLevel()), EntityBridge.wrap(entity));
            });
        }
        if (ARROW_TICK.listed()) gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Pre e) -> {
            if (e.getEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow && ARROW_TICK.active()) ARROW_TICK.fire(EntityBridge.wrap(e.getEntity()));
        });
        if (PLAYER_DAMAGE.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) -> {
                if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player player) || !PLAYER_DAMAGE.active()) return;
                CoremodSitesEdits.damaged(e, player, (victim, source, amount) ->
                        ((Number) PLAYER_DAMAGE.modify(2, EntityBridge.wrap(victim), EventBridge1710.legacySource(source), amount)).floatValue());
            });
        }
        if (PLAYER_DAMAGE_LEFT.listed()) {
            // last, so the other mods' changes are in; the game takes the absorption off after this event, so that share is kept out of what the hook sees
            gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre e) -> {
                if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player player) || !PLAYER_DAMAGE_LEFT.active()) return;
                float absorbed = Math.min(player.getAbsorptionAmount(), e.getNewDamage());
                float left = Math.max(0.0F, e.getNewDamage() - absorbed);
                float changed = ((Number) PLAYER_DAMAGE_LEFT.modify(2, EntityBridge.wrap(player), EventBridge1710.legacySource(e.getSource()), left)).floatValue();
                if (changed != left) e.setNewDamage(absorbed + changed);
            });
        }
        if (XP_ORB_TICK.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
                if (e.getEntity() instanceof net.minecraft.world.entity.ExperienceOrb orb && XP_ORB_TICK.active()) XP_ORB_TICK.fire(EntityBridge.wrap(orb));
            });
        }
        if (FARMLAND_TRAMPLE.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.level.BlockEvent.FarmlandTrampleEvent e) -> {
                if (!(e.getLevel() instanceof net.minecraft.world.level.Level level) || !FARMLAND_TRAMPLE.active()) return;
                // the hook decides and turns the farmland to dirt itself, as the call it replaced did
                e.setCanceled(true);
                net.minecraft.core.BlockPos pos = e.getPos();
                FARMLAND_TRAMPLE.fire(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(),
                        EntityBridge.wrap(e.getEntity()), e.getFallDistance());
            });
        }
        if (FAR_DESPAWN.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.entity.living.MobDespawnEvent e) -> {
                if (!FAR_DESPAWN.active()) return;
                if (Boolean.FALSE.equals(FAR_DESPAWN.replace(Boolean.TRUE, EntityBridge.wrap(e.getEntity())))) {
                    e.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.DENY);
                }
            });
        }
        if (SQUID_TICK.listed()) {
            gameBus.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) -> {
                if (e.getEntity() instanceof net.minecraft.world.entity.animal.Squid squid && SQUID_TICK.active()) SQUID_TICK.fire(EntityBridge.wrap(squid));
            });
        }
        if (BOW_DRAW_TIME.listed()) {
            // the draw time scales the charge the game computed against its 20 ticks
            gameBus.addListener((net.neoforged.neoforge.event.entity.player.ArrowLooseEvent e) -> {
                if (!BOW_DRAW_TIME.active()) return;
                float ticks = ((Number) BOW_DRAW_TIME.modify(0, 20.0F, EntityBridge.wrap(e.getEntity()))).floatValue();
                if (ticks > 0.0F && ticks != 20.0F) e.setCharge(Math.max(0, Math.round(e.getCharge() * 20.0F / ticks)));
            });
        }
        if (IN_BED.listed()) {
            gameBus.addListener(CoremodSites::askBed);
        }
    }

    /** {@link #IN_BED} for a sleeper on the server: 1.7.10 did not ask the method on the client (EntityPlayer.onUpdate). */
    static void askBed(net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent e) {
        if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player player) || player.level().isClientSide() || !IN_BED.active()) return;
        Boolean stays = staysAsleep(e.getProblem(), e.mayContinueSleeping(), EntityBridge.wrap(player));
        if (stays != null) e.setContinueSleeping(stays);
    }

    /**
     * {@link #IN_BED}: whether the player goes on sleeping, or null for the game's answer. 1.7.10 asked the method for a missing bed only: the daylight wakes a
     * sleeper after that, whatever it returned.
     */
    static Boolean staysAsleep(net.minecraft.world.entity.player.Player.BedSleepingProblem problem, boolean stays, Object player) {
        if (problem != null && problem != net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_HERE) return null;
        Boolean inBed = IN_BED.answersOr(said -> said ? true : null, player);
        return inBed == null || inBed == stays ? null : inBed;
    }

    private static boolean reporting;

    /** Asks for the report line when the server starts (once, whichever version's bridge comes first). */
    public static synchronized void reportOnStart(net.neoforged.bus.api.IEventBus gameBus) {
        if (reporting || LISTED.isEmpty()) return;
        reporting = true;
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent e) -> report());
    }

    /** Makes every place there is (their classes make them when they are first used). */
    private static void makeAll() {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            Client.RENDER_PRE.listed();
            CoremodSitesClient.touch();
            CoremodSitesRender.touch();
            CoremodSitesClientGui.touch();
            CoremodSitesShader.touch();
            CoremodSitesSprite.touch();
            CoremodSitesHeads.Client.touch();
            CoremodSitesEdits.Client.touch();
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.touch(); // the lightmap places, shared with 1.12.2
        } // registers the client places too (their classes initialise on first use)
        CoremodSitesWorld.touch(); // the second part of the catalog
        CoremodSitesMobs.touch(); // mobs, sounds, legacy paths, panes
        CoremodSitesGen.touch(); // generation and block updates
        CoremodSitesPlants.touch(); // the random tick of the vanilla plants
        CoremodSitesFood.touch(); // hunger, eating, the peaceful heal
        CoremodSitesEdits.touch(); // saved data, a player's damage, explosions, anvil, enchanting, crafting, leaves, trapdoors, slabs, fluids, temperature
        CoremodSitesHeads.touch(); // the heads of short methods, for both versions
        CoremodSitesCollision.touch(); // block ray trace, extra collision boxes, placement and block change vetoes
        CoremodSitesServer.touch(); // biome mutation, zombie data, server loop, crafting table
        CoremodSitesNet.touch(); // the play connection: world info, join, close, block and chunk packets, respawn, model parts
        CoremodSitesBlockRender.touch(); // legacy block rendering (its client classes are only named inside methods)
        // every place exists now: a place that resolved its hooks earlier may hold one by its earlier key that a place made since asks for by its
        // real key; it resolves again so the hook runs at one place only
        for (Site s : SITES) if (!s.viaFallback.isEmpty()) s.hooks = null;
    }

    private static final java.util.concurrent.locks.ReentrantLock MAKING = new java.util.concurrent.locks.ReentrantLock();
    private static volatile boolean allMade;

    /**
     * Whether a place, or the modern game itself, has this hook, so that the shim's method must not call it too; null while that is not known (the mods are
     * not constructed yet, or the places are being made: another thread must not wait for them, it may hold a class they need).
     */
    static Boolean taken(String site, String owner, String name, String desc) {
        if (!ready()) return null;
        if (!allMade) {
            if (MAKING.isHeldByCurrentThread() || !MAKING.tryLock()) return null;
            try {
                if (!allMade) makeAll();
                allMade = true;
            } finally {
                MAKING.unlock();
            }
        }
        if (CoremodSitesWorld.handledNatively(site)) return true;
        String method = owner.replace('/', '.') + "." + name + desc;
        for (Site s : List.copyOf(SITES)) {
            if (s.besideShim) continue;
            boolean here = false;
            for (Listed l : s.listed) here |= l.site.equals(site) && l.owner.equals(owner) && l.name.equals(name) && l.desc.equals(desc);
            if (!here || !s.active()) continue;
            for (Bound b : s.bound()) if (b.name.equals(method)) return true;
        }
        return false;
    }

    /** One line: how many of the listed hooks have a place here. */
    private static void report() {
        if (!ready()) return;
        CoremodSitesMobs.damageCurves();
        makeAll();
        Map<String, Boolean> replayed = new HashMap<>();
        int sites = 0;
        for (Site s : SITES) {
            if (!s.active()) continue;
            sites++;
            for (Bound b : s.hooks) replayed.put(b.name, true);
        }
        Map<String, Integer> missing = new TreeMap<>();
        Map<String, Integer> handled = new TreeMap<>();
        int total = 0;
        Map<String, Boolean> seen = new HashMap<>();
        for (List<Listed> list : LISTED.values()) {
            for (Listed l : list) {
                if (!INDEX.applies(l, CoreModPlugins::listsMixin)) continue; // its coremod leaves that mixin out
                String name = l.owner.replace('/', '.') + "." + l.name + (l.desc.startsWith("(") ? "" : " ") + l.desc;
                if (seen.put(l.site + name, true) != null) continue;
                total++;
                if (replayed.containsKey(name)) continue;
                // a hook of a method swapped in place runs through the swap (callers of the shim method): no place missing
                if (l.site.startsWith(SWAPPED)) {
                    total--;
                    continue;
                }
                if (CoremodShimPlaces.has(l.site, l.owner, l.name, l.desc)) continue; // runs in the shim's method
                if (CoremodSitesWorld.handledNatively(l.site)) handled.merge(l.site, 1, Integer::sum);
                else missing.merge(l.site, 1, Integer::sum);
            }
        }
        LOG.info("Legacy coremods put {} hook(s) into their Minecraft's classes; {} hook method(s) are replayed at {} place(s) of the modern game, {} place(s) have no "
                + "equivalent yet (features of those mods that depend on them do nothing), {} place(s) are performance or bug-fix patches the modern game handles itself",
                total, replayed.size(), sites, missing.size(), handled.size());
        if ("full".equals(Flags.COREMOD_HOOKS_REPORT.get())) {
            missing.forEach((site, n) -> LOG.info("  no place yet: {} ({} hook(s): {})", site, n, LISTED.get(site).stream().map(l -> l.owner + "." + l.name).distinct().toList()));
            handled.forEach((site, n) -> LOG.info("  handled by the modern game: {} ({} hook(s)): {}", site, n, CoremodSitesWorld.nativeReason(site)));
        } else {
            missing.forEach((site, n) -> LOG.debug("  no place yet: {} ({} hook(s))", site, n));
        }
    }

    /** Hooks are mod classes: callable once every mod of the versions with coremods has been constructed (their classes must not be initialised earlier). */
    private static boolean ready() {
        if (ready) return true;
        boolean any = false;
        for (LegacyModRecord rec : LegacyMods.all()) {
            String family = LegacyMods.family(rec.version);
            if (!"1.7.10".equals(family) && !"1.12.2".equals(family)) continue;
            if (rec.mainClass == null) return false;
            any = true;
        }
        return ready = any;
    }

    private static Bound bind(Listed l, Class<?>[] offered, boolean combiner, Class<?> result, String constant) {
        String className = l.owner.replace('/', '.');
        try {
            Class<?> owner = null;
            for (LegacyModRecord rec : LegacyMods.all()) {
                if (rec.mainClass == null) continue;
                try {
                    owner = Class.forName(className, true, rec.mainClass.getClassLoader());
                    break;
                } catch (ClassNotFoundException e) {
                    // another mod's loader
                }
            }
            if (owner == null) {
                LOG.debug("Coremod hook {}.{}: the class is not loaded (its mod is not in this pack any more)", className, l.name);
                return null;
            }
            if (!l.desc.startsWith("(")) return field(l, owner, result);
            // an instance hook: the method is called on what the coremod's static getter answers (asked at every call: a singleton made late)
            boolean instance = l.op.startsWith(INSTANCE);
            String[] params = parameters(l.desc);
            // only the methods of that name: the patched game called the hook itself, so another method of the class that names a client class
            // (its rendering hooks, on a dedicated server) or a class of an absent mod was never looked at
            List<OwnMethods.Shape> named = translated(owner, l.name);
            OwnMethods.Shape method = null;
            for (OwnMethods.Shape m : named) {
                if (m.sig().isStatic() == instance || m.type().parameterCount() != params.length) continue;
                boolean same = true;
                for (int i = 0; i < params.length && same; i++) same = legacyName(m.type().parameterType(i)).equals(params[i]);
                if (same) {
                    method = m;
                    break;
                }
            }
            if (method == null) {
                // older versions: a parameter class the forward layer renamed; the only static method of that name and size is the hook
                int n = 0;
                for (OwnMethods.Shape m : named) {
                    if (m.sig().isStatic() != instance && m.type().parameterCount() == params.length && n++ == 0) method = m;
                }
                if (n != 1) method = null;
            }
            if (method == null) {
                LOG.warn("Coremod hook {}.{}{} was not found in the translated mod", className, l.name, l.desc);
                return null;
            }
            // returns(Object.class): any reference type (a hook that builds an object of its own mod, e.g. an event to post)
            if (result != null && (result == Object.class ? method.type().returnType().isPrimitive() : method.type().returnType() != result)) {
                LOG.debug("Coremod hook {}.{}{} returns {}, this place wants {}", className, l.name, l.desc, method.type().returnType(), result);
                return null;
            }
            Class<?>[] types = method.type().parameterArray();
            int[] from = new int[types.length];
            Class<?>[] narrowed = new Class<?>[types.length];
            Object[] fixed = new Object[types.length];
            boolean[] taken = new boolean[offered.length];
            Object[] pushed = pushed(l.pushed, types);
            for (int i = 0; i < types.length; i++) {
                if (i >= types.length - pushed.length) { // the transformer passes a constant here, whatever the place offers
                    fixed[i] = pushed[i - types.length + pushed.length];
                    from[i] = -1;
                    continue;
                }
                int pick = -1;
                for (int o = 0; o < offered.length && pick < 0; o++) if (!taken[o] && types[i].isAssignableFrom(offered[o])) pick = o;
                for (int o = 0; o < offered.length && pick < 0; o++) {
                    if (!taken[o] && !types[i].isPrimitive() && offered[o].isAssignableFrom(types[i])) {
                        pick = o;
                        narrowed[i] = types[i];
                    }
                }
                if (pick < 0 && constant != null && types[i].isEnum()) {
                    for (Object c : types[i].getEnumConstants()) if (((Enum<?>) c).name().equals(constant)) fixed[i] = c;
                    if (fixed[i] != null) {
                        from[i] = -1;
                        continue;
                    }
                }
                if (pick < 0) {
                    LOG.debug("Coremod hook {}.{}{} takes a value its place does not offer (parameter {})", className, l.name, l.desc, i + 1);
                    return null;
                }
                taken[pick] = true;
                from[i] = pick;
            }
            // every reference parameter fits only values of its type: a hook typed narrower than its site's value (a mob hook given a
            // living entity that is no EntityLiving, which the patched 1.7.10 class never passed it) does not apply to that value
            for (int i = 0; i < types.length; i++) if (from[i] >= 0 && narrowed[i] == null && !types[i].isPrimitive()) narrowed[i] = types[i];
            MethodHandle handle = method.handle();
            if (instance) {
                MethodHandle getter = getter(l.op.substring(INSTANCE.length()).split(" ")[0], owner);
                if (getter == null) {
                    LOG.debug("Coremod hook {}.{}{}: the getter {} of its receiver was not found", className, l.name, l.desc, l.op);
                    return null;
                }
                handle = MethodHandles.foldArguments(handle, getter.asType(MethodType.methodType(owner)));
            }
            handle = handle.asType(handle.type().generic().changeReturnType(Object.class)).asSpreader(Object[].class, types.length)
                    .asType(MethodType.methodType(Object.class, Object[].class));
            return new Bound(className + "." + l.name + l.desc, handle, from, narrowed, fixed, combiner, owner.getClassLoader(), combiner ? null : guardOf(owner, method.sig(), from, offered),
                    use(l.op));
        } catch (LinkageError | RuntimeException e) {
            LOG.warn("Coremod hook {}.{} is not available: {}", className, l.name, e.toString());
            return null;
        }
    }

    /** A static field the transformer reads where the game had a constant: a hook that takes nothing and answers what the field holds now. */
    private static Bound field(Listed l, Class<?> owner, Class<?> result) {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                var f = c.getDeclaredField(l.name);
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().descriptorString().equals(l.desc) && f.getType().isPrimitive()) continue;
                if (result != null && f.getType() != result) return null;
                f.setAccessible(true);
                MethodHandle handle = MethodHandles.lookup().unreflectGetter(f).asType(MethodType.methodType(Object.class)).asSpreader(Object[].class, 0);
                return new Bound(owner.getName() + "." + l.name + " " + l.desc, handle, new int[0], new Class<?>[0], new Object[0], false, owner.getClassLoader(), null, l.op);
            } catch (NoSuchFieldException e) {
                // a superclass may have it
            } catch (IllegalAccessException e) {
                break;
            }
        }
        LOG.warn("Coremod hook {}.{} (a field) was not found in the translated mod", owner.getName(), l.name);
        return null;
    }

    /** The constants of {@link Listed#pushed} as values of the last parameters' types. */
    static Object[] pushed(String constants, Class<?>[] types) {
        if (constants.isEmpty()) return new Object[0];
        String[] texts = constants.split(" ");
        if (texts.length > types.length) throw new IllegalArgumentException("more constants than parameters: " + constants);
        Object[] out = new Object[texts.length];
        for (int k = 0; k < texts.length; k++) {
            String text = texts[k];
            Class<?> type = types[types.length - texts.length + k];
            if (text.startsWith("\"")) out[k] = java.net.URLDecoder.decode(text.substring(1), java.nio.charset.StandardCharsets.UTF_8);
            else if (type == boolean.class) out[k] = !text.equals("0");
            else if (type == float.class) out[k] = Float.parseFloat(text);
            else if (type == double.class) out[k] = Double.parseDouble(text);
            else if (type == long.class) out[k] = Long.parseLong(text);
            else if (type == byte.class) out[k] = (byte) Integer.parseInt(text);
            else if (type == short.class) out[k] = (short) Integer.parseInt(text);
            else if (type == char.class) out[k] = (char) Integer.parseInt(text);
            else out[k] = Integer.parseInt(text);
        }
        return out;
    }

    /**
     * The hook methods a coremod's list names. A hook may carry the SRG name of the method it hooks (gloomyfolken's hook library takes the target from it:
     * {@code func_150893_a}); the loader gives a mod's methods of such a name the readable one, so that one is looked for when the listed one is not there.
     */
    static List<OwnMethods.Shape> translated(Class<?> owner, String name) {
        List<OwnMethods.Shape> named = OwnMethods.named(owner, name);
        for (Class<?> game : new Class<?>[] {legacyconnector.v1_7_10.net.minecraft.block.Block.class, legacyconnector.v1_12_2.net.minecraft.block.Block.class}) {
            if (!named.isEmpty()) return named;
            String readable = org.kylebeep.legacyconnector.compat.jdk.SrgNames.method(game, name);
            if (readable != null) named = OwnMethods.named(owner, readable);
        }
        return named;
    }

    /** The static no-argument method {@code <owner>.<name>()<desc>} (owner in internal form) that answers an instance hook's receiver, or null. */
    private static MethodHandle getter(String spec, Class<?> receiver) {
        int paren = spec.indexOf('(');
        if (paren < 0) return field(spec, receiver);
        int dot = paren < 0 ? -1 : spec.lastIndexOf('.', paren);
        if (dot <= 0 || !spec.startsWith("()", paren)) return null;
        Class<?> owner;
        try {
            owner = Class.forName(spec.substring(0, dot).replace('/', '.'), true, receiver.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
        String name = spec.substring(dot + 1, paren);
        for (OwnMethods.Shape m : translated(owner, name)) {
            if (m.sig().isStatic() && m.type().parameterCount() == 0 && receiver.isAssignableFrom(m.type().returnType())) return m.handle();
        }
        return null;
    }

    /** A static field that holds the receiver ({@code <owner>.<name>:<desc>}), read at every call: the mod may fill it late. */
    private static MethodHandle field(String spec, Class<?> receiver) {
        int colon = spec.indexOf(':'), dot = spec.lastIndexOf('.', colon);
        if (dot <= 0 || !spec.startsWith("L", colon + 1)) return null;
        try {
            Class<?> owner = Class.forName(spec.substring(0, dot).replace('/', '.'), true, receiver.getClassLoader());
            Class<?> type = Class.forName(spec.substring(colon + 2, spec.length() - 1).replace('/', '.'), false, receiver.getClassLoader());
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findStaticGetter(owner, spec.substring(dot + 1, colon), type);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** The 1.7.10 name of a translated parameter type, as descriptors spell it ({@code F}, {@code net/minecraft/entity/Entity}, {@code [I}). */
    private static String legacyName(Class<?> type) {
        if (type.isArray()) return "[" + legacyName(type.getComponentType());
        if (type.isPrimitive()) return MethodType.methodType(type).toMethodDescriptorString().substring(2);
        String name = type.getName();
        if (name.startsWith(SHIM)) name = name.substring(SHIM.length());
        else if (name.startsWith(SYNTH)) name = name.substring(SYNTH.length());
        else if (name.startsWith("legacyconnector.v") || name.startsWith("legacyconnector_synth.v")) name = name.substring(name.indexOf('.', name.indexOf('.') + 1) + 1); // 1.6.4 and older
        return name.replace('.', '/');
    }

    private static String[] parameters(String desc) {
        List<String> out = new ArrayList<>();
        int i = 1;
        while (desc.charAt(i) != ')') {
            int start = i;
            while (desc.charAt(i) == '[') i++;
            if (desc.charAt(i) == 'L') {
                int end = desc.indexOf(';', i);
                out.add(desc.substring(start, i) + desc.substring(i + 1, end));
                i = end + 1;
            } else {
                out.add(desc.substring(start, ++i));
            }
        }
        return out.toArray(new String[0]);
    }

    private static Map<String, List<Listed>> load() {
        String files = Flags.COREMOD_HOOKS.get();
        if (files == null) return INDEX.listed;
        // one list per legacy Minecraft version
        for (String file : files.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) try {
            Path path = Path.of(file);
            if (!Files.isRegularFile(path)) continue;
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                INDEX.add(line);
            }
        } catch (java.io.IOException | RuntimeException e) {
            LOG.warn("The coremod hook list {} could not be read: {}", file, e.toString());
        }
        return INDEX.listed;
    }
}
