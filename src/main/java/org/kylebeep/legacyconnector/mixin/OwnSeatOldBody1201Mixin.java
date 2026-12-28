package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldBody1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The seat of a legacy mod's vehicle whose game class has a seat rule of its own in 1.21.1 ({@link OldBody1201#ownSeat}). */
@Mixin({Boat.class, AbstractMinecart.class, Llama.class, Camel.class, Slime.class, Strider.class})
public abstract class OwnSeatOldBody1201Mixin {
    @ModifyReturnValue(method = "getPassengerAttachmentPoint", at = @At("RETURN"))
    private Vec3 legacyconnector$seat(Vec3 seat, Entity rider, EntityDimensions dimensions, float scale) {
        return OldBody1201.ownSeat((Entity) (Object) this, dimensions, scale, seat);
    }
}
