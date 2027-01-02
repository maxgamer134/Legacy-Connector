package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of Minecraft 1.12.2's common gameplay code where coremods put hooks (part 2b of the coremod replay, next to {@link CoremodSitesMore1122}):
 * shields and travel of living entities, container sizes and stack limits, the item ray trace, buckets and slabs, the player's damage source, the LAN
 * port, dungeon spawners, the ocean monument's core room, structure pieces and random enchantments. Each site is keyed to the vanilla place; the 1.12.2
 * shim methods of those places and the hook mixins in {@code org.kylebeep.legacyconnector.mixin} (named {@code *Game1122bMixin}) call the methods
 * here. Nothing here knows a mod.
 */
public final class CoremodSitesGame1122b {
    private CoremodSitesGame1122b() {}

    private static final Class<?> ENTITY = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
    private static final Class<?> LIVING = legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class;
    private static final Class<?> PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> WORLD = legacyconnector.v1_12_2.net.minecraft.world.World.class;
    private static final Class<?> BLOCK_POS = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
    private static final Class<?> STATE = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
    private static final Class<?> FACING = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> ENTITY_ITEM = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class;
    private static final Class<?> DAMAGE = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class;
    private static final Class<?> VEC3D = legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.class;
    private static final Class<?> RAY_TRACE = legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.class;
    private static final Class<?> BIOME = legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.class;
    private static final Class<?> RECIPES = legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList.class;
    private static final Class<?> COMPONENT = legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureComponent.class;
    private static final Class<?> STRUCTURE_BOX = legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox.class;
    private static final Class<?> CORE_ROOM = legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureOceanMonumentPieces.MonumentCoreRoom.class;

    private static final String MC = "net/minecraft/";

    /** Forces the class (and its sites) to initialise, so the start report sees their keys. */
    public static void touch() {
        SHIELD_BLOCKED.listed();
    }

    // ---- living entities

    /** EntityLivingBase.blockUsingShield, first thing (before the attacker's knockback). Values: the blocking entity, the attacker. */
    public static final Site SHIELD_BLOCKED = CoremodSites.site("shield blocked an attack", new Class<?>[] {LIVING, LIVING},
            MC + "entity/EntityLivingBase.func_190629_c(Lnet/minecraft/entity/EntityLivingBase;)V#after:aload 1").returns(void.class);

    /** LivingEntity.blockUsingShield, first thing (also the shim's own method). */
    public static void shieldBlocked(Object blocker, Object attacker) {
        if (!SHIELD_BLOCKED.listed() || !SHIELD_BLOCKED.active()) return;
        Object b = blocker instanceof net.minecraft.world.entity.Entity e ? EntityBridge1122.wrap(e) : blocker;
        Object a = attacker instanceof net.minecraft.world.entity.Entity e ? EntityBridge1122.wrap(e) : attacker;
        if (!(b instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase) || !(a instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase)) return;
        SHIELD_BLOCKED.fire(b, a);
    }

    /** EntityLivingBase.dismountEntity: a hook that stands in for the whole method (it puts the rider down itself). Values: the rider, the vehicle. */
    public static final Site DISMOUNT = CoremodSites.site("living entity dismounts", new Class<?>[] {LIVING, ENTITY},
            MC + "entity/EntityLivingBase.func_110145_l(Lnet/minecraft/entity/Entity;)V#replace:func_184591_cq()Lnet/minecraft/util/EnumHandSide;").returns(void.class);

    /**
     * EntityLivingBase.travel, first thing: the hook answers an event (a 1.12 Forge event of its own) that is either cancelled (no movement this tick) or
     * carries the strafe, vertical and forward input to move with. Values: the entity, strafe, vertical, forward.
     */
    public static final Site TRAVEL = CoremodSites.site("living entity travel input", new Class<?>[] {LIVING, float.class, float.class, float.class},
            MC + "entity/EntityLivingBase.func_191986_a(FFF)V#after:aload 0");

