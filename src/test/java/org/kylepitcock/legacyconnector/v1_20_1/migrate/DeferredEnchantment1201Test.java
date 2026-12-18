package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.core.WorldStateReset;

/**
 * An enchantment a 1.20.1 mod looks up while it loads ({@code ForgeRegistries.ENCHANTMENTS.getValue(id)}: enchantments were static then) gets a stand-in
 * that binds to the entry of each world, and re-binds when the next world has other registries; ids no world has are reported.
 */
class DeferredEnchantment1201Test {
    // ids as plain values: a Minecraft class loaded before the bootstrap below would fix FMLEnvironment's dist as null for the other tests of the JVM
    private static ResourceLocation id(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void leaveTheWorld() {
        WorldStateReset.serverStopped();
        LegacyEnchantments.resetDeferred();
    }

    /** A world's registry access whose enchantment {@code id} holds vanilla's value of {@code value} (dimension types make it a world's). */
    private static RegistryAccess world(Map<ResourceLocation, ResourceKey<Enchantment>> entries) {
        var vanilla = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        var enchantments = new MappedRegistry<>(Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        entries.forEach((id, value) -> enchantments.register(ResourceKey.create(Registries.ENCHANTMENT, id), vanilla.getOrThrow(value).value(), RegistrationInfo.BUILT_IN));
        enchantments.freeze();
        var dimensions = new MappedRegistry<>(Registries.DIMENSION_TYPE, com.mojang.serialization.Lifecycle.stable());
        dimensions.freeze();
        return new RegistryAccess.ImmutableRegistryAccess(List.of(enchantments, dimensions)).freeze();
    }

    @Test
    void aLookupWhileModsLoadIsAStandInThatDoesNothingYet() {
        assertFalse(LegacyEnchantments.liveRegistry());
        LegacyEnchantment unbreaking = LegacyEnchantments.deferred(id("unbreaking"));
        assertNotNull(unbreaking, "vanilla's enchantments exist in every world");
        assertSame(unbreaking, LegacyEnchantments.deferred(id("unbreaking")), "one stand-in per id");
        assertEquals(id("unbreaking"), unbreaking.wrappedId());
        assertEquals(1, unbreaking.getMaxLevel());
        assertFalse(unbreaking.isCurse());
        assertFalse(unbreaking.isTreasureOnly());
        assertEquals("enchantment.minecraft.unbreaking", unbreaking.getDescriptionId());
        assertNull(LegacyEnchantments.deferred(ResourceLocation.withDefaultNamespace("no_such_enchantment")), "not one of vanilla's");
        assertNull(LegacyEnchantments.deferred(ResourceLocation.fromNamespaceAndPath("absentmod", "zap")), "no loaded mod has that namespace");
        assertTrue(LegacyEnchantments.deferredLookups() >= 2, "lookups are counted");
        // through the Forge registry: a 1.20.1 name 1.21 changed answers under the new one
        Object sweeping = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getValue(id("sweeping"));
        assertNotNull(sweeping);
        assertEquals(id("sweeping_edge"), ((LegacyEnchantment) sweeping).wrappedId());
        // containsKey agrees with getValue (a loot function checks it first and rejected every vanilla enchantment)
        assertTrue(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.containsKey(id("feather_falling")));
        assertFalse(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.containsKey(id("no_such_enchantment")));
    }

    @Test
    void theStandInBindsToEachWorldAndReBindsInTheNext() {
        LegacyEnchantment unbreaking = LegacyEnchantments.deferred(id("unbreaking"));
        LegacyEnchantment protection = LegacyEnchantments.deferred(id("protection"));

        MigrateContext.remember(world(Map.of(id("unbreaking"), Enchantments.UNBREAKING, id("protection"), Enchantments.PROTECTION)));
        assertTrue(LegacyEnchantments.liveRegistry());
        assertEquals(3, unbreaking.getMaxLevel(), "bound to the world's entry");
        assertEquals(4, protection.getMaxLevel());
        assertNull(LegacyEnchantments.deferred(id("unbreaking")), "with a world, the lookup is the registry's own");
        assertTrue(LegacyEnchantments.reportUnresolved().isEmpty());
        // the world's wrapper of the same enchantment and the stand-in are equal both ways, with one hash (lists and maps of a mod find either)
        LegacyEnchantment live = LegacyEnchantments.lookupLegacy(id("unbreaking"));
        assertNotNull(live);
        assertEquals(live, unbreaking);
        assertEquals(unbreaking, live);
        assertEquals(live.hashCode(), unbreaking.hashCode());
        assertTrue(List.of(unbreaking).contains(live));

        // the next world (another single-player save, or a server with other data packs): unbreaking now holds efficiency's data, protection is gone
        WorldStateReset.serverStopped();
        assertEquals(1, unbreaking.getMaxLevel(), "between worlds it does nothing");
        MigrateContext.remember(world(Map.of(id("unbreaking"), Enchantments.EFFICIENCY)));
        assertEquals(5, unbreaking.getMaxLevel(), "re-bound to the new world's entry");
        assertEquals(1, protection.getMaxLevel());
        assertEquals(List.of(id("protection")), LegacyEnchantments.reportUnresolved(), "an id the world lacks is a reported loss");
    }
}
