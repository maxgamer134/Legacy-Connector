package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.Set;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.resources.model.cuboid.ItemModelGenerator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * NeoForge moves the side faces of a flat item model against seams and cuts them at the texture's border; Forge 1.18.2 to 1.20.1 had no such step (none
 * in their ForgeHooksClient). A mod of those versions that moves the side faces itself would lose what it moved past the border, so the step is left out
 * while a legacy mixin hooks {@code createSideElements}.
 */
@Mixin(ItemModelGenerator.class)
public abstract class ItemModelGeneratorSeamsLegacy1201Mixin {
    @WrapOperation(method = "generateBlockModel", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;fixItemModelSeams(Ljava/util/List;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)Ljava/util/List;"),
            require = 0)
    private List<BlockElement> lc$noSecondSeamStep(List<BlockElement> elements, TextureAtlasSprite sprite, Operation<List<BlockElement>> original) {
        return LegacyHookTargets.hooksAny("net/minecraft/client/resources/model/cuboid/ItemModelGenerator", Set.of("createSideElements")) ? elements
                : original.call(elements, sprite);
    }
}
