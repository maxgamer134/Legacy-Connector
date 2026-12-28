package org.kylebeep.legacyconnector.mixin;

import java.util.function.Predicate;
import net.minecraft.client.renderer.block.dispatch.multipart.KeyValueCondition;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.kylebeep.legacyconnector.v1_15_2.migrate.WallStates1152;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A multipart wall model whose {@code when} says {@code "north": "true"} as before 1.16 ({@link WallStates1152}). The value is put into today's words
 * before the condition is worked out: FerriteCore overwrites that method (priority 2000), so this comes after it.
 */
@Mixin(value = KeyValueCondition.class, priority = 2100)
public abstract class OldWallCondition1152Mixin {
    @Shadow
    @Final
    private String key;
    @Shadow
    @Final
    private String value;

    @Inject(method = "getPredicate", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$oldWallSide(StateDefinition<Block, BlockState> states, CallbackInfoReturnable<Predicate<BlockState>> cir) {
        String today = WallStates1152.condition(states.getProperty(key), value);
        if (today != null) cir.setReturnValue(new KeyValueCondition(key, today).getPredicate(states));
    }
}
