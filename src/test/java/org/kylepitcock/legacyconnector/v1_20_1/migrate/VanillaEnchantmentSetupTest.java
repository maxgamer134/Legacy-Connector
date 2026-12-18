package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** {@link VanillaEnchantmentSetup}: rarity and slots a mod writes to a vanilla enchantment while it loads reach the generated definition. */
class VanillaEnchantmentSetupTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void standInStartsWithVanillaValues() {
        LegacyEnchantment mending = LegacyEnchantment.ofId(ResourceLocation.withDefaultNamespace("mending"));
        assertSame(mending, LegacyEnchantment.ofId(ResourceLocation.withDefaultNamespace("mending")));
        assertEquals(LegacyEnchantment.Rarity.RARE, mending.rarity);
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        VanillaEnchantmentSetup.contribute(out, List.of(mending));
        assertTrue(out.isEmpty(), "no write, no override");
    }

    @Test
    void writtenRarityAndSlotsGoIntoTheDefinition() {
        LegacyEnchantment sharpness = LegacyEnchantment.ofId(ResourceLocation.withDefaultNamespace("sharpness"));
        sharpness.rarity = LegacyEnchantment.Rarity.VERY_RARE;
        sharpness.slots = new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        VanillaEnchantmentSetup.contribute(out, List.of(sharpness));
        Supplier<byte[]> json = out.get("data/minecraft/enchantment/sharpness.json");
        assertNotNull(json);
        String s = new String(json.get(), StandardCharsets.UTF_8);
        assertTrue(s.contains("\"weight\":1"), s);
        assertTrue(s.contains("\"anvil_cost\":8"), s);
        assertTrue(s.contains("offhand"), s);
        assertTrue(s.contains("\"effects\""), s);
    }
}
