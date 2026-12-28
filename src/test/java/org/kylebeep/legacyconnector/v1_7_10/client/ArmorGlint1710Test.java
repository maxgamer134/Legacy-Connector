package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Enchanted 1.7.10 armor glints when worn: its boxes once more, on the same corners, in the game's armor glint. */
class ArmorGlint1710Test {
    private static final String GLINT = "armor_entity_glint";

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static void box() {
        var part = new legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase() {});
        part.addBox(-4, 0, -2, 8, 12, 4);
        part.rotateAngleX = 0.3F;
        part.render(0.0625F);
    }

    /** The corners by render type: {@code armor} as a piece of armor, then {@code glint} as the glint over it. */
    private static Map<String, List<String>> drawn(Runnable armor, Runnable glint) {
        Map<String, List<String>> got = new TreeMap<>();
        MultiBufferSource buffers = type -> new Corners(got.computeIfAbsent(name(type.toString()), k -> new ArrayList<>()));
        var pose = new PoseStack();
        pose.translate(0.1F, 1.7F, -0.3F);
        RenderContext.beginWorld(pose, buffers, 0, OverlayTexture.NO_OVERLAY);
        try {
            RenderContext.setArmorLayering(true);
            armor.run();
            RenderContext.drawArmorGlint(pose, buffers, 0, OverlayTexture.NO_OVERLAY, glint);
        } finally {
            RenderContext.setArmorLayering(false);
            RenderContext.end();
        }
        return got;
    }

    private static String name(String type) {
        return type.contains(GLINT) ? GLINT : type.contains("armor_cutout_no_cull") ? "armor" : type;
    }

    @Test
    void theGlintLiesOnTheArmorsOwnCorners() {
        var got = drawn(ArmorGlint1710Test::box, ArmorGlint1710Test::box);
        assertEquals(Set.of("armor", GLINT), got.keySet());
        assertEquals(24, got.get("armor").size());
        assertEquals(got.get("armor"), got.get(GLINT));
    }

    /** A model that blends its glowing parts or draws unlit does the same in the second run. */
    @Test
    void whatTheModelSetsDoesNotChangeTheGlint() {
        var got = drawn(ArmorGlint1710Test::box, () -> {
            RenderContext.setLighting(false);
            RenderContext.setBlend(true);
            RenderContext.setBlendFunc(770, 1);
            RenderContext.color(1, 1, 1, 0.5F);
            box();
            RenderContext.setBlendFunc(770, 771);
            RenderContext.setBlend(false);
            RenderContext.setLighting(true);
        });
        assertEquals(Set.of("armor", GLINT), got.keySet());
        assertEquals(got.get("armor"), got.get(GLINT));
    }

    /** Raw geometry of a model is not drawn over itself a second time. */
    @Test
    void rawGeometryIsLeftOut() {
        var got = drawn(() -> {}, () -> {
            var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
            t.startDrawingQuads();
            t.addVertexWithUV(0, 0, 0, 0, 0);
            t.addVertexWithUV(1, 0, 0, 1, 0);
            t.addVertexWithUV(1, 1, 0, 1, 1);
            t.addVertexWithUV(0, 1, 0, 0, 1);
            t.draw();
        });
        assertEquals(Map.of(), got);
    }

    @Test
    void aFailingModelEndsTheGlint() {
        assertThrows(IllegalStateException.class, () -> drawn(() -> {}, () -> {
            throw new IllegalStateException();
        }));
        assertEquals(Set.of("armor"), drawn(ArmorGlint1710Test::box, () -> {}).keySet());
    }

    /** RenderPlayer and RenderBiped of 1.7.10 asked isItemEnchanted. */
    @Test
    void onlyEnchantedArmorGlints() {
        assertFalse(glints(new ItemStack(Items.STICK)));
        assertFalse(glints(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE))); // hasEffect alone
        var stack = new ItemStack(Items.STICK);
        var cost = Enchantment.constantCost(1);
        stack.enchant(Holder.direct(Enchantment.enchantment(Enchantment.definition(HolderSet.direct(), 1, 1, cost, cost, 1, EquipmentSlotGroup.ANY))
                .build(Identifier.withDefaultNamespace("test"))), 1);
        assertTrue(glints(stack));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        assertFalse(glints(stack));
    }

    private static boolean glints(ItemStack stack) {
        return LegacyArmorLayer.glints(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack));
    }

    private record Corners(List<String> at) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            at.add(x + " " + y + " " + z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
