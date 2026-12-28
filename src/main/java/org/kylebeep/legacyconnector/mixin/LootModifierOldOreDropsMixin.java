package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import org.kylebeep.legacyconnector.core.OldOreDrops;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Global loot modifiers of mods up to 1.16.5 see an iron or gold ore that dropped itself, as in their version ({@link OldOreDrops#through}). */
@Mixin(CommonHooks.class)
public abstract class LootModifierOldOreDropsMixin {
    @WrapOperation(method = "modifyLoot(Lnet/minecraft/resources/Identifier;Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"
            + "Lnet/minecraft/world/level/storage/loot/LootContext;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/loot/IGlobalLootModifier;apply(Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"
                    + "Lnet/minecraft/world/level/storage/loot/LootContext;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"), require = 0)
    private static ObjectArrayList<ItemStack> legacyconnector$oresAsBefore(IGlobalLootModifier modifier, ObjectArrayList<ItemStack> loot, LootContext context,
            Operation<ObjectArrayList<ItemStack>> original) {
        var broken = context.getParamOrNull(LootContextParams.BLOCK_STATE);
        if (broken == null || !OldOreDrops.droppedItself(LegacyCallers.writtenFor(modifier.getClass()))) return original.call(modifier, loot, context);
        return OldOreDrops.through(broken, loot, shown -> original.call(modifier, shown, context));
    }
}
