package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.core.drive.Drive;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** In a test run's drive only: a block entity that throws while it ticks is reported and taken out, and the run goes on. In a game: nothing. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class DriveBlockEntityGuardMixin {
    @Shadow @Final private BlockEntity blockEntity;

    @WrapMethod(method = "tick")
    private void legacyconnector$driveGoesOn(Operation<Void> original) {
        try {
            original.call();
        } catch (Throwable t) {
            if (!Drive.guards()) throw t;
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(blockEntity.getBlockState().getBlock());
            Drive.crashed(id.getNamespace(), id.toString(), "ticking block entity", t);
            if (blockEntity.getLevel() != null) blockEntity.getLevel().removeBlockEntity(blockEntity.getBlockPos());
        }
    }
}
