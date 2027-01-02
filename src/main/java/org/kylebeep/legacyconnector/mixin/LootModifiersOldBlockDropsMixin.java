package org.kylebeep.legacyconnector.mixin;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.neoforged.neoforge.common.CommonHooks;
import org.kylebeep.legacyconnector.core.DropsHeard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The drops of an old mod's block are finished when they are shown ({@link DropsHeard}): no loot modifier changes them. */
@Mixin(CommonHooks.class)
public abstract class LootModifiersOldBlockDropsMixin {
    @Inject(method = "modifyLoot(Lnet/minecraft/resources/ResourceLocation;Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"
            + "Lnet/minecraft/world/level/storage/loot/LootContext;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$finished(ResourceLocation table, ObjectArrayList<ItemStack> loot, LootContext context,
            CallbackInfoReturnable<ObjectArrayList<ItemStack>> cir) {
        if (DropsHeard.TABLE.equals(table)) cir.setReturnValue(loot);
    }
}
