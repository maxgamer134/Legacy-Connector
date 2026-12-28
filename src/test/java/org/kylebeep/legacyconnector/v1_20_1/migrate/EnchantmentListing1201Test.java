package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.Enchantment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/**
 * 1.20.1's {@code ForgeRegistries.ENCHANTMENTS} listed vanilla's enchantments with the mods' own. The legacy registry holds only the latter, so a mod
 * that walks the registry (an enchanting table choosing from it, a per-enchantment config filled when the mod loads) never saw a vanilla one and found
 * nothing for it later. The listing now holds them, before a world (stand-ins by id) and with one (the world's entries), and an entry listed before the
 * world is found again by the world's own enchantment (a map filled while the mod loads, read in a world).
 */
class EnchantmentListing1201Test {
    private static Identifier id(String path) {
        return Identifier.withDefaultNamespace(path);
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

    private static RegistryAccess world(List<String> paths) {
        var vanilla = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        var enchantments = new MappedRegistry<>(Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        for (String p : paths) {
            ResourceKey<Enchantment> k = ResourceKey.create(Registries.ENCHANTMENT, id(p));
            enchantments.register(k, vanilla.getOrThrow(k).value(), RegistrationInfo.BUILT_IN);
        }
        enchantments.freeze();
        var dimensions = new MappedRegistry<>(Registries.DIMENSION_TYPE, com.mojang.serialization.Lifecycle.stable());
        dimensions.freeze();
        return new RegistryAccess.ImmutableRegistryAccess(List.of(enchantments, dimensions)).freeze();
    }

    @Test
    void beforeAWorldTheListingHoldsVanillasEnchantmentsInOrder() {
        var registry = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS;
        List<LegacyEnchantment> all = List.copyOf(registry.getValues());
        assertTrue(all.size() >= 40, "vanilla's enchantments: " + all.size());
        assertEquals(id("protection"), all.get(0).wrappedId(), "vanilla's order");
        assertTrue(registry.getKeys().contains(id("fortune")));
        int walked = 0;
        for (LegacyEnchantment ignored : registry) walked++;
        assertEquals(all.size(), walked, "the iterator walks the same listing");
    }

    @Test
    void aMapFilledBeforeTheWorldIsFoundByTheWorldsEnchantment() {
        Map<LegacyEnchantment, String> info = new HashMap<>();
        for (LegacyEnchantment e : legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS) info.put(e, String.valueOf(e.wrappedId()));
        RegistryAccess world = world(List.of("protection", "fortune", "efficiency"));
        MigrateContext.remember(world);
        var fortune = world.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, id("fortune")));
        assertEquals("minecraft:fortune", info.get(LegacyEnchantment.of(fortune)));
        // with the world, the listing is the world's entries
        List<LegacyEnchantment> all = List.copyOf(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getValues());
        // (vanilla's: another test of the JVM may have registered a legacy enchantment of its own, listed after)
        assertEquals(List.of(id("protection"), id("fortune"), id("efficiency")), all.stream().map(LegacyEnchantment::wrappedId)
                .filter(i -> i != null && i.getNamespace().equals("minecraft")).toList());
        assertNotNull(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS.getEntries().stream()
                .filter(e -> e.getKey().identifier().equals(id("efficiency"))).findAny().orElse(null));
    }

    /**
     * A mod's own object registered under an id the world's registry also has (Forge: a replacement of a vanilla enchantment) is what legacy code is
     * handed for that id, as Forge's registry answered: a mixin's rebuilt {@code Map<Enchantment, Integer>} of an item's enchantments keys it, so a
     * map the mod filled from the registry finds it again.
     */
    @Test
    void aModsReplacementIsWhatTheRebuiltEnchantmentMapHolds() {
        Identifier probe = Identifier.fromNamespaceAndPath("lctest", "replaced_sharpness");
        LegacyEnchantment replacement = new LegacyEnchantment(LegacyEnchantment.Rarity.COMMON, LegacyEnchantmentCategory.WEAPON,
                new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.MAINHAND});
        if (!LegacyEnchantments.REGISTRY.containsKey(probe)) net.minecraft.core.Registry.register(LegacyEnchantments.REGISTRY, probe, replacement);
        else replacement = LegacyEnchantments.REGISTRY.getValue(probe);
        var vanilla = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        var enchantments = new MappedRegistry<>(Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        enchantments.register(ResourceKey.create(Registries.ENCHANTMENT, probe), vanilla.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS).value(),
                RegistrationInfo.BUILT_IN);
        enchantments.freeze();
        var holder = enchantments.getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, probe));
        var stack = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        stack.set(holder, 3);
        Map<LegacyEnchantment, Integer> map = MixinTargetCompat.enchantmentMap(stack.toImmutable());
        assertEquals(Map.of(replacement, 3), map);
    }

    /**
     * Before a world exists (a mod's common setup filling a map from the registry), a mod's replacement of a vanilla enchantment is listed for that
     * id, not the stand-in: a lookup by name answers the replacement, so the map must hold the same object.
     */
    @Test
    void beforeAWorldAModsReplacementIsListedForItsVanillaId() {
        Identifier replaced = id("luck_of_the_sea");
        LegacyEnchantment replacement;
        if (!LegacyEnchantments.REGISTRY.containsKey(replaced)) {
            replacement = new LegacyEnchantment(LegacyEnchantment.Rarity.RARE, LegacyEnchantmentCategory.FISHING_ROD,
                    new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.MAINHAND});
            net.minecraft.core.Registry.register(LegacyEnchantments.REGISTRY, replaced, replacement);
        } else {
            replacement = LegacyEnchantments.REGISTRY.getValue(replaced);
        }
        // in the game a lookup by name (ForgeRegistries.ENCHANTMENTS.getValue) answers the legacy registry's entry
        LegacyEnchantment byName = LegacyEnchantments.REGISTRY.getValue(replaced);
        Map<LegacyEnchantment, String> filled = new HashMap<>();
        for (LegacyEnchantment e : LegacyEnchantments.all()) filled.put(e, "info");
        assertTrue(filled.containsKey(byName), "the entry a lookup by name answers is a key of the map filled from the listing");
        assertTrue(LegacyEnchantments.all().stream().anyMatch(e -> e == replacement), "the replacement itself is listed");
        assertEquals(1, LegacyEnchantments.allIds().stream().filter(replaced::equals).count(), "its id once");
        assertEquals(LegacyEnchantments.all().size(), LegacyEnchantments.allIds().size(), "no second entry for the id");
    }
}
