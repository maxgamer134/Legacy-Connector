package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/**
 * 1.7.10's sneak rule for right clicks on a block: the block was asked unless the player sneaked holding an item (that did not bypass
 * sneaking). There was no off-hand. The modern game also skips the block when the player sneaks with only an off-hand item, so a sneak
 * click with an empty main hand never reached a legacy block while the off-hand held a torch or a shield (Thaumcraft's jars empty on a
 * sneak click with an empty hand). For legacy blocks the off-hand does not count, as in 1.7.10.
 */
public final class SneakUse1710 {
    private SneakUse1710() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getHand() != InteractionHand.MAIN_HAND || !e.getUseBlock().isDefault()) return;
            var player = e.getEntity();
            if (!player.isSecondaryUseActive() || !player.getMainHandItem().isEmpty() || player.getOffhandItem().isEmpty()) return;
            if (e.getLevel().getBlockState(e.getPos()).getBlock() instanceof LegacyBlockAdapter) e.setUseBlock(TriState.TRUE);
        });
    }
}
