package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.JukeboxSong;
import org.kylebeep.legacyconnector.core.client.DiscNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A legacy disc says itself what is playing ({@link DiscNames}). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererDiscName1122Mixin {
    @ModifyExpressionValue(method = "playJukeboxSong", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/JukeboxSong;description()Lnet/minecraft/network/chat/Component;"), require = 0)
    private Component legacyconnector$discSays(Component description, Holder<JukeboxSong> song, BlockPos pos) {
        return DiscNames.now(description, song);
    }
}