    /** The float fields strafe, vertical and forward of an event class (null when it has not got all three). */
    private static final ClassValue<Field[]> TRAVEL_FIELDS = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            String[] names = {"strafe", "vertical", "forward"};
            Field[] out = new Field[3];
            for (int i = 0; i < 3; i++) {
                Field f = field(type, names[i]);
                if (f == null || f.getType() != float.class) return null;
                out[i] = f;
            }
            return out;
        }
    };

    private static Field field(Class<?> type, String name) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                // a superclass may declare it
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /** {@link #TRAVEL}: the travel input after the hooks, or null when a hook cancelled the movement. */
    public static Vec3 travel(LivingEntity entity, Vec3 input) {
        if (!TRAVEL.listed() || !TRAVEL.active()) return input;
        if (!(EntityBridge1122.wrap(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase legacy)) return input;
        Object[] a = TRAVEL.answer(legacy, (float) input.x, (float) input.y, (float) input.z);
        if (a == null || a[0] == null) return input;
        Object event = a[0];
        if (event instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event e && e.isCanceled()) return null;
        if (event instanceof Boolean cancel) return cancel ? null : input; // a hook of the plain "cancels" shape
        Field[] f = TRAVEL_FIELDS.get(event.getClass());
        if (f == null) return input;
        try {
            return new Vec3(f[0].getFloat(event), f[1].getFloat(event), f[2].getFloat(event));
        } catch (IllegalAccessException | RuntimeException e) {
            return input;
        }
    }

    /** SharedMonsterAttributes.readAttributeModifierFromNBT, after the modifier's id is read: the hook answers the id to use. Value: the id. */
    public static final Site MODIFIER_ID = CoremodSites.site("attribute modifier id read from NBT", new Class<?>[] {UUID.class},
            MC + "entity/SharedMonsterAttributes.func_111259_a(Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/entity/ai/attributes/AttributeModifier;"
                    + "#after:invokevirtual net/minecraft/nbt/NBTTagCompound.func_186857_a(Ljava/lang/String;)Ljava/util/UUID;").returns(UUID.class);

    public static UUID modifierId(UUID id) {
        if (id == null || !MODIFIER_ID.listed() || !MODIFIER_ID.active()) return id;
        return MODIFIER_ID.modify(0, id) instanceof UUID u ? u : id;
    }

    // ---- item entities

    /** EntityItem.attackEntityFrom: a hook that carries the whole method out (damage, death) and answers its result. Values: the item entity, source, amount. */
    public static final Site ITEM_ENTITY_DAMAGE = CoremodSites.site("item entity damage (whole method)", new Class<?>[] {ENTITY_ITEM, DAMAGE, float.class},
            MC + "entity/item/EntityItem.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#replace:func_70106_y()V").returns(boolean.class);

    /** {@link #ITEM_ENTITY_DAMAGE}: the hook's answer, or null when no hook ran (the game's own method then runs). */
    public static Boolean itemEntityDamage(net.minecraft.world.entity.item.ItemEntity item, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!ITEM_ENTITY_DAMAGE.listed() || !ITEM_ENTITY_DAMAGE.active()) return null;
        if (!(EntityBridge1122.wrap(item) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem legacy)) return null;
        Object[] a = ITEM_ENTITY_DAMAGE.answer(legacy, legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source), amount);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    // ---- container sizes

    /** EntityMinecartChest.getSizeInventory: the hook answers the size (27). */
    public static final Site MINECART_CHEST_SIZE = CoremodSites.site("chest minecart size", new Class<?>[0],
            CoremodSites.withSwapped(MC + "entity/item/EntityMinecartChest.func_70302_i_()I#const:27")).returns(int.class).plain();
    /** InventoryEnderChest's constructor: the hook answers the size (27). */
    public static final Site ENDER_CHEST_SIZE = CoremodSites.site("ender chest size", new Class<?>[0],
            MC + "inventory/InventoryEnderChest.<init>()V#const:27").returns(int.class).plain();

    /** The most slots a chest minecart has in 1.21 (its item list holds 36), the fewest a chest screen shows (one row). */
    private static final int CART_SLOTS = 36;
    /** The largest chest screen (six rows). */
    private static final int MAX_CHEST_SLOTS = 54;

    /** {@link #MINECART_CHEST_SIZE}, kept to one to four rows (the modern cart's item list has 36 slots). */
    public static int minecartChestSize(int value) {
        if (!MINECART_CHEST_SIZE.listed() || !MINECART_CHEST_SIZE.active()) return value;
        return MINECART_CHEST_SIZE.replace(null) instanceof Number n ? Mth.clamp(n.intValue(), 9, CART_SLOTS) : value;
    }

    /** {@link #ENDER_CHEST_SIZE}, kept to one to six rows (the chest screen's sizes). */
    public static int enderChestSize(int value) {
        if (!ENDER_CHEST_SIZE.listed() || !ENDER_CHEST_SIZE.active()) return value;
        return ENDER_CHEST_SIZE.replace(null) instanceof Number n ? Mth.clamp(n.intValue(), 9, MAX_CHEST_SLOTS) : value;
    }

    /**
     * The chest screen of an ender chest or chest minecart whose size a hook changed: as many rows as it has (1.12's chest container took its rows from
     * the inventory size), or null for the game's three rows.
     */
    public static net.minecraft.world.inventory.ChestMenu chestMenu(int id, net.minecraft.world.entity.player.Inventory inventory, net.minecraft.world.Container container) {
        boolean ender = container instanceof net.minecraft.world.inventory.PlayerEnderChestContainer && ENDER_CHEST_SIZE.listed();
        boolean cart = container instanceof net.minecraft.world.entity.vehicle.MinecartChest && MINECART_CHEST_SIZE.listed();
        if (!ender && !cart) return null;
        int size = container.getContainerSize();
        if (size == 27 || size < 9) return null;
        int rows = Mth.clamp(size / 9, 1, 6);
        net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.ChestMenu> type = switch (rows) {
            case 1 -> net.minecraft.world.inventory.MenuType.GENERIC_9x1;
            case 2 -> net.minecraft.world.inventory.MenuType.GENERIC_9x2;
            case 3 -> net.minecraft.world.inventory.MenuType.GENERIC_9x3;
            case 4 -> net.minecraft.world.inventory.MenuType.GENERIC_9x4;
            case 5 -> net.minecraft.world.inventory.MenuType.GENERIC_9x5;
            default -> net.minecraft.world.inventory.MenuType.GENERIC_9x6;
        };
        return new net.minecraft.world.inventory.ChestMenu(type, id, inventory, container, rows);
    }

    // ---- stack limits of containers: the hook answers the limit (64); the most a 1.21 stack may hold is 99

    private static Site stackLimit(String owner) {
        return CoremodSites.site("stack limit of " + owner.substring(owner.lastIndexOf('/') + 1), new Class<?>[0],
                CoremodSites.withSwapped(MC + owner + ".func_70297_j_()I#const:64"))
                .returns(int.class).plain();
    }

    private static final Class<?> INVENTORY_PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.class;
    private static final Class<?> CONTAINER = legacyconnector.v1_12_2.net.minecraft.inventory.Container.class;

    /**
     * Container.detectAndSendChanges, after a changed slot was remembered and before the listeners hear of it. The server asks this of every player's open
     * container each tick, so it is how a coremod learns that something in a player's inventory changed. Values: the container, the slot, the stack before,
     * the stack now.
     */
    public static final Site CONTAINER_CHANGE = CoremodSites.site("changed slot of an open container", new Class<?>[] {CONTAINER, int.class, ITEM_STACK, ITEM_STACK},
            "net/minecraft/inventory/Container.func_75142_b()V#before:iload 4");

    /** InventoryPlayer.setInventorySlotContents, first thing: the slot still holds the stack before. Values: the inventory, the slot, the new stack. */
    public static final Site PLAYER_SLOT_SET = CoremodSites.site("slot of a player's inventory set", new Class<?>[] {INVENTORY_PLAYER, int.class, ITEM_STACK},
            "net/minecraft/entity/player/InventoryPlayer.func_70299_a(ILnet/minecraft/item/ItemStack;)V#head");

    /** {@link #PLAYER_SLOT_SET}, from the modern inventory: the packets of the server and the shim's own method both end there. */
    public static void playerSlotSet(Player player, int slot, net.minecraft.world.item.ItemStack stack) {
        if (player == null || !PLAYER_SLOT_SET.active()
                || !(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer legacy)) return;
        PLAYER_SLOT_SET.fire(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(legacy), slot, Stacks1122.fromModern(stack));
    }

    public static final Site LIMIT_PLAYER = stackLimit("entity/player/InventoryPlayer");
    public static final Site LIMIT_ENCHANTING = stackLimit("inventory/ContainerEnchantment$1");
    public static final Site LIMIT_BASIC = stackLimit("inventory/InventoryBasic");
    public static final Site LIMIT_CRAFT_RESULT = stackLimit("inventory/InventoryCraftResult");
    public static final Site LIMIT_CRAFTING = stackLimit("inventory/InventoryCrafting");
    public static final Site LIMIT_MERCHANT = stackLimit("inventory/InventoryMerchant");
    public static final Site LIMIT_DISPENSER = stackLimit("tileentity/TileEntityDispenser");
    public static final Site LIMIT_FURNACE = stackLimit("tileentity/TileEntityFurnace");
    public static final Site LIMIT_HOPPER = stackLimit("tileentity/TileEntityHopper");
    public static final Site LIMIT_SHULKER_BOX = stackLimit("tileentity/TileEntityShulkerBox");

    /** Forge's ItemStackHandler.getSlotLimit: what a slot of a mod's item handler takes. */
    public static final Site LIMIT_HANDLER = CoremodSites.site("stack limit of ItemStackHandler", new Class<?>[0],
            CoremodSites.withSwapped("net/minecraftforge/items/ItemStackHandler.getSlotLimit(I)I#const:64")).returns(int.class).plain();

    /** The stack limit after the hooks of a site, at least 1. */
    public static int stackLimit(Site site, int value) {
        if (!site.listed() || !site.active()) return value;
        return site.replace(null) instanceof Number n ? org.kylebeep.legacyconnector.core.inventory.BigStacks.ofItem(n.intValue()) : value;
    }

    // ---- villager trade

    /** EntityVillager.ListEnchantedBookForEmeralds.addMerchantRecipe: a hook that stands in for it (it adds the trade itself). Values: the list, the random. */
    public static final Site ENCHANTED_BOOK_TRADE = CoremodSites.site("enchanted book trade", new Class<?>[] {RECIPES, Random.class},
            MC + "entity/passive/EntityVillager$ListEnchantedBookForEmeralds.func_190888_a(Lnet/minecraft/entity/IMerchant;Lnet/minecraft/village/MerchantRecipeList;"
                    + "Ljava/util/Random;)V#replace:func_186801_a(Ljava/util/Random;)Ljava/lang/Object;").returns(void.class);

    /** {@link #ENCHANTED_BOOK_TRADE} for the game's librarian trade: the trade the hook made, or null for the game's own. */
    public static net.minecraft.world.item.trading.MerchantOffer enchantedBookTrade(net.minecraft.util.RandomSource random) {
        if (!ENCHANTED_BOOK_TRADE.listed() || !ENCHANTED_BOOK_TRADE.active()) return null;
        var list = new legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList();
        if (!ENCHANTED_BOOK_TRADE.stands(list, new Random(random.nextLong())) || list.isEmpty()) return null;
        try {
            return list.get(0).mcc$toModern();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    // ---- items

    /** Item.rayTrace: a hook that stands in for {@code world.rayTraceBlocks(from, to, liquids, !liquids, false)}. Values: world, from, to, the three flags. */
    public static final Site ITEM_RAY_TRACE = CoremodSites.site("item ray trace", new Class<?>[] {WORLD, VEC3D, VEC3D, boolean.class, boolean.class, boolean.class},
            MC + "item/Item.func_77621_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Z)Lnet/minecraft/util/math/RayTraceResult;"
                    + "#replace:func_147447_a(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;ZZZ)Lnet/minecraft/util/math/RayTraceResult;").returns(RAY_TRACE);
    /** ItemBoat.onItemRightClick: a hook that stands in for {@code world.rayTraceBlocks(from, to, true)}. Values: world, from, to, stop on liquids. */
    public static final Site BOAT_RAY_TRACE = CoremodSites.site("boat item ray trace", new Class<?>[] {WORLD, VEC3D, VEC3D, boolean.class},
            MC + "item/ItemBoat.func_77659_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;)Lnet/minecraft/util/ActionResult;"
                    + "#replace:func_72901_a(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Z)Lnet/minecraft/util/math/RayTraceResult;").returns(RAY_TRACE);

    /** Set while the boat item traces (1.12's boat traced on its own, not through Item.rayTrace). */
    private static final ThreadLocal<Boolean> IN_BOAT = new ThreadLocal<>();

    public static void boatTrace(boolean start) {
        if (start) IN_BOAT.set(Boolean.TRUE);
        else IN_BOAT.remove();
    }

    /** The trace's end: the eyes plus the look at the player's reach (as the game's own trace). */
    private static Vec3 traceEnd(Player player, Vec3 eye) {
        return eye.add(player.getViewVector(1.0F).scale(player.blockInteractionRange()));
    }

    /** {@link #ITEM_RAY_TRACE} in Item.getPlayerPOVHitResult: the hook's hit, or null for the game's own trace. */
    public static BlockHitResult itemRayTrace(Level level, Player player, ClipContext.Fluid fluid) {
        if (!ITEM_RAY_TRACE.listed() || IN_BOAT.get() != null || level == null || player == null || !ITEM_RAY_TRACE.active()) return null;
        Vec3 eye = player.getEyePosition();
        Vec3 end = traceEnd(player, eye);
        boolean liquids = fluid != ClipContext.Fluid.NONE;
        Object[] a = ITEM_RAY_TRACE.answer(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(eye),
                legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(end), liquids, !liquids, false);
        return blockHit(a, end);
    }

    /** {@link #BOAT_RAY_TRACE} in BoatItem.use: the hook's hit, or null for the game's own trace. */
    public static BlockHitResult boatRayTrace(Level level, Player player) {
        if (!BOAT_RAY_TRACE.listed() || level == null || player == null || !BOAT_RAY_TRACE.active()) return null;
        Vec3 eye = player.getEyePosition();
        Vec3 end = traceEnd(player, eye);
        Object[] a = BOAT_RAY_TRACE.answer(WorldBridge1122.wrap(level), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(eye),
                legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.mcc$of(end), true);
        return blockHit(a, end);
    }

    /** A hook's legacy hit as a block hit (a miss at the end when it found nothing or an entity); null when no hook ran. */
    private static BlockHitResult blockHit(Object[] a, Vec3 end) {
        if (a == null) return null;
        if (a[0] instanceof legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult r) {
            try {
                if (r.mcc$modern() instanceof BlockHitResult b) return b;
            } catch (RuntimeException e) {
                // a hit without usable values: a miss
            }
        }
        return BlockHitResult.miss(end, Direction.getNearest(end.x, end.y, end.z), BlockPos.containing(end));
    }

    /** The shim's Item.rayTrace: the hook's hit, or {@code fallback} when no hook ran. Values as the game's own trace. */
    public static Object[] legacyItemRayTrace(legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d from,
            legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d to, boolean liquids) {
        if (!ITEM_RAY_TRACE.listed() || IN_BOAT.get() != null || !ITEM_RAY_TRACE.active()) return null;
        return ITEM_RAY_TRACE.answer(world, from, to, liquids, !liquids, false);
    }

    /** ItemBucket.tryPlaceContainedLiquid: a hook that stands in for {@code state.getMaterial().isSolid()}. Value: the state. */
    public static final Site BUCKET_SOLID = CoremodSites.site("bucket target is solid", new Class<?>[] {STATE},
            MC + "item/ItemBucket.func_180616_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Z"
                    + "#replace:func_76220_a()Z").returns(boolean.class);

    /** {@link #BUCKET_SOLID} in the shim: the hook's answer, or {@code solid}. */
    public static boolean bucketSolid(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, boolean solid) {
        if (!BUCKET_SOLID.listed() || state == null || !BUCKET_SOLID.active()) return solid;
        Object[] a = BUCKET_SOLID.answer(state);
        return a != null && a[0] instanceof Boolean b ? b : solid;
    }

    /**
     * {@link #BUCKET_SOLID} in BucketItem.emptyContents: 1.21 asks {@code canBeReplaced(fluid)}, which is "replaceable or not solid"; the hook answers the
     * "solid" half.
     */
    public static boolean bucketReplaces(net.minecraft.world.level.block.state.BlockState state, boolean value) {
        if (!BUCKET_SOLID.listed() || !BUCKET_SOLID.active()) return value;
        Object[] a = BUCKET_SOLID.answer(StatesBridge1122.toLegacy(state));
        return a != null && a[0] instanceof Boolean solid ? state.canBeReplaced() || !solid : value;
    }

    /** ItemSlab.onItemUse, after the empty-stack check: false fails the use. Values: world, clicked position, clicked side, the stack. */
    public static final Site SLAB_USE = CoremodSites.site("slab item used", new Class<?>[] {WORLD, BLOCK_POS, FACING, ITEM_STACK},
            MC + "item/ItemSlab.func_180614_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/util/EnumHand;Lnet/minecraft/util/EnumFacing;FFF)Lnet/minecraft/util/EnumActionResult;#after:ifne",
            // Forge's class: the same place, after the canPlayerEdit test, which javac compiled there as ifeq (jump to a FAIL at the end)
            MC + "item/ItemSlab.func_180614_a(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;"
                    + "Lnet/minecraft/util/EnumHand;Lnet/minecraft/util/EnumFacing;FFF)Lnet/minecraft/util/EnumActionResult;#after:ifeq").returns(boolean.class);

    public static boolean slabUseAllowed(Object world, Object pos, Object facing, Object stack) {
        if (!SLAB_USE.listed() || !SLAB_USE.active()) return true;
        Object[] a = SLAB_USE.answer(world, pos, facing, stack);
        return a == null || !Boolean.FALSE.equals(a[0]);
    }

    /** {@link #SLAB_USE} for a slab block item of the game. */
    public static boolean slabUseAllowed(net.minecraft.world.item.context.UseOnContext context) {
        if (!SLAB_USE.listed() || context.getLevel() == null || !SLAB_USE.active()) return true;
        return slabUseAllowed(WorldBridge1122.wrap(context.getLevel()), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(context.getClickedPos()),
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(context.getClickedFace()), Stacks1122.view(context.getItemInHand()));
    }

    // ---- blocks and tile entities

    /** TileEntityEndPortal.shouldRenderFace: the hook answers whether a face is drawn. Value: the face. */
    public static final Site END_PORTAL_FACE = CoremodSites.site("end portal face drawn", new Class<?>[] {FACING},
            MC + "tileentity/TileEntityEndPortal.func_184313_a(Lnet/minecraft/util/EnumFacing;)Z#const:1").returns(boolean.class);

    /** {@link #END_PORTAL_FACE}: the hook's answer, or null when no hook ran. */
    public static Boolean endPortalFace(Object legacyFacing) {
        if (!END_PORTAL_FACE.listed() || legacyFacing == null || !END_PORTAL_FACE.active()) return null;
        Object[] a = END_PORTAL_FACE.answer(legacyFacing);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    public static Boolean endPortalFace(Direction face) {
        if (!END_PORTAL_FACE.listed()) return null;
        return endPortalFace(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(face));
    }

    // ---- damage

    /** DamageSource.causePlayerDamage, first thing: a hook that answers a source (not null) is the player's damage source. Value: the player. */
    public static final Site PLAYER_DAMAGE_SOURCE = CoremodSites.site("player attack damage source", new Class<?>[] {PLAYER},
            MC + "util/DamageSource.func_76365_a(Lnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/util/DamageSource;#head").returns(DAMAGE);

    /** Set while a hook makes the source (the hook may ask for the player's plain source, which must not call it again). */
    private static final ThreadLocal<Boolean> IN_PLAYER_DAMAGE = new ThreadLocal<>();

    /** {@link #PLAYER_DAMAGE_SOURCE} in the shim: the hook's source, or null for the plain one. */
    public static legacyconnector.v1_12_2.net.minecraft.util.DamageSource playerDamage(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        if (!PLAYER_DAMAGE_SOURCE.listed() || player == null || IN_PLAYER_DAMAGE.get() != null || !PLAYER_DAMAGE_SOURCE.active()) return null;
        IN_PLAYER_DAMAGE.set(Boolean.TRUE);
        try {
            Object[] a = PLAYER_DAMAGE_SOURCE.answer(player);
            return a != null && a[0] instanceof legacyconnector.v1_12_2.net.minecraft.util.DamageSource s ? s : null;
        } finally {
            IN_PLAYER_DAMAGE.remove();
        }
    }

    /** {@link #PLAYER_DAMAGE_SOURCE} in DamageSources.playerAttack: the hook's source as a modern one, or null for the game's own. */
    public static net.minecraft.world.damagesource.DamageSource playerDamage(Player player) {
        if (!PLAYER_DAMAGE_SOURCE.listed() || player == null || IN_PLAYER_DAMAGE.get() != null || !PLAYER_DAMAGE_SOURCE.active()) return null;
        if (!(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer legacy)) return null;
        IN_PLAYER_DAMAGE.set(Boolean.TRUE);
        try {
            Object[] a = PLAYER_DAMAGE_SOURCE.answer(legacy);
            // made inside the guard: the modern source of a legacy "player" source is the game's playerAttack again
            return a != null && a[0] instanceof legacyconnector.v1_12_2.net.minecraft.util.DamageSource s ? s.mcc$modern(player.level()) : null;
        } catch (RuntimeException e) {
            return null;
        } finally {
            IN_PLAYER_DAMAGE.remove();
        }
    }

    // ---- server and world

    /** HttpUtil.getSuitableLanPort: the hook answers the port the LAN server tries first (0: any free port). */
    public static final Site LAN_PORT = CoremodSites.site("LAN server port", new Class<?>[0], MC + "util/HttpUtil.func_76181_a()I#const:0").returns(int.class).plain();

    public static int lanPort(int value) {
        if (!LAN_PORT.listed() || !LAN_PORT.active()) return value;
        return LAN_PORT.replace(null) instanceof Number n && n.intValue() >= 0 && n.intValue() <= 65535 ? n.intValue() : value;
    }

    /** WorldProviderHell.generateLightBrightnessTable, first thing: true leaves the Nether's table out (the shim's provider; the client lightmap has its own site). */
    public static final Site NETHER_TABLE = CoremodSites.site("Nether brightness table (legacy provider)", new Class<?>[0],
            MC + "world/WorldProviderHell.func_76556_a()V#head").returns(boolean.class);

    public static boolean netherTableLeftOut() {
        return NETHER_TABLE.listed() && NETHER_TABLE.active() && NETHER_TABLE.cancels();
    }

    /** Biome.getIdForBiome, first thing: the hook answers the numeric id. Value: the biome. */
    public static final Site BIOME_ID = CoremodSites.site("numeric biome id", new Class<?>[] {BIOME},
            MC + "world/biome/Biome.func_185362_a(Lnet/minecraft/world/biome/Biome;)I#head").returns(int.class);

    /** Set while a hook answers (a hook asks the plain method for biomes it does not handle). */
    private static final ThreadLocal<Boolean> IN_BIOME_ID = new ThreadLocal<>();

    /** {@link #BIOME_ID}: the hook's id, or null for the plain one. */
    public static Integer biomeId(Object biome) {
        if (!BIOME_ID.listed() || biome == null || IN_BIOME_ID.get() != null || !BIOME_ID.active()) return null;
        IN_BIOME_ID.set(Boolean.TRUE);
        try {
            Object[] a = BIOME_ID.answer(biome);
            return a != null && a[0] instanceof Integer i ? i : null;
        } finally {
            IN_BIOME_ID.remove();
        }
    }

    // ---- world generation

    /** WorldGenDungeons.generate, after the spawner is set up (before {@code return true}). Values: world, spawner position, random. */
    public static final Site DUNGEON_SPAWNER = CoremodSites.site("dungeon spawner placed", new Class<?>[] {WORLD, BLOCK_POS, Random.class},
            MC + "world/gen/feature/WorldGenDungeons.func_180709_b(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;)Z"
                    + "#after:invokeinterface org/apache/logging/log4j/Logger.error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V").returns(void.class);

    public static void dungeonSpawner(net.minecraft.world.level.WorldGenLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!DUNGEON_SPAWNER.listed() || !DUNGEON_SPAWNER.active()) return;
        try (var step = WorldBridge1122.generation(level)) {
            DUNGEON_SPAWNER.fire(step.world(), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos.immutable()), new Random(random.nextLong()));
        }
    }

    /** StructureOceanMonumentPieces.MonumentCoreRoom.addComponentParts, after its first box. Values: world, random, the generation box, the room. */
    public static final Site MONUMENT_CORE_ROOM = CoremodSites.site("ocean monument core room built", new Class<?>[] {WORLD, Random.class, STRUCTURE_BOX, CORE_ROOM},
            MC + "world/gen/structure/StructureOceanMonumentPieces$MonumentCoreRoom.func_74875_a(Lnet/minecraft/world/World;Ljava/util/Random;"
                    + "Lnet/minecraft/world/gen/structure/StructureBoundingBox;)Z#after:invokevirtual net/minecraft/world/gen/structure/StructureOceanMonumentPieces$MonumentCoreRoom"
                    + ".func_175804_a(Lnet/minecraft/world/World;Lnet/minecraft/world/gen/structure/StructureBoundingBox;IIIIIILnet/minecraft/block/state/IBlockState;"
                    + "Lnet/minecraft/block/state/IBlockState;Z)V").returns(void.class);

    public static void monumentCoreRoom(net.minecraft.world.level.levelgen.structure.StructurePiece room, net.minecraft.world.level.WorldGenLevel level,
            net.minecraft.world.level.levelgen.structure.BoundingBox box) {
        if (!MONUMENT_CORE_ROOM.listed() || !MONUMENT_CORE_ROOM.active()) return;
        try (var step = WorldBridge1122.generation(level)) {
            var b = room.getBoundingBox();
            // seeded by the room, not drawn from the generation random (the rest of the room keeps its rolls)
            Random random = new Random(level.getSeed() ^ Mth.getSeed(b.minX(), b.minY(), b.minZ()));
            MONUMENT_CORE_ROOM.fire(step.world(), random,
                    new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()),
                    new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureOceanMonumentPieces.MonumentCoreRoom(room));
        }
    }

    /** StructureStart.generateStructure: a hook that stands in for {@code component.addComponentParts(world, random, box)}. Values: component, world, random, box. */
    public static final Site COMPONENT_PARTS = CoremodSites.site("structure piece built", new Class<?>[] {COMPONENT, WORLD, Random.class, STRUCTURE_BOX},
            MC + "world/gen/structure/StructureStart.func_75068_a(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/world/gen/structure/StructureBoundingBox;)V"
                    + "#replace:func_74875_a(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/world/gen/structure/StructureBoundingBox;)Z").returns(boolean.class);

    /** {@link #COMPONENT_PARTS}: the hook's answer, or null when no hook ran (the piece then builds itself). */
    public static Boolean componentParts(Object component, Object world, Random random, Object box) {
        if (!COMPONENT_PARTS.listed() || !COMPONENT_PARTS.active()) return null;
        Object[] a = COMPONENT_PARTS.answer(component, world, random, box);
        return a != null && a[0] instanceof Boolean b ? b : null;
    }

    // ---- loot

    /** EnchantRandomly.apply: a hook that carries the whole function out. Values: the stack, the random, the function's enchantment list, its logger. */
    public static final Site ENCHANT_RANDOMLY = CoremodSites.site("loot: enchant randomly (whole function)",
            new Class<?>[] {ITEM_STACK, Random.class, List.class, org.apache.logging.log4j.Logger.class},
            MC + "world/storage/loot/functions/EnchantRandomly.func_186553_a(Lnet/minecraft/item/ItemStack;Ljava/util/Random;"
                    + "Lnet/minecraft/world/storage/loot/LootContext;)Lnet/minecraft/item/ItemStack;#replace:size()I").returns(ITEM_STACK);

    private static final org.apache.logging.log4j.Logger LOOT_LOG = org.apache.logging.log4j.LogManager.getLogger("LegacyConnector/EnchantRandomly");

    /** {@link #ENCHANT_RANDOMLY} in the shim: the hook's stack, or null when no hook ran. */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemStack enchantRandomly(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack, Random random,
            List<?> enchantments) {
        if (!ENCHANT_RANDOMLY.listed() || !ENCHANT_RANDOMLY.active()) return null;
        Object[] a = ENCHANT_RANDOMLY.answer(stack, random, enchantments, LOOT_LOG);
        return a != null && a[0] instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s ? s : null;
    }

    /** {@link #ENCHANT_RANDOMLY} in the game's loot function: the hook's stack, or null for the game's own. An empty choice means every enchantment (as in 1.12). */
    public static net.minecraft.world.item.ItemStack enchantRandomly(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.storage.loot.LootContext context,
            java.util.Optional<net.minecraft.core.HolderSet<net.minecraft.world.item.enchantment.Enchantment>> options) {
        if (!ENCHANT_RANDOMLY.listed() || !ENCHANT_RANDOMLY.active()) return null;
        List<legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment> legacy = new ArrayList<>();
        if (options != null && options.isPresent()) {
            for (Holder<net.minecraft.world.item.enchantment.Enchantment> h : options.get()) {
                var e = legacyEnchantment(h);
                if (e != null) legacy.add(e);
            }
            if (legacy.isEmpty()) return null; // none of them has a 1.12 counterpart: the game's own choice
        }
        try {
            var result = enchantRandomly(Stacks1122.fromModern(stack), new Random(context.getRandom().nextLong()), legacy);
            return result == null ? null : Stacks1122.toModern(result);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The legacy enchantment of a game enchantment (by registry name), or null. */
    private static legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment legacyEnchantment(Holder<net.minecraft.world.item.enchantment.Enchantment> holder) {
        if (holder == null) return null;
        var key = holder.unwrapKey().orElse(null);
        return key == null ? null : legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment.getEnchantmentByLocation(key.location().toString());
    }

    // ---- advancements and functions

    private static final String ADV = MC + "advancements/";

    /** The legacy view of a modern player's advancements, or null for a player without a legacy view. */
    private static legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements advancementsOf(net.minecraft.server.level.ServerPlayer player,
            net.minecraft.server.PlayerAdvancements modern) {
        return player != null && EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP legacy
                ? new legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements(legacy, modern) : null;
    }

    /**
     * ICriterionTrigger.Listener.grantCriterion, before the criterion is granted: true from a hook keeps it from being granted. 1.21:
     * CriterionTrigger.Listener.run. Values: the player's advancements, the advancement, the criterion.
     */
    public static final Site CRITERION_GRANT = CoremodSites.site("advancement criterion about to be granted",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements.class,
                    legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.class, String.class},
            ADV + "ICriterionTrigger$Listener.func_192159_a(Lnet/minecraft/advancements/PlayerAdvancements;)V#cancel-after:getfield "
                    + "net/minecraft/advancements/ICriterionTrigger$Listener.field_192162_c Ljava/lang/String;");

    /** {@link #CRITERION_GRANT}: true when a hook keeps the criterion from being granted. */
    public static boolean criterionGrantCancelled(net.minecraft.server.PlayerAdvancements advancements, net.minecraft.server.level.ServerPlayer player,
            net.minecraft.advancements.AdvancementHolder advancement, String criterion) {
        if (!CRITERION_GRANT.active()) return false;
        var legacy = advancementsOf(player, advancements);
        return legacy != null && CRITERION_GRANT.cancels(legacy, legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.mcc$of(advancement), criterion);
    }

    /** PlayerAdvancements.grantCriterion, last thing: the hooks see the player, the advancement and its progress. 1.21: PlayerAdvancements.award. */
    public static final Site CRITERION_AWARDED = CoremodSites.site("advancement criterion granted",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class,
                    legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.class, legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementProgress.class},
            ADV + "PlayerAdvancements.func_192750_a(Lnet/minecraft/advancements/Advancement;Ljava/lang/String;)Z#after:iload 3");

    /** {@link #CRITERION_AWARDED}. */
    public static void criterionAwarded(net.minecraft.server.level.ServerPlayer player, net.minecraft.advancements.AdvancementHolder advancement,
            net.minecraft.advancements.AdvancementProgress progress) {
        if (!CRITERION_AWARDED.active() || player == null) return;
        if (EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP legacy) {
            CRITERION_AWARDED.fire(legacy, legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.mcc$of(advancement),
                    new legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementProgress(progress));
        }
    }

    /**
     * PlayerAdvancements.shouldBeVisible, in place of its rule: the hooks answer whether the advancement is shown to the player. 1.21 decides every
     * node in AdvancementVisibilityEvaluator, for the player whose tree PlayerAdvancements.updateTreeVisibility is updating. Values: the advancement,
     * the player's advancements.
     */
    public static final Site VISIBILITY = CoremodSites.site("advancement visible",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.class, legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements.class},
            ADV + "PlayerAdvancements.func_192738_c(Lnet/minecraft/advancements/Advancement;)Z#replace:func_192746_d(Lnet/minecraft/advancements/Advancement;)Z")
            .returns(boolean.class);

    /** The legacy view of the player advancements whose visibility is being evaluated on this thread. */
    private static final ThreadLocal<legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements> EVALUATING = new ThreadLocal<>();

    /** PlayerAdvancements.updateTreeVisibility: whose tree the evaluation is for (null clears). */
    public static void evaluatingFor(net.minecraft.server.PlayerAdvancements advancements, net.minecraft.server.level.ServerPlayer player) {
        if (advancements == null) EVALUATING.remove();
        else if (VISIBILITY.active() || visibilitySwapped()) EVALUATING.set(advancementsOf(player, advancements));
    }

    /**
     * Whether a coremod replaced PlayerAdvancements.shouldBeVisible and the change is applied to the shim class in place (its hook is then not a site,
     * {@code CoremodInPlaceSwaps}): the modern game asks the legacy view's shouldBeVisible, which runs the coremod's body.
     */
    public static boolean visibilitySwapped() {
        return org.kylebeep.legacyconnector.core.swap.ClassSwaps.inPlace("1.12.2", "net/minecraft/advancements/PlayerAdvancements").contains("shouldBeVisible/1");
    }

    /** {@link #VISIBILITY}: the hooks' answer for this node, or vanilla's. */
    public static boolean visible(net.minecraft.advancements.AdvancementNode node, boolean vanilla) {
        var owner = EVALUATING.get();
        if (owner == null || node == null) return vanilla;
        if (visibilitySwapped()) {
            try {
                return owner.shouldBeVisible(legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.mcc$of(node.holder()));
            } catch (RuntimeException | LinkageError e) {
                return vanilla;
            }
        }
        Object[] a = VISIBILITY.answer(legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.mcc$of(node.holder()), owner);
        return a != null && a[0] instanceof Boolean b ? b : vanilla;
    }

    /** AdvancementManager.reload, once the advancement list is built: the hooks see it. 1.21: ServerAdvancementManager.apply, last thing. */
    public static final Site ADVANCEMENTS_BUILT = CoremodSites.site("advancements built",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementList.class},
            ADV + "AdvancementManager.func_192779_a()V#after:getstatic net/minecraft/advancements/AdvancementManager.field_192784_c "
                    + "Lnet/minecraft/advancements/AdvancementList;");

    /** {@link #ADVANCEMENTS_BUILT}. */
    public static void advancementsBuilt(net.minecraft.advancements.AdvancementTree tree) {
        if (ADVANCEMENTS_BUILT.active() && tree != null) ADVANCEMENTS_BUILT.fire(new legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementList(tree));
    }

    /**
     * AdvancementManager.loadBuiltInAdvancements, as each advancement file is read: the hook reads the file itself (the reader) and answers what the
     * coremod's code at that place goes on with. An answer that is a Forge event is posted on the legacy bus there (a canceled one leaves the file
     * out), and the JSON it holds (its no-argument method answering JSON) is the file that is loaded. 1.21: ServerAdvancementManager.apply, first thing,
     * once per file the game is about to load. The hook is given the 1.12 file of a mod's advancement, the modern file of any other. Values: the
     * reader, the advancement id.
     */
    public static final Site ADVANCEMENT_FILE_READ = CoremodSites.site("advancement file read", new Class<?>[] {java.io.Reader.class,
            legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation.class}, ADV + "AdvancementManager.func_192777_a(Ljava/util/Map;)V#after:astore 11")
            .returns(Object.class);

    /**
     * AdvancementManager.reload, before the advancement list is built: the hooks see the builders by id and add, replace or remove entries. 1.21:
     * ServerAdvancementManager.apply, first thing: the map holds a view of each file the game is about to load; what a hook removed is not loaded, and
     * what it added or put in another's place is converted from 1.12 ({@link org.kylebeep.legacyconnector.v1_12_2.advancement.BuiltAdvancements1122}).
     * Values: the builders by id.
     */
    public static final Site ADVANCEMENTS_ABOUT_TO_BUILD = CoremodSites.site("advancements about to be built", new Class<?>[] {java.util.Map.class},
            ADV + "AdvancementManager.func_192779_a()V#after:putfield net/minecraft/advancements/AdvancementManager.field_193768_e Z");

    /**
     * Advancement.Builder.readFrom (the client reading the advancements the server sent), in place of DisplayInfo.read: the hook reads the display
     * (a mod's own display class, with the data its write method added). 1.21 sends its own display; the layer sends each display a mod built
     * (written by the mod's object) beside it ({@link org.kylebeep.legacyconnector.v1_12_2.advancement.AdvancementDisplays1122}) and the client reads
     * it through the hook. Values: the packet buffer.
     */
    public static final Site DISPLAY_READ = CoremodSites.site("advancement display read (client)",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer.class},
            ADV + "Advancement$Builder.func_192060_b(Lnet/minecraft/network/PacketBuffer;)Lnet/minecraft/advancements/Advancement$Builder;"
                    + "#replace:func_192295_b(Lnet/minecraft/network/PacketBuffer;)Lnet/minecraft/advancements/DisplayInfo;")
            .returns(legacyconnector.v1_12_2.net.minecraft.advancements.DisplayInfo.class);

    /**
     * AdvancementProgress.isDone, first thing: what the method returns there is whether the advancement is done (a coremod that reads requirements its own way,
     * such as negated {@code !criterion} names). 1.21: AdvancementProgress.isDone, first thing, on both sides. Values: the progress.
     */
    public static final Site ADVANCEMENT_DONE = CoremodSites.site("advancement done",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementProgress.class},
            ADV + "AdvancementProgress.func_192105_a()Z#head", ADV + "AdvancementProgress.func_192105_a()Z#after:aload 0").returns(boolean.class);

    /** {@link #ADVANCEMENT_DONE}: the hooks' answer for this progress, or null for vanilla's. */
    public static Boolean advancementDone(net.minecraft.advancements.AdvancementProgress progress) {
        if (!ADVANCEMENT_DONE.active()) return null;
        return ADVANCEMENT_DONE.answersOr(said -> said, new legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementProgress(progress));
    }

    /** {@link #ADVANCEMENT_FILE_READ} and {@link #ADVANCEMENTS_ABOUT_TO_BUILD} over the files the game is about to load (changed in place). */
    public static void advancementsAboutToLoad(java.util.Map<net.minecraft.resources.ResourceLocation, com.google.gson.JsonElement> files) {
        org.kylebeep.legacyconnector.v1_12_2.advancement.BuiltAdvancements1122.reset();
        if (ADVANCEMENT_FILE_READ.active()) {
            for (var it = files.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                String id = e.getKey().toString();
                com.google.gson.JsonObject original = org.kylebeep.legacyconnector.v1_12_2.advancement.Advancements1122.original(id);
                com.google.gson.JsonElement given = original != null ? original : e.getValue();
                Object[] a = ADVANCEMENT_FILE_READ.answer(new java.io.StringReader(given.toString()),
                        new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(e.getKey().getNamespace(), e.getKey().getPath()));
                if (a == null || a[0] == null) continue;
                if (a[0] instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event event
                        && legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) {
                    it.remove();
                    continue;
                }
                com.google.gson.JsonElement json = jsonOf(a[0]);
                if (json == null || json.equals(given)) continue;
                if (original != null && json.isJsonObject()) {
                    var b = legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.Builder.mcc$read(json.getAsJsonObject());
                    var modern = org.kylebeep.legacyconnector.v1_12_2.advancement.BuiltAdvancements1122.toModern(id, b);
                    if (modern != null) e.setValue(modern);
                } else {
                    e.setValue(json);
                }
            }
        }
        if (!ADVANCEMENTS_ABOUT_TO_BUILD.active()) return;
        java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.Builder> builders =
                new java.util.LinkedHashMap<>();
        java.util.Map<String, Object> views = new java.util.HashMap<>();
        for (var e : files.entrySet()) {
            var view = legacyconnector.v1_12_2.net.minecraft.advancements.Advancement.Builder.mcc$view(e.getValue());
            builders.put(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(e.getKey().getNamespace(), e.getKey().getPath()), view);
            views.put(e.getKey().toString(), view);
        }
        ADVANCEMENTS_ABOUT_TO_BUILD.fire(builders);
        java.util.Set<String> kept = new java.util.HashSet<>();
        for (var e : builders.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) continue;
            String id = e.getKey().toString();
            kept.add(id);
            if (views.get(id) == e.getValue()) continue;
            var modern = org.kylebeep.legacyconnector.v1_12_2.advancement.BuiltAdvancements1122.toModern(id, e.getValue());
            var key = net.minecraft.resources.ResourceLocation.tryParse(org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.ownName(id));
            if (key == null) continue;
            if (modern != null) files.put(key, modern);
            else files.remove(key);
        }
        files.keySet().removeIf(k -> !kept.contains(k.toString()));
    }

    /** The JSON an answer holds: what its public no-argument method answering JSON returns (an event that carries the file). */
    private static com.google.gson.JsonElement jsonOf(Object answer) {
        if (answer instanceof com.google.gson.JsonElement j) return j;
        for (var m : Declared.publicMethods(answer.getClass())) {
            if (m.getParameterCount() == 0 && com.google.gson.JsonElement.class.isAssignableFrom(m.getReturnType())) {
                try {
                    return (com.google.gson.JsonElement) m.invoke(answer);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /** FunctionManager.loadFunctions, after the functions are loaded: the hooks see the manager. 1.21: ServerFunctionManager.replaceLibrary, last thing. */
    public static final Site FUNCTIONS_RELOADED = CoremodSites.site("functions reloaded",
            new Class<?>[] {legacyconnector.v1_12_2.net.minecraft.advancements.FunctionManager.class}, ADV + "FunctionManager.func_193059_f()V#after:aload 0");

    /** {@link #FUNCTIONS_RELOADED}. */
    public static void functionsReloaded() {
        if (FUNCTIONS_RELOADED.active()) FUNCTIONS_RELOADED.fire(new legacyconnector.v1_12_2.net.minecraft.advancements.FunctionManager(null, null));
    }

    // ---- tag comparison (stacking)

    /**
     * NBTTagCompound.equals, in place of comparing the two tag maps: the hooks answer whether they are equal. 1.12.2 compared item stacks by their
     * tags, so this decided which stacks stack (a player head's SkullOwner, for one); 1.21 compares stacks by their components
     * (ItemStack.isSameItemSameComponents), where a head's owner is the profile component. Values: the two tag maps.
     */
    public static final Site TAG_MAPS_EQUAL = CoremodSites.site("compound tags equal", new Class<?>[] {java.util.Map.class, java.util.Map.class},
            MC + "nbt/NBTTagCompound.equals(Ljava/lang/Object;)Z#replace:entrySet()Ljava/util/Set;").returns(boolean.class);

    /** {@link #TAG_MAPS_EQUAL} for two legacy tag maps: the hooks' answer, or null when none answered. */
    public static Boolean tagMapsEqual(java.util.Map<?, ?> a, java.util.Map<?, ?> b) {
        if (!TAG_MAPS_EQUAL.active()) return null;
        Object[] r = TAG_MAPS_EQUAL.answer(a, b);
        return r != null && r[0] instanceof Boolean v ? v : null;
    }

    /**
     * {@link #TAG_MAPS_EQUAL} for two stacks 1.21 found unequal: when they are the same item and differ only in their profile component, the hooks
     * compare their 1.12 tags (the owner as SkullOwner). True when the hooks call them equal.
     */
    public static boolean sameButProfile(net.minecraft.world.item.ItemStack a, net.minecraft.world.item.ItemStack b) {
        if (!TAG_MAPS_EQUAL.active() || a.isEmpty() || b.isEmpty() || !a.is(b.getItem())) return false;
        var pa = a.get(net.minecraft.core.component.DataComponents.PROFILE);
        var pb = b.get(net.minecraft.core.component.DataComponents.PROFILE);
        if (pa == null || pb == null) return false;
        var ca = a.getComponentsPatch().forget(t -> t == net.minecraft.core.component.DataComponents.PROFILE);
        var cb = b.getComponentsPatch().forget(t -> t == net.minecraft.core.component.DataComponents.PROFILE);
        if (!ca.equals(cb)) return false;
        Boolean r = tagMapsEqual(skullTag(pa), skullTag(pb));
        return r != null && r;
    }

    /** A head's 1.12 tag map: its owner as SkullOwner. */
    private static java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.nbt.NBTBase> skullTag(net.minecraft.world.item.component.ResolvableProfile profile) {
        var owner = legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.writeGameProfile(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(),
                profile.gameProfile());
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setTag("SkullOwner", owner);
        return legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound.mcc$get$tagMap(tag);
    }

    // ---- the mods' world generators of a chunk

    /**
     * Chunk.populate, in place of GameRegistry.generateWorld (the mods' IWorldGenerators): a hook that runs stands in for the call (and calls it itself
     * when it wants them). Replayed where the layer runs every generator of a chunk, the chunks of mod dimensions; in the game's own dimensions each
     * generator runs from a placed feature of its own, with no single call to stand in for. Values: chunk x, z, world, chunk generator, chunk provider.
     */
    public static final Site GENERATORS = CoremodSites.site("mods' world generators of a chunk",
            new Class<?>[] {int.class, int.class, WORLD, legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator.class,
                    legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider.class},
            MC + "world/chunk/Chunk.func_186034_a(Lnet/minecraft/world/gen/IChunkGenerator;)V#replace:generateWorld(IILnet/minecraft/world/World;"
                    + "Lnet/minecraft/world/gen/IChunkGenerator;Lnet/minecraft/world/chunk/IChunkProvider;)V").returns(void.class);

    /** {@link #GENERATORS}: true when a hook stood in for the generators of this chunk. */
    public static boolean generatorsStoodIn(int chunkX, int chunkZ, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator generator, legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider provider) {
        return GENERATORS.listed() && GENERATORS.active() && GENERATORS.stands(chunkX, chunkZ, world, generator, provider);
    }
}
