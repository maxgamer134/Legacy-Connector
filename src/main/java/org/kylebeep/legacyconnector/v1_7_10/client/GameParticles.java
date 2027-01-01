package org.kylebeep.legacyconnector.v1_7_10.client;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import org.kylebeep.legacyconnector.mixin.ParticleFieldsAccess;
import org.kylebeep.legacyconnector.mixin.ParticleSizeAccess;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads;

/**
 * A particle of the game at the coremod places of the old particle engines' {@code addEffect}. In 1.7.10 and 1.12.2 every particle passed that method; a mod's
 * own ones still do ({@code EffectRenderer}, {@code ParticleManager}), the game's go to its own engine. A hook that takes the particle gets a view with its
 * place, motion, colour, size and age, and what the hook changes in it is given to the particle; the view is of the base class, not of the class the old
 * game had for that kind of particle.
 */
public final class GameParticles {
    private GameParticles() {}

    /** True when a hook drops the particle. */
    public static boolean refused(Particle particle) {
        if (particle == null) return false;
        return refused1710(particle) || refused1122(particle);
    }

    private static boolean refused1710(Particle particle) {
        var site = CoremodSitesHeads.Client.PARTICLE;
        if (!site.listed() || !site.active()) return false;
        var engine = site.wants(0) ? legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().effectRenderer : null;
        View1710 view = site.wants(1) ? new View1710(particle) : null;
        boolean refused = site.cancels(engine, view);
        if (view != null) give(particle, view.before, view.now());
        return refused;
    }

    private static boolean refused1122(Particle particle) {
        var site = CoremodSitesHeads.Client.PARTICLE_1122;
        if (!site.listed() || !site.active()) return false;
        var engine = site.wants(0) ? legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft().effectRenderer : null;
        View1122 view = site.wants(1) ? new View1122(particle) : null;
        boolean refused = site.cancels(engine, view);
        if (view != null) give(particle, view.before, view.now());
        return refused;
    }

    /** What a hook can see and change. The old size is ten times half the side of the square, as {@code renderParticle} multiplied it by 0.1. */
    private record State(double x, double y, double z, double xd, double yd, double zd, float red, float green, float blue, float alpha, int age, int maxAge,
            float gravity, float scale, boolean dead) {}

    private static void give(Particle to, State before, State now) {
        if (now.equals(before)) return;
        var fields = (ParticleFieldsAccess) to;
        if (now.x != before.x || now.y != before.y || now.z != before.z) to.setPos(now.x, now.y, now.z);
        if (now.xd != before.xd || now.yd != before.yd || now.zd != before.zd) to.setParticleSpeed(now.xd, now.yd, now.zd);
        if (now.red != before.red || now.green != before.green || now.blue != before.blue) to.setColor(now.red, now.green, now.blue);
        if (now.alpha != before.alpha) to.setAlpha(now.alpha);
        if (now.age != before.age) fields.legacyconnector$age(now.age);
        if (now.maxAge != before.maxAge) to.setLifetime(now.maxAge);
        if (now.gravity != before.gravity) fields.legacyconnector$gravity(now.gravity);
        if (now.scale != before.scale && to instanceof ParticleSizeAccess size) size.legacyconnector$size(now.scale / 10.0F);
        if (now.dead && !before.dead) to.remove();
    }

    /** 1 for the block atlas, 3 for a particle that draws itself, 0 for the particle sheet. */
    private static int layer(Particle particle) {
        var type = particle.getRenderType();
        return type == ParticleRenderType.TERRAIN_SHEET ? 1 : type == ParticleRenderType.CUSTOM ? 3 : 0;
    }

    private static final class View1710 extends legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
        private final int layer;
        private final State before;

        View1710(Particle of) {
            super(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(of.level), of.getPos().x, of.getPos().y, of.getPos().z);
            var fields = (ParticleFieldsAccess) of;
            setPosition(of.getPos().x, of.getPos().y, of.getPos().z); // the constructor's is a place on a ship
            mcc$set$prevPosX(this, fields.legacyconnector$xo());
            mcc$set$prevPosY(this, fields.legacyconnector$yo());
            mcc$set$prevPosZ(this, fields.legacyconnector$zo());
            mcc$set$motionX(this, fields.legacyconnector$xd());
            mcc$set$motionY(this, fields.legacyconnector$yd());
            mcc$set$motionZ(this, fields.legacyconnector$zd());
            particleRed = fields.legacyconnector$red();
            particleGreen = fields.legacyconnector$green();
            particleBlue = fields.legacyconnector$blue();
            particleAlpha = fields.legacyconnector$alpha();
            particleAge = fields.legacyconnector$age();
            particleMaxAge = of.getLifetime();
            particleGravity = fields.legacyconnector$gravity();
            if (of instanceof ParticleSizeAccess size) particleScale = size.legacyconnector$size() * 10.0F;
            layer = layer(of);
            before = now();
        }

        State now() {
            return new State(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this),
                    particleRed, particleGreen, particleBlue, particleAlpha, particleAge, particleMaxAge, particleGravity, particleScale, mcc$get$isDead(this));
        }

        @Override
        public int getFXLayer() {
            return layer;
        }
    }

    private static final class View1122 extends legacyconnector.v1_12_2.net.minecraft.client.particle.Particle implements org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
        private final int layer;
        private final State before;

        View1122(Particle of) {
            super(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(of.level), of.getPos().x, of.getPos().y, of.getPos().z);
            var fields = (ParticleFieldsAccess) of;
            setPosition(of.getPos().x, of.getPos().y, of.getPos().z); // the constructor's is a place on a ship
            prevPosX = fields.legacyconnector$xo();
            prevPosY = fields.legacyconnector$yo();
            prevPosZ = fields.legacyconnector$zo();
            motionX = fields.legacyconnector$xd();
            motionY = fields.legacyconnector$yd();
            motionZ = fields.legacyconnector$zd();
            particleRed = fields.legacyconnector$red();
            particleGreen = fields.legacyconnector$green();
            particleBlue = fields.legacyconnector$blue();
            particleAlpha = fields.legacyconnector$alpha();
            particleAge = fields.legacyconnector$age();
            particleMaxAge = of.getLifetime();
            particleGravity = fields.legacyconnector$gravity();
            if (of instanceof ParticleSizeAccess size) particleScale = size.legacyconnector$size() * 10.0F;
            layer = layer(of);
            before = now();
        }

        State now() {
            return new State(posX, posY, posZ, motionX, motionY, motionZ, particleRed, particleGreen, particleBlue, particleAlpha, particleAge, particleMaxAge,
                    particleGravity, particleScale, !isAlive());
        }

        @Override
        public int getFXLayer() {
            return layer;
        }
    }
}
