package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyBoatSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * {@code BoatItem.use} places the boat {@code getBoat} makes. A boat item of a translated 1.20.1 mod that overrides the old {@code getBoat(level, hit)}
 * ({@link LegacyBoatSource}) makes its own boat (a mod's own boat entity), configured from the stack as 1.21.1's {@code getBoat} does.
 */
@Mixin(BoatItem.class)
public abstract class BoatItemLegacyBoat1201Mixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BoatItem;getBoat(Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/world/phys/HitResult;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/entity/vehicle/boat/Boat;"))
    private Boat legacyconnector$legacyBoat(BoatItem item, Level level, HitResult hit, ItemStack stack, Player player,
            Operation<Boat> original) {
        if (!(this instanceof LegacyBoatSource legacy)) return original.call(item, level, hit, stack, player);
        Boat boat = legacy.getBoat(level, hit);
        if (boat != null && level instanceof ServerLevel server) EntityType.<Boat>createDefaultStackConfig(server, stack, player).accept(boat);
        return boat;
    }
}
