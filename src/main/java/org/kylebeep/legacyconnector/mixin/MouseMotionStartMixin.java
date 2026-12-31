package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.MouseHandler;
import org.kylebeep.legacyconnector.core.client.MouseMotion;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Where the game puts the pointer when it grabs the mouse or lets it go, and its first position after that, are no motion for old code that asks ({@link MouseMotion}). */
@Mixin(MouseHandler.class)
public abstract class MouseMotionStartMixin {
    @Shadow
    private double xpos;

    @Shadow
    private double ypos;

    @Inject(method = {"grabMouse", "releaseMouse"}, at = @At(value = "FIELD", target = "Lnet/minecraft/client/MouseHandler;ypos:D", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void legacyconnector$pointerPut(CallbackInfo ci) {
        MouseMotion.gameStartsAt(xpos, ypos);
    }

    @Inject(method = "onMove", at = @At(value = "FIELD", target = "Lnet/minecraft/client/MouseHandler;ignoreFirstMove:Z", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void legacyconnector$firstMove(long window, double x, double y, CallbackInfo ci) {
        MouseMotion.gameStartsAt(xpos, ypos);
    }
}
