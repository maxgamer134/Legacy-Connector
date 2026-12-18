package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.19.2 {@code RegistryOps.create(ops, registryAccess)}: a {@code #tag} the registry does not hold decodes as that (empty) tag, as in 1.19.2. */
class RegistryOps1192Test {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void tagNoPackFillsDecodesAsThatTag() {
        RegistryAccess access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        Codec<HolderSet<Item>> codec = RegistryCodecs.homogeneousList(Registries.ITEM);
        JsonPrimitive json = new JsonPrimitive("#legacyconnector_test:pure_ores/sources/absent");

        // what 1.21.1's own ops do: the registry holds no such tag, the file fails
        DataResult<HolderSet<Item>> modern = codec.parse(RegistryOps.create(JsonOps.INSTANCE, access), json);
        assertTrue(modern.error().isPresent(), "1.21.1 ops report the tag as missing");

        DataResult<HolderSet<Item>> legacy = codec.parse(RegistryOps1192.create(JsonOps.INSTANCE, access), json);
        HolderSet<Item> set = legacy.getOrThrow();
        assertTrue(set instanceof HolderSet.Named<Item>);
        assertEquals(TagKey.create(Registries.ITEM, ResourceLocation.parse("legacyconnector_test:pure_ores/sources/absent")),
                ((HolderSet.Named<Item>) set).key());
        assertEquals(0, set.size());
    }

    @Test
    void elementsStillResolveThroughTheRegistry() {
        RegistryAccess access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        Codec<HolderSet<Item>> codec = RegistryCodecs.homogeneousList(Registries.ITEM);
        HolderSet<Item> set = codec.parse(RegistryOps1192.create(JsonOps.INSTANCE, access), new JsonPrimitive("minecraft:stick")).getOrThrow();
        assertEquals(1, set.size());
        assertEquals(net.minecraft.world.item.Items.STICK, set.get(0).value());
        // and the decoded set writes back under the same ops
        assertEquals(new JsonPrimitive("minecraft:stick"),
                codec.encodeStart(RegistryOps1192.create(JsonOps.INSTANCE, access), set).getOrThrow());
    }
}
