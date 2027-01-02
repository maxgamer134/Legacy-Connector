package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import org.kylebeep.legacyconnector.core.original.ShippedSave;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A mod's dimension reads the chunks it lacks from a saved world the mod put into its old folder ({@link ShippedSave}). */
@Mixin(ChunkMap.class)
public abstract class ChunkMapShippedSaveMixin {
    @Shadow @Final ServerLevel level;
    @Shadow @Final private Supplier<DimensionDataStorage> overworldDataStorage;

    @Shadow
    protected abstract ChunkGenerator generator();

    @Unique
    private volatile ShippedSave legacyconnector$shipped;

    @WrapOperation(method = "readChunk", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;read(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Optional<CompoundTag>> legacyconnector$shippedChunk(ChunkMap self, ChunkPos pos,
            Operation<CompletableFuture<Optional<CompoundTag>>> read) {
        CompletableFuture<Optional<CompoundTag>> own = read.call(self, pos);
        if (!ShippedSave.possible(level.dimension())) return own;
        ShippedSave save = legacyconnector$shipped;
        if (save == null) legacyconnector$shipped = save = new ShippedSave(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT));
        ShippedSave saved = save;
        return own.thenApplyAsync(found -> {
            try {
                CompoundTag old = saved.instead(pos, found);
                if (old == null) return found;
                CompoundTag chunk = ShippedSave.stands(found);
                if (chunk == null) {
                    chunk = ShippedSave.taken(found, self.upgradeChunkTag(level.dimension(), overworldDataStorage, old, generator().getTypeNameForDataFixer()));
                }
                // saved at once: from now on the dimension has the chunk itself
                self.write(pos, chunk.copy());
                return Optional.of(chunk);
            } catch (RuntimeException e) {
                LoggerFactory.getLogger("LegacyConnector/Dimensions").error("Chunk {} of the saved world in {} cannot be taken over", pos,
                        level.dimension().location(), e);
                return found;
            }
        }, Util.backgroundExecutor());
    }
}
