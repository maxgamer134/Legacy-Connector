package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_20_1.CapsSave1201;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge wrote a chunk's capabilities in {@code ChunkSerializer.write} itself, for a mod that calls it too; NeoForge's event comes from the chunk's own save. */
@Mixin(ChunkSerializer.class)
public abstract class ChunkSerializerCaps1201Mixin {
    @Inject(method = "write", at = @At("RETURN"))
    private static void legacyconnector$caps(ServerLevel level, ChunkAccess chunk, CallbackInfoReturnable<CompoundTag> cir) {
        // a mod that writes chunks on other threads posts the event where mods may be asked
        if (chunk instanceof LevelChunk own && level.getServer().isSameThread()) CapsSave1201.save(own, cir.getReturnValue());
    }
}
