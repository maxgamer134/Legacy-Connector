package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Half the side of a particle's square, see {@link ParticleFieldsAccess}. Applied only with a coremod's hook on every particle. */
@Mixin(SingleQuadParticle.class)
public interface ParticleSizeAccess {
    @Accessor("quadSize") float legacyconnector$size();

    @Accessor("quadSize") void legacyconnector$size(float size);
}
