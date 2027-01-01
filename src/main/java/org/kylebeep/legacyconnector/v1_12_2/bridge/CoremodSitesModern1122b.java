package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Places of Minecraft 1.12.2's code where coremods put hooks that change or watch vanilla behaviour, replayed at the 1.21 place (round 7, second
 * half, of {@link CoremodSites1122}): peaceful regeneration, the recipe book's slot search, boats, the elytra, enchanted books in the creative tabs
 * and particles a server world spawns; and on the client ({@link Client}) movement input, dropping items, the item-use slowdown, dismounting,
 * respawning, sprinting, boss bars, the crosshair, the jukebox party range, moving piston blocks, the options data fix and enchanted book tooltips.
 * The mixins named {@code *Modern1122bMixin} call the methods here; every place is a no-op unless the loader listed a hook for its key. Nothing here
 * knows a mod.
 */
public final class CoremodSitesModern1122b {
    private CoremodSitesModern1122b() {}

    private static final Class<?> PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class;
    private static final Class<?> ITEM_STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> BOAT = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.class;
    private static final Class<?> BOAT_STATUS = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Status.class;
    private static final Class<?> INVENTORY_PLAYER = legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.class;
    private static final Class<?> CREATIVE_TABS = legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.class;
    private static final Class<?> NON_NULL_LIST = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.class;
    private static final Class<?> WORLD_SERVER = legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class;

    private static final String MC = "net/minecraft/";
    private static final String PLAYER_UPDATE = MC + "entity/player/EntityPlayer.func_70636_d()V#";

    /** Registers the places (their class initialises on first use; the hook report counts the places that exist when the server starts). */
    public static void touch() {
        PEACEFUL_HEAL.listed();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Client.touch();
    }

    // ---- peaceful regeneration (Player.aiStep): the hooks answer an event object of their own; the game reads its cancel state and its amount

    /**
     * EntityPlayer.onLivingUpdate, the 1.0 a player heals by in peaceful difficulty: the hook answers an event; a cancelled one leaves the healing out,
     * else the event's amount (its only public float field) is healed. Value: the player. Exact key: only that constant of the method.
     */
    public static final Site PEACEFUL_HEAL = CoremodSites.site("peaceful health regeneration", new Class<?>[] {PLAYER}, "=" + PLAYER_UPDATE + "const:1");
    /**
     * EntityPlayer.onLivingUpdate, before the food level rises by 1 in peaceful difficulty: the hook answers an event; a cancelled one leaves the rise
     * out, else the event's amount (its only public int field) is added. Value: the player. Exact key: only the first such place of the method.
     */
    public static final Site PEACEFUL_HUNGER = CoremodSites.site("peaceful hunger regeneration", new Class<?>[] {PLAYER}, "=" + PLAYER_UPDATE + "after:aload 0");

    /** {@link #PEACEFUL_HEAL}: the amount to heal, or NaN when the hook cancelled the healing. */
    public static float peacefulHeal(Player player, float amount) {
        if (!PEACEFUL_HEAL.listed() || !PEACEFUL_HEAL.active()) return amount;
        try {
            Object legacy = EntityBridge1122.wrap(player);
            Object[] a = legacy == null ? null : PEACEFUL_HEAL.answer(legacy);
            Object event = a == null ? null : a[0];
            if (event == null) return amount;
            if (canceled(event)) return Float.NaN;
            Number n = eventAmount(event, float.class);
            return n == null ? amount : n.floatValue();
        } catch (RuntimeException | LinkageError e) {
            return amount;
        }
    }

    /** {@link #PEACEFUL_HUNGER}: the food points to add, or {@link Integer#MIN_VALUE} when the hook cancelled the rise. */
    public static int peacefulHunger(Player player, int amount) {
        if (!PEACEFUL_HUNGER.listed() || !PEACEFUL_HUNGER.active()) return amount;
        try {
            Object legacy = EntityBridge1122.wrap(player);
            Object[] a = legacy == null ? null : PEACEFUL_HUNGER.answer(legacy);
            Object event = a == null ? null : a[0];
            if (event == null) return amount;
            if (canceled(event)) return Integer.MIN_VALUE;
            Number n = eventAmount(event, int.class);
            return n == null ? amount : n.intValue();
        } catch (RuntimeException | LinkageError e) {
            return amount;
        }
    }

