package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/**
 * Forge 36's {@code ProjectileImpactEvent} and its subclasses ({@code Arrow}, {@code Fireball}, {@code Throwable}; Forge 37 posted only the base
 * event). A 1.16 jar's {@code ProjectileImpactEvent} is this class (forward/1.16.5/forge-classes.tsv), so its subclasses are its subtypes, as in 1.16: a
 * mod's code that hands an {@code Arrow} event to a method taking the base event verifies (Mahoutsukai's ServerHandler did not). When NeoForge posts
 * its {@code ProjectileImpactEvent}, one of these is posted on the game bus for 1.16 mods, of the most specific type, as Forge 36 posted one event
 * per impact; cancelling it cancels the impact. Only 1.16 mods listen to these classes, so native mods' listeners of NeoForge's event are called once.
 */
public class ProjectileImpact1165 extends EntityEvent implements ICancellableEvent {
    private static boolean installed;

    private final HitResult ray;

    /** Forge 36's {@code new ProjectileImpactEvent(entity, ray)}: the base event, for a projectile none of the subclasses covers. */
    public ProjectileImpact1165(Entity projectile, HitResult ray) {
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
        else legacy = new ProjectileImpact1165(projectile, event.getRayTraceResult());
        NeoForge.EVENT_BUS.post(legacy);
        if (legacy.isCanceled()) event.setCanceled(true);
    }

    /**
     * Forge 36's {@code ForgeEventFactory.onProjectileImpact(entity, ray)}, true when it was cancelled. Any entity could ask (a mod's own thrown thing that is no
     * projectile of the game); NeoForge's event is only for a {@link Projectile}, so the others' impact is told to 1.16 and older mods alone.
     */
    public static boolean onProjectileImpact(Entity entity, HitResult ray) {
        if (entity instanceof Projectile projectile) return net.neoforged.neoforge.event.EventHooks.onProjectileImpact(projectile, ray);
        return NeoForge.EVENT_BUS.post(new ProjectileImpact1165(entity, ray)).isCanceled();
    }

    public HitResult getRayTraceResult() {
        return ray;
    }

    public Projectile getProjectile() {
        return getEntity() instanceof Projectile p ? p : null;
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
