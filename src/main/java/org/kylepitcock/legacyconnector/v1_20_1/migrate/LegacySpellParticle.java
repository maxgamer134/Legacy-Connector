package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpellParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * Stand-ins for 1.20.1's {@code SpellParticle.MobProvider} and {@code SpellParticle.AmbientMobProvider}, which 1.21.1 dropped (the mob effect
 * particle takes its colour from a {@code ColorParticleOption} now). As in 1.20.1, a simple particle type's speed arguments are the particle's
 * red, green and blue; the ambient one is drawn at alpha 0.15. A mod registering its own particle type with one of them got nothing but a
 * missing class before.
 */
public class LegacySpellParticle extends SpellParticle {
    LegacySpellParticle(ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed, sprites);
    }

    /** The particle a 1.20.1 mob provider made: speeds as colour, and alpha when the provider set one. */
    static Particle colored(ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites, float alpha) {
        LegacySpellParticle particle = new LegacySpellParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, sprites);
        particle.setColor((float) xSpeed, (float) ySpeed, (float) zSpeed);
        if (alpha < 1.0F) particle.setAlpha(alpha);
        return particle;
    }

    /** {@code SpellParticle.MobProvider} of 1.20.1. */
    public static class MobProvider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprite;

        public MobProvider(SpriteSet sprites) {
            this.sprite = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
            return colored(level, x, y, z, xSpeed, ySpeed, zSpeed, sprite, 1.0F);
        }
    }

    /** {@code SpellParticle.AmbientMobProvider} of 1.20.1 (a beacon's or a conduit's effect: faint). */
    public static class AmbientMobProvider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprite;

        public AmbientMobProvider(SpriteSet sprites) {
            this.sprite = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
            return colored(level, x, y, z, xSpeed, ySpeed, zSpeed, sprite, 0.15F);
        }
    }
}
