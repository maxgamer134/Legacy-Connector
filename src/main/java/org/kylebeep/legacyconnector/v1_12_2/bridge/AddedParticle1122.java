package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * A particle kind a 1.12.2 mod added to {@code EnumParticleTypes}. 1.12.2 passed a kind on by its number, from the world to the renderer and from the
 * server to the client, and the client asked the factory registered for that number. The modern game passes a registered particle type on: this one,
 * which holds the number and the arguments. The client's provider asks the legacy {@code ParticleManager}.
 */
public record AddedParticle1122(int id, List<Integer> arguments) implements ParticleOptions {
    public static final MapCodec<AddedParticle1122> CODEC = RecordCodecBuilder.mapCodec(in -> in.group(
            Codec.INT.fieldOf("id").forGetter(AddedParticle1122::id),
            Codec.INT.listOf().optionalFieldOf("arguments", List.of()).forGetter(AddedParticle1122::arguments)).apply(in, AddedParticle1122::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, AddedParticle1122> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AddedParticle1122::id,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), AddedParticle1122::arguments,
            AddedParticle1122::new);

    /** Never bound by the particle setting or the distance by itself: the kind's own flag is passed with each particle, as in 1.12.2. */
    public static final ParticleType<AddedParticle1122> TYPE = new ParticleType<>(false) {
        @Override
        public MapCodec<AddedParticle1122> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<? super RegistryFriendlyByteBuf, AddedParticle1122> streamCodec() {
            return STREAM_CODEC;
        }
    };

    public static final DeferredRegister<ParticleType<?>> REGISTER = DeferredRegister.create(Registries.PARTICLE_TYPE, "legacyconnector");

    static {
        REGISTER.register("added_particle_1122", () -> TYPE);
    }

    public static AddedParticle1122 of(int id, int[] arguments) {
        return new AddedParticle1122(id, arguments == null ? List.of() : java.util.Arrays.stream(arguments).boxed().toList());
    }

    public int[] argumentArray() {
        return arguments.stream().mapToInt(Integer::intValue).toArray();
    }

    @Override
    public ParticleType<?> getType() {
        return TYPE;
    }
}
