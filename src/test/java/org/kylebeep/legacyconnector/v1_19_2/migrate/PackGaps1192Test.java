package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.resource.PathPackResources;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory;

/**
 * Members of the 1.19.2 API the layer's stand-ins lacked (whole-pack link audit of a 1.19.2 pack): a widget's virtual {@code renderBg}, Forge 43's
 * enchanted-book tab check, the {@code PathPackResources.hasResource(name)} a datapack overrides and calls, Forge's registry log marker.
 */
class PackGaps1192Test {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A jar's widget without the hook: the empty 1.19.2 hook. */
    static class Plain extends AbstractWidget {
        Plain() {
            super(0, 0, 20, 20, Component.empty());
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {}

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {}
    }

    /** A subclass that overrides the hook (a slider drawing its knob there). */
    static class Knob extends Plain {
        int calls;
        int lastX;

        protected void renderBg(PoseStack pose, Minecraft minecraft, int mouseX, int mouseY) {
            calls++;
            lastX = mouseX;
        }
    }

    @Test
    void aVirtualRenderBgReachesTheReceiversOverrideOrNothing() {
        Knob knob = new Knob();
        ClientGaps1192.renderBg(knob, new PoseStack(), null, 7, 9);
        assertEquals(1, knob.calls);
        assertEquals(7, knob.lastX);
        ClientGaps1192.renderBg(new Plain(), new PoseStack(), null, 0, 0);
    }

    static class Ench extends LegacyEnchantment {
        boolean books = true;

        Ench(LegacyEnchantmentCategory category) {
            super(Rarity.COMMON, category, new EquipmentSlot[] {EquipmentSlot.MAINHAND});
        }

        @Override
        public boolean isAllowedOnBooks() {
            return books;
        }
    }

    @Test
    void anEnchantedBookIsInTheTabsOfItsCategoryAndTheSearchTab() {
        Ench weapon = new Ench(LegacyEnchantmentCategory.WEAPON);
        assertTrue(weapon.allowedInCreativeTab(Items.ENCHANTED_BOOK, LegacyCreativeModeTab1192.TAB_COMBAT));
        assertFalse(weapon.allowedInCreativeTab(Items.ENCHANTED_BOOK, LegacyCreativeModeTab1192.TAB_TOOLS));
        assertTrue(weapon.allowedInCreativeTab(Items.ENCHANTED_BOOK, LegacyCreativeModeTab1192.TAB_SEARCH));
        assertFalse(new Ench(null).allowedInCreativeTab(Items.ENCHANTED_BOOK, LegacyCreativeModeTab1192.TAB_SEARCH));
        weapon.books = false;
        assertFalse(weapon.allowedInCreativeTab(Items.ENCHANTED_BOOK, LegacyCreativeModeTab1192.TAB_SEARCH));
    }

    /** A datapack over a folder that also answers for its generated pack.mcmeta, asking the plain answer for every other file. */
    static class Generated extends PathPackResources {
        Generated(Path root) {
            super(new PackLocationInfo("mod/generated", Component.literal("generated"), PackSource.BUILT_IN, Optional.empty()), true, root);
        }

        @Override
        public boolean hasResource(String name) {
            return name.equals("pack.mcmeta") || super.hasResource(name);
        }

        boolean has(String name) {
            return hasResource(name);
        }
    }

    @Test
    void aPacksHasResourceAsksTheFile() throws Exception {
        Path root = Files.createTempDirectory("legacyconnector-has-resource-");
        try {
            Files.createDirectories(root.resolve("data/gen/recipes"));
            Files.writeString(root.resolve("data/gen/recipes/a.json"), "{}");
            try (Generated pack = new Generated(root)) {
                assertTrue(pack.has("data/gen/recipes/a.json"));
                assertFalse(pack.has("data/gen/recipes/b.json"));
                assertTrue(pack.has("pack.mcmeta"));
            }
        } finally {
            try (var walk = Files.walk(root)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    @Test
    void forgesRegistryMarkerIsThere() {
        assertEquals("REGISTRIES", ForgeRegistry.REGISTRIES.getName());
    }
}
