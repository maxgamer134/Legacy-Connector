package org.kylebeep.legacyconnector.mixin;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.OldForgeStacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every reader of the game and of NeoForge comes through here (NeoForge's {@code ItemStackHandler}, containers, the player, creatures, the game's own block
 * entities), and it passes over {@code Count} and {@code tag}: of what the original game saved into a mod's data each slot came back as one item without its
 * tag. Such an entry is read as Forge read it. {@link LegacyItemStackLoadedMixin} is applied before this one, so its call at the return does not see the
 * stacks given here, for which {@code ItemStackNbt.of} has made it already.
 */
@Mixin(value = ItemStack.class, priority = 1100)
public abstract class ItemStackOldEntriesMixin {
    @Inject(method = "parse", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$oldEntry(HolderLookup.Provider provider, Tag tag, CallbackInfoReturnable<Optional<ItemStack>> cir) {
        Optional<ItemStack> old = OldForgeStacks.read(tag, provider);
        if (old != null) cir.setReturnValue(old);
    }
}
