package org.kylebeep.legacyconnector.compat.curios;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_12_2.baubles.api.cap.BaublesCapabilities;
import legacyconnector.v1_12_2.baubles.api.cap.IBaublesItemHandler;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerDropsEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** {@link DeadBaubles1710} for 1.12.2. */
public final class DeadBaubles1122 {
    private final Function<EntityPlayer, Set<Integer>> waiting;
    private final Function<EntityPlayer, IBaublesItemHandler> slots;

    /** {@code waiting}: the slots to empty, or null for all with a bauble (a mod posted the event itself). */
    DeadBaubles1122(Function<EntityPlayer, Set<Integer>> waiting, Function<EntityPlayer, IBaublesItemHandler> slots) {
        this.waiting = waiting;
        this.slots = slots;
    }

    @SubscribeEvent
    public void playerDeath(PlayerDropsEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        Set<Integer> dropped = waiting.apply(player);
        if (dropped != null && dropped.isEmpty()) return;
        IBaublesItemHandler worn = slots.apply(player);
        for (int i = 0; i < worn.getSlots(); i++) {
            ItemStack stack = worn.getStackInSlot(i);
            if (stack == null || stack.isEmpty() || (dropped != null ? !dropped.contains(i) : BaublesCapabilities.mcc$bauble(stack) == null)) continue;
            drop(event.getDrops(), player, stack);
            worn.setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    /** As Baubles threw it: at the eyes, a random way off, and not to be picked up for two seconds. */
    private static void drop(List<EntityItem> drops, Entity at, ItemStack stack) {
        World world = Entity.mcc$get$world(at);
        EntityItem item = new EntityItem(world, Entity.mcc$get$posX(at), Entity.mcc$get$posY(at) + at.getEyeHeight(), Entity.mcc$get$posZ(at), stack.copy());
        item.setPickupDelay(40);
        float speed = world.rand.nextFloat() * 0.5F;
        float angle = world.rand.nextFloat() * (float) Math.PI * 2.0F;
        Entity.mcc$set$motionX(item, -MathHelper.sin(angle) * speed);
        Entity.mcc$set$motionZ(item, MathHelper.cos(angle) * speed);
        Entity.mcc$set$motionY(item, 0.20000000298023224D);
        drops.add(item);
    }
}
