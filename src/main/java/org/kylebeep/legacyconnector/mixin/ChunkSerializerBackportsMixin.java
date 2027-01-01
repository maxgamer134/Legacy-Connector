package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A saved chunk with copies of the game's blocks whose mod has them switched off now: rewritten before it is read (compat/backport). */
@Mixin(ChunkSerializer.class)
public abstract class ChunkSerializerBackportsMixin {
    /** Before anything is done with the tag ({@link org.kylebeep.legacyconnector.core.ChunkLevelTag#own}). */
    @ModifyVariable(method = "read", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag legacyconnector$ownTag(CompoundTag tag) {
        return org.kylebeep.legacyconnector.core.ChunkLevelTag.own(tag);
    }

    @Inject(method = "read", at = @At("HEAD"))
    private static void legacyconnector$backports(ServerLevel level, PoiManager poi, RegionStorageInfo info, ChunkPos pos, CompoundTag tag, CallbackInfoReturnable<ProtoChunk> cir) {
        var back = org.kylebeep.legacyconnector.core.AbsentBlocks.putBack(tag);
        org.kylebeep.legacyconnector.compat.backport.BackportWorlds.chunk(tag, level.registryAccess());
        org.kylebeep.legacyconnector.core.SwappedNames.chunk(tag);
        org.kylebeep.legacyconnector.core.AbsentBlocks.takeOut(tag, back); // after everything that renames
    }
}
