package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_19_2.client.model.UnlistedSprites1192;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The block atlas also takes the textures of 1.18.2/1.19.2 packs that do not list their assets ({@link UnlistedSprites1192}). */
@Mixin(SpriteSourceList.class)
public abstract class SpriteSourceListUnlistedMixin {
    private static final Identifier LEGACYCONNECTOR$BLOCKS = Identifier.withDefaultNamespace("blocks");

    @Shadow
    @Final
    private List<SpriteSource> sources;

    @ModifyReturnValue(method = "load", at = @At("RETURN"), require = 0)
    private static SpriteSourceList legacyconnector$unlisted(SpriteSourceList list, ResourceManager resources, Identifier atlas) {
        if (LEGACYCONNECTOR$BLOCKS.equals(atlas)) {
            List<SpriteSource> sources = ((SpriteSourceListUnlistedMixin) (Object) list).sources;
            try {
                sources.add(new UnlistedSprites1192());
            } catch (UnsupportedOperationException ignored) {
                // an immutable list: no legacy textures, as before
            }
        }
        return list;
    }
}
