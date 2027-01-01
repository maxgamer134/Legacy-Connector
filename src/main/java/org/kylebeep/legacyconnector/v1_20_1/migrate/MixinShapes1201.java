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

    /** What {@code BowItem.releaseUsing} running on this thread was called with. A mod may call it for a shooter that uses no item. */
    private record Release(net.minecraft.world.item.ItemStack bow, net.minecraft.world.entity.LivingEntity shooter, int timeLeft) {}

    private static final ThreadLocal<Release> RELEASE = new ThreadLocal<>();

    /** Runs {@code releaseUsing(bow, level, shooter, timeLeft)} with its arguments kept for the hooks of the shot. */
    public static void releasing(net.minecraft.world.item.ItemStack bow, net.minecraft.world.entity.LivingEntity shooter, int timeLeft, Runnable release) {
        Release outer = RELEASE.get();
        RELEASE.set(new Release(bow, shooter, timeLeft));
        try {
            release.run();
        } finally {
            if (outer == null) RELEASE.remove();
            else RELEASE.set(outer);
        }
    }

    /** The bow {@code releaseUsing} was called with; for a mod's bow that shoots from a method of its own, the item its user is still using. */
    public static net.minecraft.world.item.ItemStack weapon(net.minecraft.world.entity.LivingEntity shooter) {
        Release now = RELEASE.get();
        return now != null && now.shooter() == shooter ? now.bow() : shooter.getUseItem();
    }

    /** The {@code timeLeft} it was called with. */
    public static int timeLeft(net.minecraft.world.entity.LivingEntity shooter) {
        Release now = RELEASE.get();
        return now != null && now.shooter() == shooter ? now.timeLeft() : shooter.getUseItemRemainingTicks();
    }

    public static boolean onServer(net.minecraft.world.level.Level level) {
        return !level.isClientSide;
    }

    public static Operation<Void> sameShot(Operation<Void> original) {
        return original;
    }
}
