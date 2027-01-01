package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.ParticleArgument;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat;
import org.spongepowered.asm.mixin.Mixin;

/** The options of an old mod's particle in a command are read by the mod ({@link ApiCompat#particleFromCommand}). */
@Mixin(ParticleArgument.class)
public abstract class ParticleArgumentOldText1201Mixin {
    @WrapMethod(method = "readParticle(Lcom/mojang/brigadier/StringReader;Lnet/minecraft/core/particles/ParticleType;Lnet/minecraft/core/HolderLookup$Provider;)"
            + "Lnet/minecraft/core/particles/ParticleOptions;")
    private static ParticleOptions legacyconnector$modReads(StringReader reader, ParticleType<?> type, HolderLookup.Provider registries, Operation<ParticleOptions> original)
            throws CommandSyntaxException {
        ParticleOptions own = ApiCompat.particleFromCommand(type, reader);
        return own != null ? own : original.call(reader, type, registries);
    }
}
