package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.drive.Drive;
import org.spongepowered.asm.mixin.Mixin;

/** In a test run's drive only: an entity that throws while it ticks is reported and taken out, and the run goes on. In a game: nothing. */
@Mixin(Level.class)
public abstract class DriveEntityGuardMixin {
    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapMethod(method = "guardEntityTick")
    private void legacyconnector$driveGoesOn(Consumer consumer, Entity entity, Operation<Void> original) {
        try {
            original.call(consumer, entity);
        } catch (Throwable t) {
            if (!Drive.guards()) throw t;
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            Drive.crashed(id.getNamespace(), id.toString(), "ticking entity", t);
            entity.discard();
        }
    }
}
