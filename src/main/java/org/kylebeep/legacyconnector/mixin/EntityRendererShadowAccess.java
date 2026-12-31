package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A renderer's shadow: its own radius, and the one it answers for an entity. */
@Mixin(EntityRenderer.class)
public interface EntityRendererShadowAccess {
    @Accessor("shadowRadius")
    float legacyconnector$shadowField();

    @Invoker("getShadowRadius")
    float legacyconnector$shadowOf(Entity entity);
}
