package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_16_5.migrate.EntityAi1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.16's {@code AbstractMinecartContainer.dropContentsWhenDead(false)}: the cart's {@code remove()} leaves its contents in place. Mods that turn a
 * cart into another one copy the contents over, clear that flag and remove the old cart; 1.17 replaced the flag with removal reasons, and the 1.16
 * {@code remove()} becomes {@code discard()}, which drops the contents, so the items were there twice. A cart whose flag a 1.16 mod cleared skips the
 * drop of its removal; destroying it by damage drops as before (1.16 dropped then too, whatever the flag).
 */
@Mixin(AbstractMinecartContainer.class)
public abstract class MinecartContainerDropFlag1165Mixin implements EntityAi1165.DropContentsFlag {
    @Unique
    private boolean legacyconnector$keepContents;

    @Override
    public void legacyconnector$setDropContentsWhenDead(boolean drop) {
        legacyconnector$keepContents = !drop;
    }

    @WrapOperation(method = "remove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Containers;dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/Container;)V"), require = 0)
    private void legacyconnector$keepContents(Level level, Entity entity, Container container, Operation<Void> original) {
        if (!legacyconnector$keepContents) original.call(level, entity, container);
    }
}
