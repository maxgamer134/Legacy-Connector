package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Hooks an entity on a bobber (legacy {@code EntityFishHook.caughtEntity}); the modern setter also syncs it to clients. */
@Mixin(FishingHook.class)
public interface FishingHookHookedAccess {
    @Invoker("setHookedEntity")
    void legacyconnector$setHookedEntity(Entity entity);
}
