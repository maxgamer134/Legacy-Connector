package org.kylebeep.legacyconnector.mixin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat;
import org.spongepowered.asm.mixin.Final;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;

/**
 * 1.20.1 Forge's {@code Sheep.onSheared(player, stack, level, pos, fortune)} sheared the sheep and answered its wool (1 to 3, {@code 1 + nextInt(3)}); the
 * shears spawned the drops. 1.21.1's {@code IShearable.onSheared} has no fortune and runs {@code Sheep.shear}. Put back with 1.20.1's body ({@code E} row of
 * {@code forward/1.20.1/mixin-targets.tsv}), so mods' injections into it (its result, its constant 3) apply. Only when a translated mixin hooks it does
 * the 1.21.1 method ask it, with the fortune level of the shears, as Forge passed it (then 1.21.1's {@code Sheep.shear} does not run for shears and
 * dispensers, as in 1.20.1 Forge); otherwise 1.21.1's own path runs unchanged. The game event 1.20.1 sent here 1.21.1's shears send after the call.
 */
@Mixin(value = Sheep.class, priority = 100)
public abstract class SheepShearedLegacy1201Mixin extends Animal implements Shearable {
    @Shadow
    @Final
    private static Map<DyeColor, ItemLike> ITEM_BY_DYE;

    /** 0 not asked yet, 1 no translated mixin hooks the put-back (1.21.1's path), 2 one does (1.20.1's path); decided once ({@link LegacyHookTargets}). */
    @Unique
    private static byte legacyconnector$path;

    @Unique
    private static boolean legacyconnector$legacyPath() {
        byte b = legacyconnector$path;
        if (b == 0) legacyconnector$path = b = LegacyHookTargets.hooked("net/minecraft/world/entity/animal/sheep/Sheep", "onSheared", "(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;I)Ljava/util/List;") ? (byte) 2 : (byte) 1;
        return b == 2;
    }

    protected SheepShearedLegacy1201Mixin(EntityType<? extends Animal> type, Level level) {
        super(type, level);
    }

    @Shadow
    public abstract DyeColor getColor();

    @Shadow
    public abstract void setSheared(boolean sheared);

    @Override
    public List<ItemStack> onSheared(@Nullable Player player, ItemStack item, Level level, BlockPos pos) {
        if (!legacyconnector$legacyPath()) return Shearable.super.onSheared(player, item, level, pos);
        return this.onSheared(player, item, level, pos, MixinTargetCompat.shearFortune(item, level));
    }

    public List<ItemStack> onSheared(@Nullable Player player, ItemStack item, Level level, BlockPos pos, int fortune) {
        level.playSound(null, this, SoundEvents.SHEEP_SHEAR, player == null ? SoundSource.BLOCKS : SoundSource.PLAYERS, 1.0F, 1.0F);
        if (level.isClientSide()) return Collections.emptyList();
        this.setSheared(true);
        int count = 1 + this.random.nextInt(3);
        List<ItemStack> items = new ArrayList<>();
        for (int j = 0; j < count; ++j) items.add(new ItemStack(ITEM_BY_DYE.get(this.getColor())));
        return items;
    }
}
