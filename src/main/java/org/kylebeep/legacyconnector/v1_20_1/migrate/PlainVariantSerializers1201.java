package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.animal.feline.CatVariant;
import net.minecraft.world.entity.animal.frog.FrogVariant;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * {@code EntityDataSerializers.CAT_VARIANT} and {@code FROG_VARIANT} for jars up to 1.20.1: the entity data held the variant itself; 1.21.1's serializers
 * of those names carry a {@code Holder}, so a mod's own data of a plain variant failed with a {@code ClassCastException} when it was sent to a client.
 */
public final class PlainVariantSerializers1201 {
    private PlainVariantSerializers1201() {}

    /** Built on first use. */
    private static final class Built {
        static final EntityDataSerializer<CatVariant> CAT = EntityDataSerializer.forValueType(ByteBufCodecs.registry(Registries.CAT_VARIANT));
        static final EntityDataSerializer<FrogVariant> FROG = EntityDataSerializer.forValueType(ByteBufCodecs.registry(Registries.FROG_VARIANT));
    }

    public static EntityDataSerializer<CatVariant> catVariant() {
        return Built.CAT;
    }

    public static EntityDataSerializer<FrogVariant> frogVariant() {
        return Built.FROG;
    }

    public static void register(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, helper -> {
            helper.register(Identifier.fromNamespaceAndPath("legacyconnector", "plain_cat_variant"), Built.CAT);
            helper.register(Identifier.fromNamespaceAndPath("legacyconnector", "plain_frog_variant"), Built.FROG);
        });
    }
}
