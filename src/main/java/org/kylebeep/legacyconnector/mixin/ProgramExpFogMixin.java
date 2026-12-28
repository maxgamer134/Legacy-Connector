package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.shaders.Program;
import java.util.List;
import org.kylebeep.legacyconnector.core.glsl.ExpFogSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The game's shaders, as they are compiled with their includes resolved, draw legacy exponential fog exactly: the linear fog functions of
 * {@code fog.glsl} are rewritten to read a marked fog start ({@link ExpFogSource}). Shaders without those functions compile unchanged.
 */
@Mixin(Program.class)
public abstract class ProgramExpFogMixin {
    @ModifyArg(method = "compileShaderInternal", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/opengl/GlStateManager;glShaderSource(ILjava/util/List;)V"), index = 1, require = 0)
    private static List<String> legacyconnector$expFog(List<String> source) {
        if (source == null) return null;
        String joined = String.join("", source);
        String out = ExpFogSource.transform(joined, ExpFogSource.GAME);
        return out.equals(joined) ? source : List.of(out);
    }
}
