package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ItemTooltip1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ClientCompat;

/** A screen's (and a button's) own 1.19.2 methods are asked by a call through the class above, once, and the old bodies call each other as they did. */
class OwnScreenMethods1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    static class Recording extends Screen {
        final List<String> asked = new ArrayList<>();

        Recording() {
            super(Component.empty());
        }
    }

    /** Draws lines and laid out lines its own way, as a screen that keeps its tooltips for later does. */
    static class Collecting extends Recording {
        public void renderTooltip(PoseStack pose, List<Component> lines, Optional<TooltipComponent> image, int x, int y) {
            asked.add("image " + lines.size() + " at " + x + "," + y);
        }

        public void renderTooltip(PoseStack pose, List<?> lines, int x, int y) {
            asked.add("laid out " + lines.size() + " at " + x + "," + y);
        }
    }

    static class OwnLook extends Recording {
        public void renderTooltipInternal(PoseStack pose, List<ClientTooltipComponent> parts, int x, int y) {
            asked.add("internal " + parts.size() + " at " + x + "," + y);
        }
    }

    @Test
    void theOldBodiesCallTheNextMethodOfTheScreen() {
        Collecting s = new Collecting();
        PoseStack pose = new PoseStack();
        List<Component> two = List.of(Component.literal("a"), Component.literal("b"));
        Gui1192.renderTooltip(s, pose, Component.literal("one"), 1, 2);
        Gui1192.renderTooltip(s, pose, two, Optional.empty(), 3, 4);
        Gui1192.renderTooltip(s, pose, two, Optional.empty(), 5, 6, new ItemStack(Items.STICK));
        Gui1192.itemTooltip(new Collecting() {
            public List<Component> getTooltipFromItem(ItemStack stack) {
                s.asked.add("lines of " + stack.getItem());
                return two;
            }

            @Override
            public void renderTooltip(PoseStack p, List<Component> lines, Optional<TooltipComponent> image, int x, int y) {
                s.asked.add("item " + lines.size() + " at " + x + "," + y);
            }
        }, pose, new ItemStack(Items.STICK), 7, 8);
        assertEquals(List.of("laid out 1 at 1,2", "image 2 at 3,4", "image 2 at 5,6", "lines of minecraft:stick", "item 2 at 7,8"), s.asked);
    }

    @Test
    void theInnermostMethodGetsTheLaidOutParts() {
        OwnLook s = new OwnLook();
        Gui1192.renderTooltip(s, new PoseStack(), Component.literal("one"), 1, 2);
        GuiGaps1192.renderTooltipInternal(s, new PoseStack(), List.of(), 3, 4);
        assertEquals(List.of("internal 1 at 1,2", "internal 0 at 3,4"), s.asked);
    }

    @Test
    void theGameAsksForAnItemsTooltipOnlyWhereItPassesAnOwnMethod() {
        assertTrue(ItemTooltip1165.asked(new Collecting()));
        assertTrue(ItemTooltip1165.asked(new OwnLook()));
        assertFalse(OwnTooltips1192.onTheWayOfAnItem(Recording.class));
        assertFalse(OwnTooltips1192.onTheWayOfAnItem(Screen.class));
    }

    @Test
    void aScreensOwnBackgroundIsAsked() {
        Recording at = new Recording() {
            public void renderBackground(PoseStack pose, int offset) {
                asked.add("offset " + offset);
            }
        };
        Gui1192.renderBackground(at, new PoseStack());
        Gui1192.renderBackground(at, new PoseStack(), 5);
        assertEquals(List.of("offset 0", "offset 5"), at.asked);
        Recording plain = new Recording() {
            public void renderBackground(PoseStack pose) {
                asked.add("fading");
            }

            public void renderBackground(GuiGraphicsExtractor graphics) {
                asked.add("fading graphics");
            }
        };
        Gui1192.renderBackground(plain, new PoseStack());
        ClientCompat.renderBackground(plain, null);
        assertEquals(List.of("fading", "fading graphics"), plain.asked);
    }

    @Test
    void aButtonsOwnTextureRowIsAsked() {
        class Status extends Button {
            Status() {
                super(0, 0, 1, 1, Component.empty(), b -> {}, DEFAULT_NARRATION);
            }

            protected int getYImage(boolean hovered) {
                return Focus1192.yImageBody(this, hovered) + 10;
            }
        }
        AbstractWidget status = new Status(), plain = Button.builder(Component.empty(), b -> {}).build();
        assertEquals(12, Focus1192.getYImage(status, true));
        assertEquals(2, Focus1192.getYImage(plain, true));
        assertEquals(1, Focus1192.getYImage(plain, false));
    }
}
