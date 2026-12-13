package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBase;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITasks;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** MOD-SPECIFIC: runtime side of the AbyssalCraft fixes ({@code loader/.../compat/ports/AbyssalCraftFixes}). */
public final class AbyssalCraftHooks {
    private static final String MOD = "com.shinoow.abyssalcraft.";
    /** Sacthoth's tracking range (registerEntityWithEgg(..., 80, 3, true)). */
    private static final double SACTHOTH_RANGE = 80.0D;

    private AbyssalCraftHooks() {}

    // ------------------------------------------------------------------ Sacthoth

    /**
     * EntitySacthoth.attackEntityFrom: the immunity line ("Sacthoth: ...") goes from the server to every player within his tracking range and
     * to the attacker. 1.7.10 printed it on the client only, so the explosion line never showed.
     */
    public static void sacthothText(String key, Object self, DamageSource source) {
        if (!(self instanceof Entity sacthoth)) return;
        World world = Entity.mcc$get$worldObj(sacthoth);
        if (world == null || world.isRemote) return;
        var message = new ChatComponentText("Sacthoth: ").appendSibling(new ChatComponentTranslation(key));
        Entity attacker = source == null ? null : source.getEntity();
        boolean attackerTold = false;
        for (Object o : World.mcc$get$playerEntities(world)) {
            if (!(o instanceof EntityPlayer player)) continue;
            if (player == attacker || player.getDistanceSqToEntity(sacthoth) <= SACTHOTH_RANGE * SACTHOTH_RANGE) {
                player.addChatMessage(message);
                if (player == attacker) attackerTold = true;
            }
        }
        if (!attackerTold && attacker instanceof EntityPlayer player) player.addChatMessage(message);
    }

    // ------------------------------------------------------------------ Remnant

    private static final Map<Object, EntityAIBase> REMNANT_TARGET = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * EntityRemnant: an angry remnant added a new nearest-target task on every tick (2400 of them per anger). It keeps one: the first, or a
     * new one when the class it targets changed.
     */
    public static void remnantAddTarget(EntityAITasks tasks, int priority, EntityAIBase task, Object remnant) {
        EntityAIBase old = REMNANT_TARGET.get(remnant);
        if (old != null && targetClass(old) == targetClass(task)) return;
        if (old != null) tasks.removeTask(old);
        REMNANT_TARGET.put(remnant, task);
        tasks.addTask(priority, task);
    }

    /** EntityRemnant calming down: removes the target task it really added (1.7.10 removed a fresh instance, which removed nothing). */
    public static void remnantRemoveTarget(EntityAITasks tasks, EntityAIBase ignored, Object remnant) {
        EntityAIBase old = REMNANT_TARGET.remove(remnant);
        if (old != null) tasks.removeTask(old);
    }

    private static Object targetClass(EntityAIBase task) {
        try {
            return Reflect.get(task, "targetClass");
        } catch (RuntimeException e) {
            return task.getClass();
        }
    }

    // ------------------------------------------------------------------ Coralium arrow

    private static volatile boolean arrowListener;

    /** EntityCoraliumArrow.onUpdate: the arrow moves once per tick (the vanilla pass); its plague comes from the damage listener. */
    public static void coraliumArrowTick() {
        if (arrowListener) return;
        synchronized (AbyssalCraftHooks.class) {
            if (arrowListener) return;
            arrowListener = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(AbyssalCraftHooks::coraliumArrowHit);
        }
    }

    private static void coraliumArrowHit(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        var direct = e.getSource().getDirectEntity();
        if (direct == null || e.getEntity().level().isClientSide()) return;
        Object arrow = org.kylepitcock.legacyconnector.v1_7_10.bridge.EntityBridge.knownView(direct);
        if (arrow == null || !arrow.getClass().getName().equals(MOD + "common.entity.EntityCoraliumArrow")) return;
        if (!(org.kylepitcock.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(e.getEntity()) instanceof EntityLivingBase victim)) return;
        try {
            ClassLoader loader = arrow.getClass().getClassLoader();
            Method coralium = loader.loadClass(MOD + "common.util.EntityUtil").getMethod("isEntityCoralium", EntityLivingBase.class);
            if ((Boolean) coralium.invoke(null, victim)) return;
            Object potion = loader.loadClass(MOD + "AbyssalCraft").getField("Cplague").get(null);
            int id = potion.getClass().getField("id").getInt(potion);
            victim.addPotionEffect(new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(id, 100));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            // AbyssalCraft without these members: no plague
        }
    }

    // ------------------------------------------------------------------ Crystallizer

    /** TileEntityCrystallizer.canCrystallize: both outputs must take their result (same item, damage and tags, within the stack limit). */
    public static boolean crystallizerCanRun(Object tile) {
        ItemStack[] slots = (ItemStack[]) Reflect.get(tile, "crystallizerItemStacks");
        if (slots == null || slots.length < 4 || slots[0] == null) return false;
        ItemStack[] out = crystallizerResult(tile, slots[0]);
        if (out == null || out.length == 0 || out[0] == null) return false;
        int limit = ((IInventory) tile).getInventoryStackLimit();
        return fits(slots[2], out[0], limit) && fits(slots[3], out.length > 1 ? out[1] : null, limit);
    }