    private static boolean canceled(Object event) {
        return event instanceof legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event e && e.isCanceled();
    }

    private static final Map<Class<?>, Optional<Field>> FLOAT_AMOUNTS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Optional<Field>> INT_AMOUNTS = new ConcurrentHashMap<>();

    /** The value of the event's only public, non-final instance field of {@code type} (the amount the patched code read), or null. */
    private static Number eventAmount(Object event, Class<?> type) {
        Map<Class<?>, Optional<Field>> cache = type == float.class ? FLOAT_AMOUNTS : INT_AMOUNTS;
        Optional<Field> field = cache.computeIfAbsent(event.getClass(), c -> amountField(c, type));
        if (field.isEmpty()) return null;
        try {
            return (Number) field.get().get(event);
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    private static Optional<Field> amountField(Class<?> type, Class<?> valueType) {
        Field found = null;
        for (Class<?> c = type; c != null && c != Object.class && c != legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.class;
                c = c.getSuperclass()) {
            for (Field f : Declared.fields(c)) {
                int m = f.getModifiers();
                if (f.getType() != valueType || !Modifier.isPublic(m) || Modifier.isStatic(m) || Modifier.isFinal(m)) continue;
                if (found != null) return Optional.empty(); // two candidates: the amount is not known
                found = f;
            }
        }
        if (found != null) found.setAccessible(true);
        return Optional.ofNullable(found);
    }

    // ---- recipe book

    /**
     * ServerRecipeBookHelper.moveItemToGrid (1.21's {@code ServerPlaceRecipe.moveItemToGrid}), in place of the inventory's search for an unused stack
     * of the item: the hook answers the slot (or -1). Values: the player's inventory, the stack looked for.
     */
    public static final Site RECIPE_SLOT = CoremodSites.site("recipe book: slot of an unused stack", new Class<?>[] {INVENTORY_PLAYER, ITEM_STACK},
            MC + "util/ServerRecipeBookHelper.func_194325_a(Lnet/minecraft/inventory/Slot;Lnet/minecraft/item/ItemStack;)V#replace:func_194014_c(Lnet/minecraft/item/ItemStack;)I")
            .returns(int.class);

    /** {@link #RECIPE_SLOT}: the hook's slot, or {@link Integer#MIN_VALUE} when no hook answered (the game searches itself). */
    public static int recipeSlot(net.minecraft.world.entity.player.Inventory inventory, ItemStack stack) {
        if (!RECIPE_SLOT.listed() || !RECIPE_SLOT.active() || inventory.player == null) return Integer.MIN_VALUE;
        try {
            if (!(EntityBridge1122.wrap(inventory.player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player)) return Integer.MIN_VALUE;
            var legacyInventory = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player);
            if (legacyInventory == null) return Integer.MIN_VALUE;
            // the stack looked for is a throw-away (one per stacking index): a copy, never a live view
            Object[] a = RECIPE_SLOT.answer(legacyInventory, Stacks1122.fromModern(stack));
            if (a == null || !(a[0] instanceof Integer slot)) return Integer.MIN_VALUE;
            return slot >= -1 && slot < inventory.items.size() ? slot : Integer.MIN_VALUE;
        } catch (RuntimeException | LinkageError e) {
            return Integer.MIN_VALUE;
        }
    }

    /**
     * ServerRecipeBookHelper.getStackSize ({@code func_194324_a}), the 64 a "place as many as possible" click stops at (1.21's
     * {@code ServerPlaceRecipe.getStackSize} starts from {@link Integer#MAX_VALUE} instead): the hook answers the limit. Both constants of the method.
     */
    public static final Site RECIPE_STACK_LIMIT = CoremodSites.site("recipe book: most items per grid slot", new Class<?>[0],
            MC + "util/ServerRecipeBookHelper.func_194324_a(IZ)I#const:64", MC + "util/ServerRecipeBookHelper.func_194324_a(IZ)I#const:64@2")
            .returns(int.class).plain();

    /** {@link #RECIPE_STACK_LIMIT}: the hook's limit when it answered a positive one, else the game's value. */
    public static int recipeStackLimit(int value) {
        return limit(RECIPE_STACK_LIMIT, value);
    }

    // ---- brewing stand stack limits (1.21's slots take the container's limit, 99; 1.12 had 64)

    /** ContainerBrewingStand$Fuel.getSlotStackLimit, its 64: the hook answers the limit of the fuel slot. */
    public static final Site BREWING_FUEL_LIMIT = CoremodSites.site("brewing stand fuel slot limit", new Class<?>[0],
            MC + "inventory/ContainerBrewingStand$Fuel.func_75219_a()I#const:64").returns(int.class).plain();
    /** ContainerBrewingStand$Ingredient.getSlotStackLimit, its 64: the hook answers the limit of the ingredient slot. */
    public static final Site BREWING_INGREDIENT_LIMIT = CoremodSites.site("brewing stand ingredient slot limit", new Class<?>[0],
            MC + "inventory/ContainerBrewingStand$Ingredient.func_75219_a()I#const:64").returns(int.class).plain();
    /** TileEntityBrewingStand.getInventoryStackLimit, its 64: the hook answers the stand's stack limit. */
    public static final Site BREWING_STAND_LIMIT = CoremodSites.site("brewing stand stack limit", new Class<?>[0],
            MC + "tileentity/TileEntityBrewingStand.func_70297_j_()I#const:64").returns(int.class).plain();

    public static int brewingFuelLimit(int value) {
        return limit(BREWING_FUEL_LIMIT, value);
    }

    public static int brewingIngredientLimit(int value) {
        return limit(BREWING_INGREDIENT_LIMIT, value);
    }

    public static int brewingStandLimit(int value) {
        return limit(BREWING_STAND_LIMIT, value);
    }

    private static int limit(Site site, int value) {
        if (!site.listed() || !site.active()) return value;
        try {
            return site.replace(null) instanceof Number n && n.intValue() > 0 ? n.intValue() : value;
        } catch (RuntimeException | LinkageError e) {
            return value;
        }
    }

    // ---- boats

    /** EntityBoat.onUpdate, last thing (1.21's {@code Boat.tick}). Values: the boat, its status; the boat's out-of-control ticks are carried both ways. */
    public static final Site BOAT_UPDATED = CoremodSites.site("boat update (end)", new Class<?>[] {BOAT, BOAT_STATUS},
            MC + "entity/item/EntityBoat.func_70071_h_()V#tail").returns(void.class);

    private static final ThreadLocal<Boolean> IN_BOAT = new ThreadLocal<>();

    /** {@link #BOAT_UPDATED}: runs the hooks and answers the boat's out-of-control ticks as they left them. */
    public static float boatUpdated(net.minecraft.world.entity.vehicle.Boat boat, net.minecraft.world.entity.vehicle.Boat.Status status, float outOfControl) {
        if (!BOAT_UPDATED.listed() || IN_BOAT.get() != null || !BOAT_UPDATED.active()) return outOfControl;
        IN_BOAT.set(Boolean.TRUE);
        try {
            if (!(EntityBridge1122.wrap(boat) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat view)) return outOfControl;
            legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Status legacyStatus = null;
            if (status != null) {
                try {
                    legacyStatus = legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.Status.valueOf(status.name());
                } catch (IllegalArgumentException e) {
                    // a status 1.12 did not have: the hooks get none
                }
            }
            view.outOfControlTicks = outOfControl;
            BOAT_UPDATED.fire(view, legacyStatus);
            float after = view.outOfControlTicks;
            return Float.isNaN(after) ? outOfControl : after;
        } catch (RuntimeException | LinkageError e) {
            return outOfControl;
        } finally {
            IN_BOAT.remove();
        }
    }

    // ---- elytra

    /**
     * ItemElytra.onItemRightClick, where the chest slot is taken (1.12 failed there; 1.21's {@code ElytraItem.use} swaps): the hook answers the result.
     * SUCCESS stands for the use (the swap is left out), anything else lets the game go on. Values: the player, the held stack (a live view).
     */
    public static final Site ELYTRA_CHEST_TAKEN = CoremodSites.site("elytra used with the chest slot taken", new Class<?>[] {PLAYER, ITEM_STACK},
            MC + "item/ItemElytra.func_77659_a(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/EnumHand;)"
                    + "Lnet/minecraft/util/ActionResult;#before:aload 4").returns(legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.class);

    /** {@link #ELYTRA_CHEST_TAKEN}: true when a hook answered SUCCESS for this use. */
    public static boolean elytraChestTaken(Player player, net.minecraft.world.InteractionHand hand) {
        if (!ELYTRA_CHEST_TAKEN.listed() || !ELYTRA_CHEST_TAKEN.active()) return false;
        if (player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()) return false; // 1.12 equipped the elytra itself here
        try {
            Object legacyPlayer = EntityBridge1122.wrap(player);
            var held = Stacks1122.view(player.getItemInHand(hand));
            if (legacyPlayer == null || held.isEmpty()) return false;
            Object[] a = ELYTRA_CHEST_TAKEN.answer(legacyPlayer, held);
            if (a == null || a[0] != legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS) return false;
            Stacks1122.flushViews();
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    // ---- enchanted books in the creative tabs

    /**
     * ItemEnchantedBook.getSubItems: the hook fills the list of enchanted books a tab shows. 1.21 lists them in two generators of the ingredients tab:
     * all levels for the search tab (1.12's search tab) and the highest levels for the tab itself (1.12's tools and combat tabs). The hook's books
     * replace the game's when it lists any. Values: the tab, the list.
     */
    public static final Site BOOK_SUB_ITEMS = CoremodSites.site("enchanted books of a creative tab", new Class<?>[] {CREATIVE_TABS, NON_NULL_LIST},
            MC + "item/ItemEnchantedBook.func_150895_a(Lnet/minecraft/creativetab/CreativeTabs;Lnet/minecraft/util/NonNullList;)V#replace:"
                    + "<init>(Lnet/minecraft/enchantment/Enchantment;I)V").returns(void.class);

    /** {@link #BOOK_SUB_ITEMS}: true when the hooks' books were given to the tab (the game's own are then left out). */
    public static boolean enchantedBooks(CreativeModeTab.Output output, CreativeModeTab.TabVisibility visibility, boolean allLevels) {
        if (!BOOK_SUB_ITEMS.listed() || !BOOK_SUB_ITEMS.active()) return false;
        Set<ItemStack> books = ItemStackLinkedSet.createTypeAndComponentsSet();
        try {
            legacyconnector.v1_12_2.net.minecraft.util.NonNullList<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> list =
                    legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
            if (allLevels) {
                BOOK_SUB_ITEMS.fire(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.SEARCH, list);
            } else {
                BOOK_SUB_ITEMS.fire(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.TOOLS, list);
                BOOK_SUB_ITEMS.fire(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.COMBAT, list);
            }
            for (Object o : list) {
                if (!(o instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack legacy) || legacy.isEmpty()) continue;
                ItemStack book = Stacks1122.toModern(legacy);
                if (book.isEmpty() || !book.is(Items.ENCHANTED_BOOK)) continue;
                var stored = book.get(DataComponents.STORED_ENCHANTMENTS);
                if (stored == null || stored.isEmpty()) continue;
                books.add(book.copyWithCount(1)); // a tab takes single stacks, each once
            }
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        if (books.isEmpty()) return false;
        for (ItemStack book : books) output.accept(book, visibility);
        return true;
    }

    // ---- particles of a server world

    /**
     * ServerWorldEventHandler.spawnParticle, last thing: a particle a server world spawned (1.12 drew nothing for it; hooks send it to the players).
     * Values: the world, the particle id, "ignore range", position, speed, parameters. Called by the shim world for its server worlds.
     */
    public static final Site SERVER_PARTICLE = CoremodSites.site("particle spawned by a server world",
            new Class<?>[] {WORLD_SERVER, int.class, boolean.class, double.class, double.class, double.class, double.class, double.class, double.class, int[].class},
            MC + "world/ServerWorldEventHandler.func_180442_a(IZDDDDDD[I)V#tail").returns(void.class);

    private static final ThreadLocal<Boolean> IN_PARTICLE = new ThreadLocal<>();

    /** {@link #SERVER_PARTICLE}: for a legacy server world's {@code spawnParticle} (not the always-visible kind). */
    public static void serverParticle(legacyconnector.v1_12_2.net.minecraft.world.World world, int id, boolean ignoreRange, double x, double y, double z,
            double xSpeed, double ySpeed, double zSpeed, int[] parameters) {
        if (!SERVER_PARTICLE.listed() || !(world instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer server) || IN_PARTICLE.get() != null
                || !SERVER_PARTICLE.active()) return;
        IN_PARTICLE.set(Boolean.TRUE);
        try {
            SERVER_PARTICLE.fire(server, id, ignoreRange, x, y, z, xSpeed, ySpeed, zSpeed, parameters == null ? new int[0] : parameters);
        } catch (RuntimeException | LinkageError e) {
            // a hook that cannot send the particle: nothing is sent, as without it
        } finally {
            IN_PARTICLE.remove();
        }
    }

    /** The client places (their class is initialised on the client only: it names client classes). */
    public static final class Client {
        private Client() {}

        private static final Class<?> PLAYER_SP = legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP.class;
        private static final Class<?> TILE_PISTON = legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston.class;
        private static final Class<?> NBT = legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound.class;
        private static final String MOVE_INPUT = "=" + MC + "util/MovementInputFromOptions.func_78898_a()V#";
        private static final String SP = MC + "client/entity/EntityPlayerSP.";

        static void touch() {
            STRAFE_LEFT.listed();
        }

        // ---- movement input (1.21's KeyboardInput.tick)

        /**
         * MovementInputFromOptions.updatePlayerMoveState, the 1 the strafe moves by for the left key: the hook answers it. Exact key: the first patched
         * constant of the method (the coremods that patch the forward keys too list theirs first, under other keys of the same constant).
         */
        public static final Site STRAFE_LEFT = CoremodSites.site("strafe step of the left key", new Class<?>[0], MOVE_INPUT + "const:1").returns(float.class).plain();
        /** The same method, the 1 the strafe moves back by for the right key. Exact key: the second patched constant. */
        public static final Site STRAFE_RIGHT = CoremodSites.site("strafe step of the right key", new Class<?>[0], MOVE_INPUT + "const:1@2").returns(float.class).plain();

        /** The strafe impulse after the hooks: 1.12 added the left key's step and took the right key's away. */
        public static float strafe(boolean left, boolean right, float value) {
            boolean l = STRAFE_LEFT.listed() && STRAFE_LEFT.active(), r = STRAFE_RIGHT.listed() && STRAFE_RIGHT.active();
            if (!l && !r) return value;
            float leftStep = left ? (l ? step(STRAFE_LEFT) : 1.0F) : 0.0F;
            float rightStep = right ? (r ? step(STRAFE_RIGHT) : 1.0F) : 0.0F;
            return leftStep - rightStep;
        }

        private static float step(Site site) {
            try {
                return site.replace(null) instanceof Number n ? n.floatValue() : 1.0F;
            } catch (RuntimeException | LinkageError e) {
                return 1.0F;
            }
        }

        // ---- the local player (1.21's LocalPlayer)

        /** EntityPlayerSP.dropItem, in place of the drop packet: a hook that ran sends (or keeps) it itself. Value: "drop the whole stack". */
        public static final Site DROP = CoremodSites.site("drop key (client)", new Class<?>[] {boolean.class},
                SP + "func_71040_bB(Z)Lnet/minecraft/entity/item/EntityItem;#replace:<init>(Lnet/minecraft/network/play/client/CPacketPlayerDigging$Action;"
                        + "Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)V").returns(void.class);

        /** {@link #DROP}: true when a hook stood in for the drop (the game's own drop, which also empties the slot on the client, is left out). */
        public static boolean dropTaken(boolean fullStack) {
            if (!DROP.listed() || !DROP.active()) return false;
            try {
                return DROP.stands(fullStack);
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }

        /** EntityPlayerSP.onLivingUpdate, in place of {@code isHandActive()} where using an item slows the movement: the hook answers it. Value: the player. */
        public static final Site USE_SLOWED = CoremodSites.site("item use slows the movement (client)", new Class<?>[] {PLAYER_SP},
                SP + "func_70636_d()V#replace:func_184587_cr()Z").returns(boolean.class);

        public static boolean useSlowed(net.minecraft.client.player.LocalPlayer player, boolean value) {
            if (!USE_SLOWED.listed() || !USE_SLOWED.active()) return value;
            try {
                Object legacy = EntityBridge1122.wrap(player);
                Object[] a = legacy == null ? null : USE_SLOWED.answer(legacy);
                return a != null && a[0] instanceof Boolean b ? b : value;
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }

        /** EntityPlayerSP.onUpdate, the sneak flag of the riding input packet (it makes the server dismount the player): the hook answers it. */
        public static final Site DISMOUNT = CoremodSites.site("dismount flag of the riding input (client)", new Class<?>[0],
                SP + "func_70071_h_()V#before:invokespecial net/minecraft/network/play/client/CPacketInput.<init>(FFZZ)V").returns(boolean.class);

        public static boolean dismount(boolean value) {
            if (!DISMOUNT.listed() || !DISMOUNT.active()) return value;
            try {
                Object[] a = DISMOUNT.answer();
                return a != null && a[0] instanceof Boolean b ? b : value;
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }

        /** EntityPlayerSP.respawnPlayer, first thing. Value: the player. */
        public static final Site RESPAWN = CoremodSites.site("local player respawns", new Class<?>[] {PLAYER_SP}, SP + "func_71004_bE()V#after:aload 0")
                .returns(void.class);

        public static void respawning(net.minecraft.client.player.LocalPlayer player) {
            if (!RESPAWN.listed() || !RESPAWN.active()) return;
            try {
                Object legacy = EntityBridge1122.wrap(player);
                if (legacy != null) RESPAWN.fire(legacy);
            } catch (RuntimeException | LinkageError e) {
                // the respawn goes on
            }
        }

        /** EntityPlayerSP.setSprinting, the value handed on: the hook answers it. Values: the player, the value. */
        public static final Site SPRINT = CoremodSites.site("sprinting set (client)", new Class<?>[] {PLAYER_SP, boolean.class}, SP + "func_70031_b(Z)V#after:iload 1")
                .returns(boolean.class);

        /** {@link #SPRINT}, for the local player only (1.21's LocalPlayer has no setSprinting of its own: the place is LivingEntity's). */
        public static boolean sprinting(net.minecraft.world.entity.LivingEntity entity, boolean value) {
            if (!SPRINT.listed() || !(entity instanceof net.minecraft.client.player.LocalPlayer) || !SPRINT.active()) return value;
            try {
                Object legacy = EntityBridge1122.wrap(entity);
                return legacy == null ? value : Boolean.TRUE.equals(SPRINT.modify(1, legacy, value));
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }

        // ---- the HUD

        /** GuiBossOverlay.renderBossHealth, before each next bar (and after the last): the height the bars reached. Value: that height. */
        public static final Site BOSS_BARS = CoremodSites.site("boss bars drawn down to a height", new Class<?>[] {int.class},
                MC + "client/gui/GuiBossOverlay.func_184051_a()V#after:aload 4").returns(void.class);

        public static void bossBars(int height) {
            if (!BOSS_BARS.listed() || !BOSS_BARS.active()) return;
            try {
                BOSS_BARS.fire(height);
            } catch (RuntimeException | LinkageError e) {
                // the bars are drawn as they are
            }
        }

        /** GuiIngame.renderAttackIndicator, in place of the camera mode the crosshair is drawn in (0: first person, drawn): the hook answers it. */
        public static final Site CROSSHAIR = CoremodSites.site("crosshair camera mode", new Class<?>[0],
                MC + "client/gui/GuiIngame.func_184045_a(FLnet/minecraft/client/gui/ScaledResolution;)V#before:ifeq").returns(int.class).plain();

        /** {@link #CROSSHAIR}: whether the crosshair is drawn as in first person. */
        public static boolean crosshairFirstPerson(boolean value) {
            if (!CROSSHAIR.listed() || !CROSSHAIR.active()) return value;
            try {
                Object[] a = CROSSHAIR.answer();
                return a != null && a[0] instanceof Number n ? n.intValue() == 0 : value;
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }

        // ---- world rendering

        /** RenderGlobal.setPartying, the 3.0 around a playing jukebox in which mobs dance: the hook answers the distance. */
        public static final Site PARTY_RANGE = CoremodSites.site("jukebox party range", new Class<?>[0],
                MC + "client/renderer/RenderGlobal.func_193054_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Z)V#const:3.0").returns(double.class).plain();

        public static double partyRange(double value) {
            if (!PARTY_RANGE.listed() || !PARTY_RANGE.active()) return value;
            try {
                return PARTY_RANGE.replace(null) instanceof Number n && n.doubleValue() >= 0.0 ? n.doubleValue() : value;
            } catch (RuntimeException | LinkageError e) {
                return value;
            }
        }

        /**
         * TileEntityPistonRenderer.render, first thing: true when a hook drew the moving block itself (the game's drawing is left out). Values: the
         * moving piston tile, x, y, z (0: the hook draws in a world render context at the block), partial tick.
         */
        public static final Site PISTON_DRAW = CoremodSites.site("moving piston block drawn by a hook", new Class<?>[] {TILE_PISTON, double.class, double.class,
                double.class, float.class}, MC + "client/renderer/tileentity/TileEntityPistonRenderer.func_192841_a(Lnet/minecraft/tileentity/TileEntityPiston;DDDFIF)V"
                        + "#head-cancel").returns(boolean.class);

        public static boolean pistonDrawn(net.minecraft.world.level.block.piston.PistonMovingBlockEntity be, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose,
                net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
            if (!PISTON_DRAW.listed() || be.getLevel() == null || !PISTON_DRAW.active()) return false;
            legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston piston;
            try {
                if (!(TileViews1122.view(WorldBridge1122.wrap(be.getLevel()), be) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityPiston p)) return false;
                piston = p;
                var dispatcher = legacyconnector.v1_12_2.net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher.instance;
                if (dispatcher.renderEngine == null) dispatcher.renderEngine = legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager.mcc$instance();
                if (dispatcher.world == null) {
                    // no legacy renderer prepared the dispatcher this frame yet: hooks that draw through it read the world and the viewer
                    var mc = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
                    dispatcher.prepare(piston.getWorld(), dispatcher.renderEngine, null, mc == null ? null : mc.getRenderViewEntity(), null, partialTick);
                }
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, buffers, light, overlay);
            try {
                legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(
                        legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >>> 16);
                return PISTON_DRAW.cancels(piston, 0.0D, 0.0D, 0.0D, partialTick);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.failed();
                return false;
            } finally {
                legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
            }
        }

        // ---- options

        /** GameSettings.dataFix, first thing: hooks fix the options file's tag in place (a live view). Value: the tag. */
        public static final Site OPTIONS_FIX = CoremodSites.site("options file data fix", new Class<?>[] {NBT},
                MC + "client/settings/GameSettings.func_189988_a(Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/nbt/NBTTagCompound;#head").returns(void.class);

        public static void optionsFix(net.minecraft.nbt.CompoundTag tag) {
            if (!OPTIONS_FIX.listed() || tag == null || !OPTIONS_FIX.active()) return;
            try {
                OPTIONS_FIX.fire(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag));
            } catch (RuntimeException | LinkageError e) {
                // the options load as they are
            }
        }

        // ---- enchanted book tooltip

        /**
         * ItemEnchantedBook.addInformation, in place of the list of the book's enchantments: the hook writes the lines. Values: 0, the book, the lines,
         * true (a book).
         */
        public static final Site BOOK_TOOLTIP = CoremodSites.site("enchanted book tooltip lines", new Class<?>[] {int.class, ITEM_STACK, java.util.List.class, boolean.class},
                MC + "item/ItemEnchantedBook.func_77624_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Ljava/util/List;"
                        + "Lnet/minecraft/client/util/ITooltipFlag;)V#replace:func_74765_d(Ljava/lang/String;)S").returns(void.class);

        /** {@link #BOOK_TOOLTIP}: true when a hook wrote the enchantment lines of this book (the game's own are then left out). */
        public static boolean bookTooltip(ItemStack stack, java.util.function.Consumer<net.minecraft.network.chat.Component> out) {
            if (!BOOK_TOOLTIP.listed() || !stack.is(Items.ENCHANTED_BOOK) || !BOOK_TOOLTIP.active()) return false;
            try {
                java.util.List<String> lines = new java.util.ArrayList<>();
                // tooltips are built every frame: a copy, never a live view
                if (!BOOK_TOOLTIP.stands(0, Stacks1122.fromModern(stack), lines, true)) return false;
                for (String line : lines) if (line != null) out.accept(Stacks1122.legacyText(line));
                return true;
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        }
    }
}
