package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.kylebeep.legacyconnector.v1_16_5.migrate.EntityRemoved1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.UnsavedEntities1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.16.5's {@code ServerLevel.onEntityRemoved(entity)} and the call of it for the entities of an unloaded chunk ({@link EntityRemoved1165}). */
@Mixin(value = ServerLevel.class, priority = 100)
public abstract class ServerLevelEntityRemovedLegacy1165Mixin implements EntityRemoved1165.Level {
    /** 0 not asked yet, 1 nobody hooks the places, 2 a translated mixin does. */
    @Unique
    private static byte legacyconnector$removedPath;

    @Unique
    private Runnable legacyconnector$rest;

    @Override
    public void legacyconnector$leaves(Entity entity, Runnable rest) {
        if (legacyconnector$removedPath == 0) {
            String owner = "net/minecraft/server/level/ServerLevel", desc = "(Lnet/minecraft/world/entity/Entity;)V";
            legacyconnector$removedPath = LegacyHookTargets.hooked(owner, "onEntityRemoved", desc) || LegacyHookTargets.hooked(owner, "lc$unloadEntity", desc) ? (byte) 2 : (byte) 1;
        }
        if (legacyconnector$removedPath == 1) {
            rest.run();
            return;
        }
        Runnable outer = this.legacyconnector$rest; // an entity may take others with it
        this.legacyconnector$rest = rest;
        try {
            if (EntityRemoved1165.withItsChunk(entity)) this.lc$unloadEntity(entity);
            else this.onEntityRemoved(entity);
        } finally {
            this.legacyconnector$rest = outer;
        }
    }

    /** The entities no chunk file holds leave with their chunk ({@link UnsavedEntities1165}). */
    @Inject(method = "unload", at = @At("HEAD"))
    private void legacyconnector$unsavedLeave(LevelChunk chunk, CallbackInfo ci) {
        ((UnsavedEntities1165.Sections) ((ServerLevel) (Object) this).entityManager).legacyconnector$chunkGone(chunk.getPos().pack());
    }

    /** The call {@code unload(chunk)} made for each of its entities. */
    public void lc$unloadEntity(Entity entity) {
        this.onEntityRemoved(entity);
    }

    public void onEntityRemoved(Entity entity) {
        Runnable rest = this.legacyconnector$rest;
        this.legacyconnector$rest = null;
        if (rest != null) rest.run();
    }
}