    private static boolean fits(ItemStack slot, ItemStack add, int limit) {
        if (add == null || slot == null) return true;
        if (!slot.isItemEqual(add) || !ItemStack.areItemStackTagsEqual(slot, add)) return false;
        int sum = ItemStack.mcc$get$stackSize(slot) + ItemStack.mcc$get$stackSize(add);
        return sum <= limit && sum <= slot.getMaxStackSize();
    }

    private static ItemStack[] crystallizerResult(Object tile, ItemStack input) {
        try {
            Class<?> recipes = tile.getClass().getClassLoader().loadClass(MOD + "api.recipe.CrystallizerRecipes");
            Object instance = recipes.getMethod("instance").invoke(null);
            return (ItemStack[]) recipes.getMethod("getCrystallizationResult", ItemStack.class).invoke(instance, input);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static boolean crystallizerFuel(Object container, ItemStack stack) {
        try {
            return (Boolean) container.getClass().getClassLoader().loadClass(MOD + "common.blocks.tile.TileEntityCrystallizer")
                    .getMethod("isItemFuel", ItemStack.class).invoke(null, stack);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** ContainerCrystallizer.transferStackInSlot with its four machine slots (1.7.10 used the furnace's three: slot 3 counted as the player's). */
    public static ItemStack crystallizerTransfer(Object container, EntityPlayer player, int index) {
        return transfer((Container) container, player, index, 4, 2, (i, stack) -> i == 0 ? crystallizerResult(container, stack) != null
                : crystallizerFuel(container, stack));
    }

    /** ContainerMaterializer.transferStackInSlot with its 20 machine slots (bag, Necronomicon, 18 outputs; 1.7.10 used the furnace's numbers). */
    public static ItemStack materializerTransfer(Object container, EntityPlayer player, int index) {
        Container c = (Container) container;
        return transfer(c, player, index, 20, 2, (i, stack) -> c.getSlot(i).isItemValid(stack));
    }

    private interface Accepts {
        boolean test(int slot, ItemStack stack);
    }

    /**
     * A machine's shift-click: machine slots {@code [0, machine)}, of which {@code [firstOutput, machine)} are outputs, then the player's 27 + 9
     * slots. Outputs and inputs go to the player; the player's stacks go to the first input that accepts them, else between inventory and hotbar.
     */
    private static ItemStack transfer(Container c, EntityPlayer player, int index, int machine, int firstOutput, Accepts accepts) {
        if (index < 0 || index >= c.inventorySlots.size()) return null;
        Slot slot = (Slot) c.inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) return null;
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        int inventoryEnd = machine + 27, end = machine + 36;
        if (index >= firstOutput && index < machine) {
            if (!merge(c, stack, machine, end, true)) return null;
            slot.onSlotChange(stack, copy);
        } else if (index >= machine) {
            boolean moved = false;
            for (int i = 0; i < firstOutput && !moved; i++) {
                if (accepts.test(i, stack)) moved = merge(c, stack, i, i + 1, false);
            }
            if (!moved) {
                if (index < inventoryEnd) {
                    if (!merge(c, stack, inventoryEnd, end, false)) return null;
                } else if (!merge(c, stack, machine, inventoryEnd, false)) {
                    return null;
                }
            }
        } else if (!merge(c, stack, machine, end, false)) {
            return null;
        }
        if (ItemStack.mcc$get$stackSize(stack) == 0) slot.putStack(null);
        else slot.onSlotChanged();
        if (ItemStack.mcc$get$stackSize(stack) == ItemStack.mcc$get$stackSize(copy)) return null;
        slot.onPickupFromSlot(player, stack);
        return copy;
    }

    private static volatile Method mergeMethod;

    private static boolean merge(Container c, ItemStack stack, int from, int to, boolean reverse) {
        try {
            Method m = mergeMethod;
            if (m == null) {
                m = Container.class.getDeclaredMethod("mergeItemStack", ItemStack.class, int.class, int.class, boolean.class);
                m.setAccessible(true);
                mergeMethod = m;
            }
            return (Boolean) m.invoke(c, stack, from, to, reverse);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ Crystal Bag

    /**
     * ContainerCrystalBag.slotClick: a number-key or offhand swap that would move a crystal bag (the open one) is turned into a click on the
     * bag's own slot, which the container already refuses. Other clicks keep their slot.
     */
    public static int crystalBagSlot(int slot, int button, int mode, EntityPlayer player, Object container) {
        if (mode != 2 || player == null || !(container instanceof Container c)) return slot;
        InventoryPlayer inv = player.inventory;
        ItemStack moved = button >= 0 && button < 9 ? inv.getStackInSlot(button) : button == 40 ? offhand(player) : null;
        if (!isBag(moved)) return slot;
        int held = InventoryPlayer.mcc$get$currentItem(inv);
        for (int i = 0; i < c.inventorySlots.size(); i++) {
            Slot s = (Slot) c.inventorySlots.get(i);
            if (s.inventory == inv && s.getSlotIndex() == held && isBag(s.getStack())) return i;
        }
        for (int i = 0; i < c.inventorySlots.size(); i++) {
            if (isBag(((Slot) c.inventorySlots.get(i)).getStack())) return i;
        }
        return slot;
    }

    private static ItemStack offhand(EntityPlayer player) {
        var modern = player.mcc$player();
        return modern == null ? null : ItemStack.mcc$wrap(modern.getOffhandItem());
    }

    private static boolean isBag(ItemStack stack) {
        return stack != null && stack.getItem() != null && stack.getItem().getClass().getName().equals(MOD + "common.items.ItemCrystalBag");
    }
}
