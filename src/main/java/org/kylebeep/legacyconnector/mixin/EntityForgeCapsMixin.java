package org.kylebeep.legacyconnector.mixin;

import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import legacyconnector.v1_20_1.CapsSave1201;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EntityTickSwitch1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge 1.20.1's {@code ForgeCaps} of entities: the capabilities mods attached are saved and loaded with the entity (see {@link CapsSave1201}). */
@Mixin(Entity.class)
public abstract class EntityForgeCapsMixin implements Caps1201.Holder1201, ICapabilityProvider, EntityTickSwitch1201.Holder {
    @Unique
    private Object legacyconnector$caps;

    @Override
    public Object legacyconnector$caps() {
        return legacyconnector$caps;
    }

    @Override
    public void legacyconnector$caps(Object caps) {
        legacyconnector$caps = caps;
    }

    /**
     * Set at the end of {@code Entity}'s constructor, where Forge gathered the capabilities. No initializer: Mixin would put it into the constructor after
     * the calls of overridden methods.
     */
    @Unique
    private boolean legacyconnector$built;

    @Override
    public boolean legacyconnector$built() {
        return legacyconnector$built;
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void legacyconnector$built(CallbackInfo ci) {
        legacyconnector$built = true;
    }

    /** Forge's tick switch, stored as "off" so that the default needs no initializer (see {@link EntityTickSwitch1201}). */
    @Unique
    private boolean legacyconnector$tickOff;

    @Override
    public boolean legacyconnector$canUpdate() {
        return !legacyconnector$tickOff;
    }

    @Override
    public void legacyconnector$canUpdate(boolean value) {
        legacyconnector$tickOff = !value;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void legacyconnector$saveCaps(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        EntityTickSwitch1201.save(this, cir.getReturnValue());
        CapsSave1201.save(this, cir.getReturnValue());
    }

    @Inject(method = "load", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;readAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V"))
    private void legacyconnector$loadCaps(CompoundTag tag, CallbackInfo ci) {
        EntityTickSwitch1201.load((Entity) (Object) this, tag);
        CapsSave1201.load(this, tag);
    }

    /** Forge's remove() (1.13.2 to 1.20.1; killed or discarded, not a chunk's unload) invalidated the entity's capabilities. A player's stay: see {@code CapsInvalidation1201}. */
    @Inject(method = "remove", at = @At("RETURN"))
    private void legacyconnector$invalidateCaps(Entity.RemovalReason reason, CallbackInfo ci) {
        if (!((Object) this instanceof net.minecraft.world.entity.player.Player)) {
            org.kylebeep.legacyconnector.v1_20_1.migrate.CapsInvalidation1201.removed(this);
        }
    }

    /**
     * Forge 1.20.1's game objects were capability providers: this one is one again, answering through the layer (see {@link Caps1201#objectGetCapability}).
     * The form without a side stays the interface's, which asks this one: a class's own override answers it too.
     */
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return Caps1201.objectGetCapability(this, cap, side);
    }
}
