package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/**
 * Forge 36's subclasses of {@code ProjectileImpactEvent} ({@code Arrow}, {@code Fireball}, {@code Throwable}; Forge 37 posted only the base event).
 * When NeoForge posts its {@code ProjectileImpactEvent} for such a projectile, the matching one of these is posted on the game bus too; cancelling it
 * cancels the impact. They are not {@code ProjectileImpactEvent}s themselves, so a listener of the base event is not called twice.
 */
public abstract class ProjectileImpact1165 extends EntityEvent implements ICancellableEvent {
    private static boolean installed;

    private final HitResult ray;

    protected ProjectileImpact1165(Projectile projectile, HitResult ray) {
        super(projectile);
        this.ray = ray;
    }

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener(ProjectileImpact1165::fromImpact);
    }

    private static void fromImpact(ProjectileImpactEvent event) {
        if (event.isCanceled()) return;
        Projectile projectile = event.getProjectile();
        ProjectileImpact1165 legacy;
        if (projectile instanceof AbstractArrow arrow) legacy = new Arrow(arrow, event.getRayTraceResult());
        else if (projectile instanceof AbstractHurtingProjectile fireball) legacy = new Fireball(fireball, event.getRayTraceResult());
        else if (projectile instanceof ThrowableProjectile throwable) legacy = new Throwable(throwable, event.getRayTraceResult());
        else return;
        NeoForge.EVENT_BUS.post(legacy);
        if (legacy.isCanceled()) event.setCanceled(true);
    }

    public HitResult getRayTraceResult() {
        return ray;
    }

    public Projectile getProjectile() {
        return (Projectile) getEntity();
    }

    public boolean isCancelable() {
        return true;
    }

    public static class Arrow extends ProjectileImpact1165 {
        private final AbstractArrow arrow;

        public Arrow(AbstractArrow arrow, HitResult ray) {
            super(arrow, ray);
            this.arrow = arrow;
        }

        public AbstractArrow getArrow() {
            return arrow;
        }
    }

    public static class Fireball extends ProjectileImpact1165 {
        private final AbstractHurtingProjectile fireball;

        public Fireball(AbstractHurtingProjectile fireball, HitResult ray) {
            super(fireball, ray);
            this.fireball = fireball;
        }

        public AbstractHurtingProjectile getFireball() {
            return fireball;
        }
    }

    public static class Throwable extends ProjectileImpact1165 {
        private final ThrowableProjectile throwable;

        public Throwable(ThrowableProjectile throwable, HitResult ray) {
            super(throwable, ray);
            this.throwable = throwable;
        }

        public ThrowableProjectile getThrowable() {
            return throwable;
        }
    }
}
