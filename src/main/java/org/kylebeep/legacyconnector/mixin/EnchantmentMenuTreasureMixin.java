package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.enchantment.Enchantment;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The enchanting table asks 1.12.2 mods' enchantments at each use whether they are treasures ({@link Enchantments1122#atTable}). */
@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuTreasureMixin {
    @ModifyArg(method = "getEnchantmentList", index = 3, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;selectEnchantment(Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/item/ItemStack;ILjava/util/stream/Stream;)Ljava/util/List;"))
    private Stream<Holder<Enchantment>> legacyconnector$treasures(Stream<Holder<Enchantment>> offered, @Local(argsOnly = true) RegistryAccess registries) {
        if (!LegacyMods.hasFamily("1.12.2")) return offered;
        return Enchantments1122.atTable(offered.toList(), registries.registryOrThrow(Registries.ENCHANTMENT)).stream();
    }
}
