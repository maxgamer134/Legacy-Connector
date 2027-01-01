package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code Enchantment.areCompatible} with a mod's own enchantment: up to 1.20.1 both objects were asked, whichever of them was the game's. */
class EnchantmentCompatibility1201Test {
    private static class Ench extends LegacyEnchantment {
        Ench() {
            super(Rarity.COMMON, LegacyEnchantmentCategory.WEAPON, new EquipmentSlot[] {EquipmentSlot.MAINHAND});
        }
    }

    /** Refuses sharpness by the constant, as mods write it, and mending while the switch is on. */
    private static final class Keen extends Ench {
        static boolean noMending;

        @Override
        protected boolean checkCompatibility(LegacyEnchantment other) {
            return super.checkCompatibility(other) && other != HolderCompat.enchantment(Enchantments.SHARPNESS)
                    && !(noMending && other == HolderCompat.enchantment(Enchantments.MENDING));
        }
    }

    /** A mod's sword enchantment of the game's damage class that itself refuses nothing. */
    private static final class Blunt extends LegacyDamageEnchantment {
        Blunt() {
            super(Rarity.COMMON, 0, EquipmentSlot.MAINHAND);
        }

        @Override
        protected boolean checkCompatibility(LegacyEnchantment other) {
            return true;
        }
    }

    /** The same for the protection class. */
    private static final class Padding extends LegacyProtectionEnchantment {
        Padding() {
            super(Rarity.COMMON, Type.ALL, EquipmentSlot.CHEST);
        }

        @Override
        protected boolean checkCompatibility(LegacyEnchantment other) {
            return true;
        }
    }

    private static MappedRegistry<Enchantment> world;

    private static MappedRegistry<Enchantment> registry() {
        var registry = new MappedRegistry<>(Registries.ENCHANTMENT, Lifecycle.stable());
        for (String id : List.of("minecraft:sharpness", "minecraft:smite", "minecraft:mending", "minecraft:protection", "minecraft:feather_falling",
                "compattest:keen", "compattest:blunt", "compattest:padding")) {
            var definition = Enchantment.definition(HolderSet.empty(), 1, 5, Enchantment.constantCost(1), Enchantment.constantCost(2), 1);
            registry.register(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse(id)),
                    new Enchantment(Component.literal(id), definition, HolderSet.empty(), DataComponentMap.EMPTY), RegistrationInfo.BUILT_IN);
        }
        registry.freeze();
        return registry;
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (var e : Map.of("keen", new Keen(), "blunt", new Blunt(), "padding", new Padding()).entrySet()) {
            Registry.register(LegacyEnchantments.REGISTRY, ResourceLocation.fromNamespaceAndPath("compattest", e.getKey()), e.getValue());
        }
        world = registry();
        var dimensions = new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        dimensions.freeze();
        MigrateContext.remember(new RegistryAccess.ImmutableRegistryAccess(List.of(world, dimensions)).freeze());
    }

    @AfterAll
    static void leave() {
        MigrateContext.reset();
    }

    private static Holder<Enchantment> holder(Registry<Enchantment> from, String id) {
        return from.getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse(id)));
    }

    /** What both orders answer; the entry's own data refuses nothing here. */
    private static boolean fit(Registry<Enchantment> from, String a, String b) {
        boolean one = LegacyEnchantmentViews.compatible(holder(from, a), holder(from, b), true);
        assertSame(one, LegacyEnchantmentViews.compatible(holder(from, b), holder(from, a), true), "the order does not matter");
        return one;
    }

    @Test
    void aModsEnchantmentRefusesTheGames() {
        assertFalse(fit(world, "compattest:keen", "minecraft:sharpness"));
        assertTrue(fit(world, "compattest:keen", "minecraft:smite"));
    }

    @Test
    void itsAnswerMayChangeWhileTheGameRuns() {
        assertTrue(fit(world, "compattest:keen", "minecraft:mending"));
        Keen.noMending = true;
        try {
            assertFalse(fit(world, "compattest:keen", "minecraft:mending"));
        } finally {
            Keen.noMending = false;
        }
    }

    @Test
    void theGamesEnchantmentRefusesAModsOfItsClass() {
        assertFalse(fit(world, "minecraft:sharpness", "compattest:blunt"));
        assertTrue(fit(world, "minecraft:mending", "compattest:blunt"));
        assertFalse(fit(world, "minecraft:protection", "compattest:padding"));
        assertTrue(fit(world, "minecraft:feather_falling", "compattest:padding"), "feather falling goes with every other protection");
    }

    @Test
    void aStackOfTheOtherSidesRegistryMeetsTheSameConstants() {
        assertFalse(fit(registry(), "compattest:keen", "minecraft:sharpness"));
    }

    @Test
    void twoOfTheGamesKeepTheirData() {
        for (boolean original : new boolean[] {true, false}) {
            assertSame(original, LegacyEnchantmentViews.compatible(holder(world, "minecraft:sharpness"), holder(world, "minecraft:mending"), original));
        }
    }
}
