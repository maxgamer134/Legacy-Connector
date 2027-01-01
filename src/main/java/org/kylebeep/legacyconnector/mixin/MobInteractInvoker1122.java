package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What a creature of the game does with a click: 1.12.2 mods call {@code EntityLiving.processInteract} themselves. */
@Mixin(Mob.class)
public interface MobInteractInvoker1122 {
    @Invoker("mobInteract")
    InteractionResult legacyconnector$mobInteract(Player player, InteractionHand hand);
}
