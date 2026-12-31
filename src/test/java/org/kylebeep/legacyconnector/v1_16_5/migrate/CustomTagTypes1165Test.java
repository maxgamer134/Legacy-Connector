package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Forge 36's tags of other registries when the tags are there: its three of the game, and the tags of enchantments, which come from data packs now. */
class CustomTagTypes1165Test {
    private static final ResourceLocation OWN = ResourceLocation.parse("test:sharp");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void leave() {
        MigrateContext.reset();
    }

    private static <T> MappedRegistry<T> copy(ResourceKey<Registry<T>> key) {
        MappedRegistry<T> out = new MappedRegistry<>(key, Lifecycle.stable());
        VanillaRegistries.createLookup().lookupOrThrow(key).listElements().forEach(h -> out.register(h.key(), h.value(), RegistrationInfo.BUILT_IN));
        out.freeze();
        return out;
    }

    private static RegistryAccess world() {
        var enchantments = copy(Registries.ENCHANTMENT);
        enchantments.bindTags(Map.of(TagKey.create(Registries.ENCHANTMENT, OWN), List.of(enchantments.getHolderOrThrow(Enchantments.SHARPNESS))));
        return new RegistryAccess.ImmutableRegistryAccess(Stream.<Registry<?>>concat(BuiltInRegistries.REGISTRY.stream(), Stream.of(enchantments, copy(Registries.DIMENSION_TYPE))).toList());
    }

    @Test
    void forgesOwnThreeAreAlwaysNamed() {
        var names = ForgeTagHandler1165.getCustomTagTypeNames();
        for (String s : List.of("potion", "enchantment", "block_entity_type")) assertTrue(names.contains(ResourceLocation.withDefaultNamespace(s)), names.toString());
        for (String s : List.of("block", "item", "fluid", "entity_type", "mob_effect")) assertFalse(names.contains(ResourceLocation.withDefaultNamespace(s)), names.toString());
    }

    @Test
    void enchantmentTagsAreTheWorlds() {
        TagCollection1171<Enchantment> tags = TagCollection1171.of(Registries.ENCHANTMENT);
        assertNull(tags.getTag(OWN), "the control: no world");
        RegistryAccess world = world();
        MigrateContext.remember(world);
        var tag = tags.getTag(OWN);
        assertNotNull(tag);
        var sharpness = world.registryOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
        assertEquals(List.of(sharpness), tag.getValues());
        assertTrue(tag.contains(sharpness));
        assertTrue(ForgeTagHandler1165.getCustomTagTypes().get(ResourceLocation.withDefaultNamespace("enchantment")).getAllTags().containsKey(OWN));
    }
}
