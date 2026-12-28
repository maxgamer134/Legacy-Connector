package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMembers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A 1.20.1 boat item that overrides {@code getBoat(level, hit)} (its own boat entity) builds the boat it places: 1.21.1's {@code use} asks the
 * four-argument {@code getBoat}, which such an item does not override. Items without the override get 1.21.1's boat.
 */
@Mixin(BoatItem.class)
public abstract class BoatItemLegacyGetBoat1201Mixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BoatItem;getBoat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/HitResult;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/entity/vehicle/boat/Boat;"),
            require = 0)
    private Boat legacyconnector$legacyGetBoat(BoatItem item, Level level, HitResult hit, ItemStack stack, Player player, Operation<Boat> original) {
        Boat legacy = MissingMembers1201.legacyBoat(item, level, hit, stack, player);
        return legacy != null ? legacy : original.call(item, level, hit, stack, player);
    }
}
