package org.kylebeep.legacyconnector.mixin;

import com.mojang.datafixers.util.Either;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldLoot1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A table of the game that rolls another by its name asks the registry itself; 1.12.2 asked the manager, which looks in the world's folder first. */
@Mixin(NestedLootTable.class)
public abstract class NestedLootTableOfTheWorld1122Mixin {
    @Shadow
    @Final
    public Either<ResourceKey<LootTable>, LootTable> contents;

    @Inject(method = "createItemStack", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$worldsOwn(Consumer<ItemStack> stacks, LootContext context, CallbackInfo ci) {
        ResourceKey<LootTable> key = contents.left().orElse(null);
        LootTable own = key == null ? null : WorldLoot1122.table(key);
        if (own == null) return;
        own.getRandomItemsRaw(context, stacks);
        ci.cancel();
    }
}
