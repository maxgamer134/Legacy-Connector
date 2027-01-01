package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * 1.7.10's {@code RenderPlayer.renderEquippedItems} put a plain stick in the hand of a player whose hook is out ({@code fishEntity}), whatever the
 * player held: the icon of a rod shows its line, and the line is drawn in the world then. A mod's rod or other item is drawn so; the game's own
 * rod has a picture without the line today and keeps it, and so do the rods of today's mods.
 */
public final class HookStick1710 {
    private HookStick1710() {}

    public static ItemStack held(Object holder, ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(holder instanceof Player player) || !(stack.getItem() instanceof LegacyItemHolder)) return stack;
        return EntityBridge.wrap(player) instanceof EntityPlayer old ? shown(old, stack) : stack;
    }

    static ItemStack shown(EntityPlayer player, ItemStack stack) {
        return EntityPlayer.mcc$get$fishEntity(player) != null ? new ItemStack(Items.STICK) : stack;
    }
}
