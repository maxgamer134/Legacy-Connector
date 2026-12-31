package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerBipedArmor;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCape;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerCustomHead;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What of a player the game's layers draw and what a mod's, by the list of the 1.12.2 player renderer. */
class PlayerLayers1122Test {
    private static final class Renderer extends RenderPlayer {
        Renderer() {
            super(null);
        }

        List<LayerRenderer<AbstractClientPlayer>> list() {
            return layerRenderers;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        void set(Class<?> vanilla, LayerRenderer layer) {
            for (int i = 0; i < list().size(); i++) {
                if (list().get(i).getClass() != vanilla) continue;
                list().set(i, layer);
                return;
            }
            throw new AssertionError(vanilla);
        }
    }

    private static final class OwnHeldItem extends LayerHeldItem {
        OwnHeldItem(RenderPlayer renderer) {
            super(renderer);
        }
    }

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    @Test
    void vanillasLayersAreTheGames() {
        Renderer renderer = new Renderer();
        assertTrue(renderer.mcc$modLayers().isEmpty());
        assertTrue(renderer.mcc$keeps(LayerHeldItem.class));
        assertTrue(renderer.mcc$keeps(LayerCape.class));
        assertEquals(LayerBipedArmor.class, renderer.mcc$armorLayer().getClass());
    }

    /** RenderPlayer's constructor in 1.12.2. */
    @Test
    void vanillasLayersStandInTheirOrder() {
        assertEquals(List.of("LayerBipedArmor", "LayerHeldItem", "LayerArrow", "LayerDeadmau5Head", "LayerCape", "LayerCustomHead", "LayerElytra",
                "LayerEntityOnShoulder"), new Renderer().list().stream().map(layer -> layer.getClass().getSimpleName()).toList());
    }

    @Test
    void aLayerInVanillasPlaceIsDrawnAlone() throws Exception {
        Renderer renderer = new Renderer();
        var own = new OwnHeldItem(renderer);
        renderer.set(LayerHeldItem.class, own);
        assertFalse(renderer.mcc$keeps(LayerHeldItem.class));
        assertEquals(1, renderer.mcc$modLayers().size());
        assertSame(own, renderer.mcc$modLayers().get(0));
        assertTrue(renderer.mcc$keeps(LayerCustomHead.class), "the others stay");
        assertEquals(LayerHeldItem.class, PlayerLayers1122.legacyOf(Allocated.of(net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer.class)));
        assertNull(PlayerLayers1122.legacyOf(Allocated.of(ModernWings.class)), "a modern mod's layer stays");
    }

    /** A mod that gives the head layer another head of the same model makes vanilla's class anew. */
    @Test
    void vanillasLayerMadeAnewIsVanillas() {
        Renderer renderer = new Renderer();
        renderer.set(LayerCustomHead.class, new LayerCustomHead(renderer.getMainModel().bipedHead));
        assertTrue(renderer.mcc$keeps(LayerCustomHead.class));
        assertTrue(renderer.mcc$modLayers().isEmpty());
        renderer.addLayer(new LayerCape(renderer)); // besides vanilla's: the mod's
        assertEquals(1, renderer.mcc$modLayers().size());
        assertTrue(renderer.mcc$keeps(LayerCape.class));
    }

    @Test
    void aLayerTakenOutIsNotDrawn() {
        Renderer renderer = new Renderer();
        renderer.list().removeIf(layer -> layer.getClass() == LayerCape.class || layer.getClass() == LayerBipedArmor.class);
        assertFalse(renderer.mcc$keeps(LayerCape.class));
        assertNull(renderer.mcc$armorLayer());
        renderer.list().clear(); // a renderer that keeps them elsewhere
        assertTrue(renderer.mcc$keeps(LayerHeldItem.class));
    }

    /** ModelBiped.setRotationAngles of a sneaking player: head 1, body 0, arms 2, legs 9; the layers add the matrix's 0.2 (3.2 pixels) themselves. */
    @Test
    void aCrouchingPlayersPartsStandWhereTheLayersExpectThem() {
        var modern = new PlayerModel<net.minecraft.client.player.AbstractClientPlayer>(
                LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot(), false);
        modern.crouching = true;
        modern.head.y = 4.2F; // as HumanoidModel.setupAnim leaves them
        modern.body.y = 3.2F;
        modern.rightArm.y = modern.leftArm.y = 5.2F;
        modern.rightLeg.y = modern.leftLeg.y = 12.2F;
        ModelPlayer legacy = new ModelPlayer(0F, false);
        LegacyPlayerLayer1122.pose(legacy, modern, null);
        assertEquals(1F, legacy.bipedHead.rotationPointY, 1.0E-5F);
        assertEquals(0F, legacy.bipedBody.rotationPointY, 1.0E-5F);
        assertEquals(2F, legacy.bipedRightArm.rotationPointY, 1.0E-5F);
        assertEquals(2F, legacy.bipedLeftArm.rotationPointY, 1.0E-5F);
        assertEquals(9F, legacy.bipedRightLeg.rotationPointY, 1.0E-5F);
        assertTrue(legacy.isSneak);
        modern.crouching = false;
        modern.body.y = 0F;
        LegacyPlayerLayer1122.pose(legacy, modern, null);
        assertEquals(0F, legacy.bipedBody.rotationPointY, 0F);
    }

    /** Under a low ceiling today's player crouches on without the key; the layers ask the key and do not move, so neither may the parts. */
    @Test
    void onlyASneakingPlayersPartsAreLifted() {
        assertTrue(LegacyPlayerLayer1122.lifted(true, true));
        assertFalse(LegacyPlayerLayer1122.lifted(true, false));
        assertFalse(LegacyPlayerLayer1122.lifted(false, true));
    }

    /** RenderPlayer.doRender set the skin parts of the player it drew; the arm in first person leaves the local player's in the same model. */
    @Test
    void theSkinPartsAreSetBeforeTheLayersRun() throws Exception {
        var type = new org.objectweb.asm.tree.ClassNode();
        try (var in = LegacyPlayerLayer1122.class.getResourceAsStream("LegacyPlayerLayer1122.class")) {
            new org.objectweb.asm.ClassReader(in).accept(type, 0);
        }
        var method = type.methods.stream().filter(m -> java.util.stream.StreamSupport.stream(m.instructions.spliterator(), false)
                .anyMatch(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode call && call.name.equals("doRenderLayer"))).findFirst().orElseThrow();
        List<String> order = new java.util.ArrayList<>();
        for (var insn : method.instructions) {
            if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && List.of("pose", "mcc$outerLayer", "doRenderLayer").contains(call.name)) order.add(call.name);
        }
        assertEquals(List.of("pose", "mcc$outerLayer", "doRenderLayer"), order);
    }

    /** Wings a modern mod adds beside the game's. */
    static final class ModernWings extends net.minecraft.client.renderer.entity.layers.ElytraLayer<net.minecraft.world.entity.LivingEntity,
            net.minecraft.client.model.EntityModel<net.minecraft.world.entity.LivingEntity>> {
        ModernWings() {
            super(null, null);
        }
    }
}
