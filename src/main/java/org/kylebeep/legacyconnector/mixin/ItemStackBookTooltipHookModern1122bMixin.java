package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesModern1122b.Client.BOOK_TOOLTIP}): 1.12.2 coremods write the enchantment lines of an enchanted book's
 * tooltip themselves ({@code ItemEnchantedBook.addInformation}; 1.21 adds them in {@code ItemStack.getTooltipLines} from the stored enchantments
 * component, which a hook's lines then replace). Client only (the dist is checked before the client class is touched). A no-op without such a hook.
 */
@CoremodHook
@Mixin(ItemStack.class)
public abstract class ItemStackBookTooltipHookModern1122bMixin {
    @WrapOperation(method = "getTooltipLines", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;addToTooltip(Lnet/minecraft/core/component/DataComponentType;"
            + "Lnet/minecraft/world/item/Item$TooltipContext;Ljava/util/function/Consumer;Lnet/minecraft/world/item/TooltipFlag;)V"), require = 0)
    private void legacyconnector$coremodModernBookTooltip(ItemStack instance, DataComponentType<?> type, Item.TooltipContext context, Consumer<Component> out,
            TooltipFlag flag, Operation<Void> original) {
        if (type == DataComponents.STORED_ENCHANTMENTS && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()
                && CoremodSitesModern1122b.Client.BOOK_TOOLTIP.listed() && CoremodSitesModern1122b.Client.bookTooltip(instance, out)) {
            return;
        }
        original.call(instance, type, context, out, flag);
    }
}
