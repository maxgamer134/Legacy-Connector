package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import legacyconnector.v1_21_1.net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * 1.20.1's {@code DiggerItem.isCorrectToolForDrops(stack, state)} asked {@code getTier()} whether the tier may drop the block; 1.21.1 reads the tool
 * component in {@code Item}. Put back ({@code E} row of {@code forward/1.20.1/mixin-targets.tsv}) with that call, so a mod's change of the tier there still
 * decides: the item's own tier answers what 1.21.1 answers, another tier is tested against its blocks that tier cannot drop
 * ({@link MixinTargetCompat#correctForTier}). Without a translated mixin hooking it, only the inherited call runs. Hot path: one static read besides
 * the inherited call (two tier reads more when hooked).
 */
@Mixin(value = DiggerItem.class, priority = 100)
public abstract class DiggerItemTierLegacy1201Mixin extends TieredItem {

    /** 0 not asked yet, 1 no translated mixin hooks the put-back (1.21.1's path), 2 one does (1.20.1's path); decided once ({@link LegacyHookTargets}). */
    @Unique
    private static byte legacyconnector$path;

    @Unique
    private static boolean legacyconnector$legacyPath() {
        byte b = legacyconnector$path;
        if (b == 0) legacyconnector$path = b = LegacyHookTargets.hooked("net/minecraft/world/item/DiggerItem", "isCorrectToolForDrops", "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/block/state/BlockState;)Z") ? (byte) 2 : (byte) 1;
        return b == 2;
    }

    protected DiggerItemTierLegacy1201Mixin(Tier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        boolean own = super.isCorrectToolForDrops(stack, state);
        if (!legacyconnector$legacyPath()) return own;
        // the call mods' injections hook (owner DiggerItem); super.getTier() is the item's own tier
        Tier tier = ((DiggerItem) (Object) this).getTier();
        return tier == super.getTier() ? own : MixinTargetCompat.correctForTier(tier, stack, state);
    }
}
