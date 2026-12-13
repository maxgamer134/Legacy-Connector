package org.kylepitcock.legacyconnector.compat.mods.ports;

import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Runtime helpers shared by the port fixes of several mods ({@code loader/.../compat/ports}). */
public final class PortHooks {
    private PortHooks() {}

    /** The highest y of the command sender's world (255 in 1.7.10). */
    public static int topY(ICommandSender sender) {
        World w = sender == null ? null : sender.getEntityWorld();
        return w == null ? 255 : org.kylepitcock.legacyconnector.v1_7_10.bridge.BuildHeight.lastY(w);
    }

    /** {@code random.nextInt(bound)} that never throws for a bound below 1 (a config value of 0). */
    public static int nextInt(java.util.Random random, int bound) {
        return random.nextInt(Math.max(1, bound));
    }

    /** Two stacks of the same item, damage and NBT (a mod compared them with {@code equals}, which is identity). */
    public static boolean sameStack(Object a, Object b) {
        if (a == b) return true;
        if (!(a instanceof ItemStack x) || !(b instanceof ItemStack y)) return false;
        return x.isItemEqual(y) && ItemStack.areItemStackTagsEqual(x, y);
    }

    /** What a used-up fuel or ingredient leaves in its slot: its container item (a lava bucket's empty bucket), or null. */
    public static ItemStack containerLeft(ItemStack used) {
        if (used == null || used.getItem() == null || !used.getItem().hasContainerItem(used)) return null;
        return used.getItem().getContainerItem(used);
    }

    /** Gives a stack to the player, dropping what does not fit. */
    public static void give(EntityPlayer player, ItemStack stack) {
        if (stack == null || ItemStack.mcc$get$stackSize(stack) <= 0 || player == null) return;
        if (!player.inventory.addItemStackToInventory(stack) || ItemStack.mcc$get$stackSize(stack) > 0) player.dropPlayerItemWithRandomChoice(stack, false);
    }

    /** Returns slot {@code slot} of a container's inventory to the player when the screen closes. */
    public static void returnSlot(Object inventory, EntityPlayer player, int slot) {
        if (!(inventory instanceof IInventory inv) || player == null || legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(player) == null
                || legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(player).isRemote) return;
        give(player, inv.getStackInSlotOnClosing(slot));
    }

    /**
     * A particle a mod spawned on the server, where 1.7.10 dropped it (the server's world listeners draw nothing): sent to the players
     * nearby, as the mod meant. On the client it is spawned as before.
     */
    public static void particle(World world, String name, double x, double y, double z, double vx, double vy, double vz) {
        if (world == null) return;
        if (world.isRemote || !(world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
            world.spawnParticle(name, x, y, z, vx, vy, vz);
            return;
        }
        var p = org.kylepitcock.legacyconnector.v1_7_10.bridge.SoundBridge.particle(name, vx, vy, vz);
        if (p == null) return;
        // count 0: the deltas are the particle's velocity, as World.spawnParticle took them
        level.sendParticles(p, x, y, z, 0, vx, vy, vz, 1.0);
    }

    /**
     * {@code inventory.addItemStackToInventory(stack)} that drops on the server what does not fit (a mod handed a stack to a full inventory and
     * deleted the rest). Always true, as the stack is handled.
     */
    public static boolean addOrDrop(legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer inventory, ItemStack stack) {
        if (stack == null || inventory == null) return true;
        boolean added = inventory.addItemStackToInventory(stack);
        EntityPlayer player = inventory.player;
        if ((!added || ItemStack.mcc$get$stackSize(stack) > 0) && player != null) {
            World w = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(player);
            if (w != null && !w.isRemote) player.dropPlayerItemWithRandomChoice(stack, false);
        }
        return true;
    }

    /**
     * {@code inventory.getCurrentItem()} for a check made while a block is removed: when the hand is empty because the break just used up the
     * tool, the tool as it was when the break started (same player, same tick; {@code BreakingTool}).
     */
    public static ItemStack heldOrBreaking(legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer inventory) {
        if (inventory == null) return null;
        ItemStack held = inventory.getCurrentItem();
        if (held != null || inventory.player == null) return held;
        net.minecraft.world.item.ItemStack before = org.kylepitcock.legacyconnector.v1_7_10.bridge.BreakingTool.of(inventory.player.mcc$player());
        return before.isEmpty() ? null : ItemStack.mcc$wrap(before.copy());
    }

    /** {@code value} limited to [-limit, limit]. */
    public static double clampAbs(double value, double limit) {
        return Math.max(-limit, Math.min(limit, value));
    }

    /** Calls {@code self.method(stack)} unless the player is in creative mode (a tool that used its energy or charge in creative too). */
    public static void unlessCreative(Object self, ItemStack stack, EntityPlayer player, String method) {
        if (player != null && legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) return;
        Reflect.call(self, method, ItemStack.class, stack);
    }
}
