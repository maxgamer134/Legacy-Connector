package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.serialization.Lifecycle;
import java.util.Optional;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;

/** What mods' hooks of 1.20.1's saved player data, registries and bow were handed, made from what 1.21.1 passes there ({@code mixin-targets.tsv}). */
public final class MixinShapes1201 {
    private MixinShapes1201() {}

    /** The loaded tag, or null for a player without saved data. */
    public static Object loadedTag(Object now) {
        return now instanceof Optional<?> tag ? tag.orElse(null) : null;
    }

    public static Object loadedTagOf(Object old, Object now) {
        return Optional.ofNullable(old);
    }

    public static Lifecycle lifecycle(RegistrationInfo info) {
        return info.lifecycle();
    }

    public static AbstractArrow arrow(Projectile shot) {
        return (AbstractArrow) shot;
    }

    /** A mod's bow that shoots something else: 1.20.1's bow made arrows only. */
    public static boolean notArrow(Projectile shot) {
        return !(shot instanceof AbstractArrow);
    }

    /** The bow in {@code releaseUsing}: the item its user is still using. */
    public static net.minecraft.world.item.ItemStack weapon(net.minecraft.world.entity.LivingEntity shooter) {
        return shooter.getUseItem();
    }

    /** The {@code timeLeft} it was called with. */
    public static int timeLeft(net.minecraft.world.entity.LivingEntity shooter) {
        return shooter.getUseItemRemainingTicks();
    }

    public static boolean onServer(net.minecraft.world.level.Level level) {
        return !level.isClientSide;
    }

    public static Operation<Void> sameShot(Operation<Void> original) {
        return original;
    }
}
