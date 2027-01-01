package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The fields of a particle that a coremod's hook on every particle sees and may change ({@code GameParticles}). Applied only with such a hook. */
@Mixin(Particle.class)
public interface ParticleFieldsAccess {
    @Accessor("xo") double legacyconnector$xo();

    @Accessor("yo") double legacyconnector$yo();

    @Accessor("zo") double legacyconnector$zo();

    @Accessor("xd") double legacyconnector$xd();

    @Accessor("yd") double legacyconnector$yd();

    @Accessor("zd") double legacyconnector$zd();

    @Accessor("rCol") float legacyconnector$red();

    @Accessor("gCol") float legacyconnector$green();

    @Accessor("bCol") float legacyconnector$blue();

    @Accessor("alpha") float legacyconnector$alpha();

    @Accessor("age") int legacyconnector$age();

    @Accessor("age") void legacyconnector$age(int age);

    @Accessor("gravity") float legacyconnector$gravity();

    @Accessor("gravity") void legacyconnector$gravity(float gravity);
}
