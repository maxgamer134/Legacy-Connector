package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.PlayerControllerMP;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ClickType;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hook places of 1.12.2's {@code PlayerControllerMP}, where a hook gives the method's answer itself and ends it there: a click on a block, a tick of
 * digging, a click on a slot. Mixins {@code BlockDigHook1122Mixin} and {@code SlotClickHook1122Mixin}.
 */
public final class CoremodClicks1122 {
    private CoremodClicks1122() {}

    private static final String OF = "net/minecraft/client/multiplayer/PlayerControllerMP.", AT = "(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/EnumFacing;)Z#head-result";

    /** clickBlock, first thing. Values: the controller, the position, the side. */
    public static final Site CLICK = CoremodSites.site("left click on a block (answered)", new Class<?>[] {PlayerControllerMP.class, BlockPos.class, EnumFacing.class},
            OF + "func_180511_b" + AT).returns(Object[].class);
    /** onPlayerDamageBlock, first thing, every tick the button is held: false leaves the block whole. Values as above. */
    public static final Site DIG = CoremodSites.site("digging (answered)", new Class<?>[] {PlayerControllerMP.class, BlockPos.class, EnumFacing.class},
            OF + "func_180512_c" + AT).returns(Object[].class);
    /** windowClick, first thing: an answer leaves the click out. Values: the controller, the window, the slot, the button, the kind of click, the player. */
    public static final Site SLOT = CoremodSites.site("click on a slot (answered)",
            new Class<?>[] {PlayerControllerMP.class, int.class, int.class, int.class, ClickType.class, EntityPlayer.class},
            OF + "func_187098_a(IIILnet/minecraft/inventory/ClickType;Lnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;#head-result").returns(Object[].class);

    public static void touch() {}

    private static PlayerControllerMP controller() {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().playerController;
    }

    /** What a hook of {@link #CLICK} or {@link #DIG} answers, or null to go on. */
    public static Boolean answer(Site site, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction side) {
        Object[] own = site.active() ? site.result(controller(), BlockPos.mcc$of(pos), EnumFacing.mcc$of(side)) : null;
        return own == null ? null : Boolean.TRUE.equals(own[0]);
    }

    /** Whether a hook leaves out a click on a slot. */
    public static boolean leftOut(int window, int slot, int button, net.minecraft.world.inventory.ClickType type, net.minecraft.world.entity.player.Player player) {
        return SLOT.active() && SLOT.result(controller(), window, slot, button, ClickType.mcc$of(type), (EntityPlayer) EntityBridge1122.wrap(player)) != null;
    }
}
