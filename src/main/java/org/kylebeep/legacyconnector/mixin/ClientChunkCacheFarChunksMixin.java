package org.kylebeep.legacyconnector.mixin;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.kylebeep.legacyconnector.compat.SodiumSecondView;
import org.kylebeep.legacyconnector.core.FarChunks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the chunks the server named ({@link FarChunks}) beside the client's own square of chunks: they are taken from their packet when they lie
 * outside the square, moved here when the square moves away from them, and answered by {@code getChunk} where the square has none. Without a
 * named chunk nothing changes.
 */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheFarChunksMixin implements FarChunks.Keeper {
    @Shadow
    volatile ClientChunkCache.Storage storage;
    @Shadow
    @Final
    ClientLevel level;

    /** The chunks to keep, and those held here (render workers read them). */
    @Unique
    private final Set<Long> legacyconnector$wanted = ConcurrentHashMap.newKeySet();
    @Unique
    private final Map<Long, LevelChunk> legacyconnector$far = new ConcurrentHashMap<>();

    @Override
    public void legacyconnector$keepFar(ChunkPos pos, boolean keep) {
        if (keep) {
            legacyconnector$wanted.add(pos.toLong());
            return;
        }
        legacyconnector$wanted.remove(pos.toLong());
        // inside the square the server still counts it as sent: it goes with the server's own forget packet
        if (!storage.inRange(pos.x, pos.z)) legacyconnector$release(pos.toLong());
    }

    @Override
    public boolean legacyconnector$forEachChunk(Consumer<LevelChunk> out) {
        if ((Object) this.getClass() != ClientChunkCache.class) return false;
        ClientChunkCache.Storage s = storage;
        for (int i = 0; i < s.chunks.length(); i++) {
            LevelChunk chunk = s.chunks.get(i);
            // one the square has moved away from waits for its slot to be used again
            if (chunk != null && s.inRange(chunk.getPos().x, chunk.getPos().z)) out.accept(chunk);
        }
        legacyconnector$far.values().forEach(out);
        return true;
    }

    @Unique
    private void legacyconnector$release(long pos) {
        LevelChunk chunk = legacyconnector$far.remove(pos);
        if (chunk == null) return;
        NeoForge.EVENT_BUS.post(new ChunkEvent.Unload(chunk));
        level.unload(chunk);
    }

    /** Moves the wanted chunks out of the square, all of them or those it no longer covers. */
    @Unique
    private void legacyconnector$moveOut(boolean all) {
        if (legacyconnector$wanted.isEmpty()) return;
        ClientChunkCache.Storage s = storage;
        for (long key : legacyconnector$wanted) {
            int x = ChunkPos.getX(key);
            int z = ChunkPos.getZ(key);
            if (!all && s.inRange(x, z)) continue;
            int slot = s.getIndex(x, z);
            LevelChunk chunk = s.chunks.get(slot);
            if (chunk == null || chunk.getPos().x != x || chunk.getPos().z != z) continue;
            legacyconnector$far.put(key, chunk);
            if (s.chunks.compareAndSet(slot, chunk, null)) s.chunkCount--;
        }
    }

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$farChunk(int x, int z, ChunkStatus status, boolean require, CallbackInfoReturnable<LevelChunk> cir) {
        if (legacyconnector$far.isEmpty()) return;
        LevelChunk found = cir.getReturnValue();
        if (found != null && !found.isEmpty()) return;
        LevelChunk far = legacyconnector$far.get(ChunkPos.asLong(x, z));
        if (far != null) cir.setReturnValue(far);
    }

    @Inject(method = "replaceWithPacketData", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$takeFar(int x, int z, FriendlyByteBuf buffer, CompoundTag tag,
            Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> consumer, CallbackInfoReturnable<LevelChunk> cir) {
        long key = ChunkPos.asLong(x, z);
        if (storage.inRange(x, z)) {
            // the square takes this packet: an older copy kept here is done
            if (!legacyconnector$far.isEmpty()) legacyconnector$release(key);
            return;
        }
        if (!legacyconnector$wanted.contains(key)) return;
        ChunkPos pos = new ChunkPos(x, z);
        LevelChunk chunk = legacyconnector$far.get(key);
        if (chunk == null) chunk = new LevelChunk(level, pos);
        chunk.replaceWithPacketData(buffer, tag, consumer);
        legacyconnector$far.put(key, chunk);
        level.onChunkLoaded(pos);
        SodiumSecondView.chunkTaken(level, x, z);
        NeoForge.EVENT_BUS.post(new ChunkEvent.Load(chunk, false));
        cir.setReturnValue(chunk);
    }

    /**
     * A biome packet for a chunk outside the square, or in a mod's own cache: 1.19.2 had no such method (1.20.1 has it), so an older mod's subclass that
     * keeps the chunks itself does not override it, and the game's looks into its own, empty storage.
     */
    @Inject(method = "replaceBiomes", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$farBiomes(int x, int z, FriendlyByteBuf buffer, CallbackInfo ci) {
        LevelChunk chunk = legacyconnector$far.isEmpty() ? null : legacyconnector$far.get(ChunkPos.asLong(x, z));
        if (chunk == null && (Object) this.getClass() != ClientChunkCache.class) chunk = ((ClientChunkCache) (Object) this).getChunk(x, z, ChunkStatus.FULL, false);
        if (chunk == null) return;
        chunk.replaceBiomes(buffer);
        ci.cancel();
    }

    @Inject(method = "drop", at = @At("HEAD"))
    private void legacyconnector$dropFar(ChunkPos pos, CallbackInfo ci) {
        if (!legacyconnector$far.isEmpty()) legacyconnector$release(pos.toLong());
    }

    @Inject(method = "updateViewCenter", at = @At("TAIL"))
    private void legacyconnector$centerMoved(int x, int z, CallbackInfo ci) {
        legacyconnector$moveOut(false);
    }

    @Inject(method = "updateViewRadius", at = @At("HEAD"))
    private void legacyconnector$radiusChanges(int viewDistance, CallbackInfo ci) {
        legacyconnector$moveOut(true);
    }
}
