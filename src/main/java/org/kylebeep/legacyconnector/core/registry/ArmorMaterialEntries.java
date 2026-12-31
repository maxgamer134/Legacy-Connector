package org.kylebeep.legacyconnector.core.registry;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorMaterial;
import net.neoforged.neoforge.internal.CommonModLoader;

/**
 * The armour materials the layer makes for legacy armour, as entries of {@code minecraft:armor_material}. 1.21.1 takes every material to be registered: a
 * native mod asks any armour item for its material's key and looks the key up. The id has to come out the same on a client and a dedicated server (the
 * registry is compared when they join), so it may not depend on anything only one side has.
 */
public final class ArmorMaterialEntries {
    private ArmorMaterialEntries() {}

    /**
     * Registers {@code material} as {@code wanted}, or as {@code wanted_2}, {@code wanted_3}, ... when taken. Until the game has finished registering, the
     * entry is there at once, with the registry opened for it where it is closed: NeoForge constructs mods before it opens the registries, and legacy mods
     * make items then. What is registered stays when the registry opens and is in what NeoForge freezes, and the item holds the one holder the registry has.
     * Once registering is over an item made now never enters the item registry (and may be made on one side alone): a holder with no key, outside the
     * registry.
     */
    public static synchronized Holder<ArmorMaterial> register(ResourceLocation wanted, ArmorMaterial material) {
        if (CommonModLoader.areRegistriesLoaded()) return Holder.direct(material);
        ResourceLocation id = wanted;
        for (int n = 2; BuiltInRegistries.ARMOR_MATERIAL.containsKey(id); n++) id = wanted.withSuffix("_" + n);
        MappedRegistry<ArmorMaterial> registry = (MappedRegistry<ArmorMaterial>) BuiltInRegistries.ARMOR_MATERIAL;
        boolean frozen = registry.frozen;
        registry.frozen = false;
        try {
            return Registry.registerForHolder(registry, id, material);
        } finally {
            registry.frozen = frozen;
        }
    }

    /**
     * For an item that has to have a key ({@code AnimalArmorItem} reads it in its constructor): {@code held} itself when it has one, else a holder of its
     * material that answers {@code key} without being an entry of the registry.
     */
    public static Holder<ArmorMaterial> withKey(Holder<ArmorMaterial> held, ResourceLocation key) {
        return held.unwrapKey().isPresent() ? held : new Outside(ResourceKey.create(BuiltInRegistries.ARMOR_MATERIAL.key(), key), held.value());
    }

    private record Outside(ResourceKey<ArmorMaterial> key, ArmorMaterial value) implements Holder<ArmorMaterial> {
        @Override
        public boolean isBound() {
            return true;
        }

        @Override
        public boolean is(ResourceLocation id) {
            return key.location().equals(id);
        }

        @Override
        public boolean is(ResourceKey<ArmorMaterial> other) {
            return key.equals(other);
        }

        @Override
        public boolean is(Predicate<ResourceKey<ArmorMaterial>> predicate) {
            return predicate.test(key);
        }

        @Override
        public boolean is(TagKey<ArmorMaterial> tag) {
            return false;
        }

        @Override
        public boolean is(Holder<ArmorMaterial> other) {
            return other.value() == value;
        }

        @Override
        public Stream<TagKey<ArmorMaterial>> tags() {
            return Stream.empty();
        }

        @Override
        public Either<ResourceKey<ArmorMaterial>, ArmorMaterial> unwrap() {
            return Either.left(key);
        }

        @Override
        public Optional<ResourceKey<ArmorMaterial>> unwrapKey() {
            return Optional.of(key);
        }

        @Override
        public Kind kind() {
            return Kind.REFERENCE;
        }

        @Override
        public boolean canSerializeIn(HolderOwner<ArmorMaterial> owner) {
            return true;
        }
    }
}
