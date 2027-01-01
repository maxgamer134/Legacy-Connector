package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1 ids a mod's own codec still names: the attribute aliases resolve, Forge's NBT ingredient decodes as a NeoForge ingredient. */
class ForgeIds1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void forgeAttributeIdsResolveToTheAttributesThatReplacedThem() {
        ForgeIds1201.aliasAttributes();
        var reach = BuiltInRegistries.ATTRIBUTE.holderByNameCodec().parse(JsonOps.INSTANCE, JsonParser.parseString("\"forge:entity_reach\"")).getOrThrow();
        assertTrue(reach.is(Attributes.ENTITY_INTERACTION_RANGE.unwrapKey().orElseThrow()));
        assertEquals(Attributes.BLOCK_INTERACTION_RANGE.value(), BuiltInRegistries.ATTRIBUTE.get(net.minecraft.resources.ResourceLocation.parse("forge:reach_distance")));
        assertEquals(Attributes.ENTITY_INTERACTION_RANGE.value(), BuiltInRegistries.ATTRIBUTE.get(net.minecraft.resources.ResourceLocation.parse("forge:attack_range")));
        // registered by the layer in the game only
        assertEquals("legacyconnector:step_height_addition", BuiltInRegistries.ATTRIBUTE.resolve(net.minecraft.resources.ResourceLocation.parse("forge:step_height_addition")).toString());
    }

    @Test
    void vanillaIdsOfOlderVersionsResolve() {
        for (var registry : ForgeIds1201.VANILLA.entrySet()) {
            ForgeIds1201.aliasVanilla(registry.getKey());
            var reg = BuiltInRegistries.REGISTRY.get(registry.getKey().location());
            for (var e : registry.getValue().entrySet()) {
                var from = net.minecraft.resources.ResourceLocation.withDefaultNamespace(e.getKey());
                var to = net.minecraft.resources.ResourceLocation.withDefaultNamespace(e.getValue());
                assertTrue(!reg.containsKey(from), "1.21.1 has no " + from);
                assertTrue(reg.containsKey(to), "1.21.1 has " + to);
                assertEquals(reg.getOptional(to), reg.getOptional(from), from.toString());
                assertTrue(org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.registryContainsKey(reg, from), "a mod that asks first is told it is there: " + from);
            }
        }
        assertTrue(!org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat.registryContainsKey(BuiltInRegistries.ITEM,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("no_such_item")));
        var dye = BuiltInRegistries.ITEM.byNameCodec().parse(JsonOps.INSTANCE, JsonParser.parseString("\"minecraft:rose_red\"")).getOrThrow();
        assertEquals(Items.RED_DYE, dye);
    }

    /** The types converted data names come with the layer itself: a pack's kubejs folder has such recipes and loot without a 1.20.1 mod. */
    @Test
    void theTypesConvertedDataNamesAreRegisteredByTheLayer() throws ReflectiveOperationException {
        assertEquals(java.util.Set.of("legacyconnector:old_fluid_data"), types(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.FLUID_INGREDIENT_TYPES));
        assertEquals(java.util.Set.of("legacyconnector:forge_nbt", "legacyconnector:forge_partial_nbt"), types(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.INGREDIENT_TYPES));
        assertEquals(java.util.Set.of("legacyconnector:in_order"), types(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.CONDITION_CODECS));
        assertEquals(java.util.Set.of("legacyconnector:old_attributes"), types(net.minecraft.core.registries.Registries.LOOT_FUNCTION_TYPE));
        assertEquals(java.util.Set.of("legacyconnector:old_place", "legacyconnector:entity_has_properties"), types(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE));
    }

    private static <T> java.util.Set<String> types(net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<T>> key) throws ReflectiveOperationException {
        var registry = new net.minecraft.core.MappedRegistry<T>(key, com.mojang.serialization.Lifecycle.stable());
        var made = net.neoforged.neoforge.registries.RegisterEvent.class.getDeclaredConstructors()[0];
        made.setAccessible(true);
        ForgeIds1201.onRegisterTypes((net.neoforged.neoforge.registries.RegisterEvent) made.newInstance(key, registry));
        return registry.keySet().stream().map(Object::toString).collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void aForgePartialNbtIngredientDecodes() {
        var json = JsonParser.parseString("{\"item\": \"minecraft:diamond_sword\", \"nbt\": \"{Damage: 0}\"}");
        var decoded = org.kylebeep.legacyconnector.v1_20_1.migrate.PartialNbtIngredient1201.TYPE.codec().codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(decoded.test(new ItemStack(Items.DIAMOND_SWORD)));
        assertTrue(!decoded.test(new ItemStack(Items.IRON_SWORD)));
    }

    /** Written and read again as itself (the recipe sync does both), with the number types of its tag. */
    @Test
    void aForgeStrictNbtIngredientGoesBothWays() {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.remember(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(
                BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
        var codec = ForgeIds1201.STRICT_TYPE.codec().codec();
        var read = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"item\":\"minecraft:stick\",\"count\":2,\"nbt\":\"{a:1b,b:[I;1,2],c:{d:2.5f}}\"}")).getOrThrow();
        assertEquals(ForgeIds1201.STRICT_TYPE, read.getType());
        assertEquals(2, read.getItems().findFirst().orElseThrow().getCount());
        write(codec, JsonOps.INSTANCE, read);
        write(codec, net.minecraft.nbt.NbtOps.INSTANCE, read);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> void write(com.mojang.serialization.Codec codec, com.mojang.serialization.DynamicOps<T> ops, Object ingredient) {
        T written = ((com.mojang.serialization.Codec<Object>) codec).encodeStart(ops, ingredient).getOrThrow();
        assertEquals(ingredient, codec.parse(ops, written).getOrThrow());
    }
}
