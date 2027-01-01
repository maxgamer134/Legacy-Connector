package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The "ATM8 client gaps" rows of forward stage C reach the composed 1.19.2 tables (calls, bridges, and the stage's own mc-defaults.tsv). */
class ClientGaps1192TablesTest {
    private static final String CG = "org/kylebeep/legacyconnector/v1_19_2/migrate/ClientGaps1192";

    @Test
    void stageCallsAreInTheChain() {
        Mc1201Tables t = Mc1201Tables.forSource("1.19.2");
        Mc1201Tables.Call p = t.calls.get("com/mojang/blaze3d/systems/RenderSystem.setProjectionMatrix(Lorg/joml/Matrix4f;)V");
        assertNotNull(p);
        // one row per key: Render1192 picks the projection's sorting (orthographic = GUI: by depth; else by distance to the camera)
        assertEquals("org/kylebeep/legacyconnector/v1_19_2/migrate/Render1192", p.helper());
        Mc1201Tables.Call r = t.calls.get("net/minecraft/client/renderer/entity/ItemRenderer.renderStatic(Lnet/minecraft/world/item/ItemStack;"
                + "Lnet/minecraft/world/item/ItemDisplayContext;IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V");
        assertNotNull(r, "1.19.2 jars get the level-less renderStatic row 1.18.2 had");
        assertEquals("org/kylebeep/legacyconnector/v1_19_2/migrate/Gui1192Widgets",
                t.calls.get("net/minecraft/client/gui/components/AbstractWidget.renderToolTip(Lcom/mojang/blaze3d/vertex/PoseStack;II)V@virtual").helper());
        assertEquals("widgetToolTip",
                t.calls.get("net/minecraft/client/gui/components/AbstractWidget.renderToolTip(Lcom/mojang/blaze3d/vertex/PoseStack;II)V@special").helperName());
        // not in the plain 1.20.1 chain
        assertTrue(Mc1201Tables.get().calls.get("com/mojang/blaze3d/systems/RenderSystem.setProjectionMatrix(Lorg/joml/Matrix4f;)V") == null);
    }

    /** Up to 1.20.1 an atlas that was not stitched yet answered null: every source version goes through a helper that does. */
    @Test
    void anAtlasIsAskedForASpriteThroughTheLayerInEveryVersion() {
        String key = "net/minecraft/client/renderer/texture/TextureAtlas.getSprite(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;";
        for (String v : new String[] { "1.14.4", "1.16.5" }) assertEquals("atlasSprite", Mc1201Tables.forSource(v).calls.get(key).helperName(), v);
        for (String v : new String[] { "1.18.2", "1.19.2" }) assertEquals(CG, Mc1201Tables.forSource(v).calls.get(key).helper(), v);
        assertEquals(CG, Mc1201Tables.get().calls.get(key).helper());
    }

    @Test
    void stageDefaultsAndBridgesAreInTheChain() {
        Mc1201Tables t = Mc1201Tables.forSource("1.19.2");
        assertTrue(t.defaults.stream().anyMatch(d -> d.owner().equals("net/minecraft/client/gui/components/events/GuiEventListener")
                && d.name().equals("isFocused") && d.helper().equals(CG + ".isFocused")));
        assertTrue(t.defaults.stream().anyMatch(d -> d.name().equals("renderWidget") && d.helper().equals(CG + ".renderWidget")));
        assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals("net/neoforged/neoforge/client/gui/widget/ScrollPanel") && b.newName().equals("drawPanel")));
        assertTrue(Mc1201Tables.get().defaults.stream().noneMatch(d -> d.helper().startsWith(CG)));
    }

    /**
     * ATM7 run 19: ToastControl's 1.18.2 component filled the five-slot array with its own instances and drew in render(PoseStack). ATM8: its 1.19.2
     * build subclasses the slot range (toast, firstSlotIndex, slotCount), overrides render(int, PoseStack) and reads the animation fields, which 1.21.1
     * keeps private in a package-private class, and fills the component's visible list. Both versions take the stand-in (it has both shapes); the array
     * field is 1.18.2's, the list field 1.19.2's; both keep the component's render bridge.
     */
    @Test
    void aLegacyToastComponentKeepsItsSlotsAndRender() {
        String ti = "org/kylebeep/legacyconnector/v1_19_2/migrate/ToastInstance1192";
        String slot = "net/minecraft/client/gui/components/toasts/ToastComponent$ToastInstance";
        for (String source : new String[] {"1.18.2", "1.19.2"}) {
            Mc1201Tables t = Mc1201Tables.forSource(source);
            boolean old = source.equals("1.18.2");
            assertEquals(ti, t.classes.get(slot), source + ": the old slot class becomes the stand-in");
            Mc1201Tables.Call visible = t.calls.get("net/minecraft/client/gui/components/toasts/ToastComponent.$get$visible()[L" + ti + ";");
            assertEquals(old, visible != null, source + ": the five-slot array field");
            if (old) assertEquals("visible", visible.helperName());
            Mc1201Tables.Call list = t.calls.get("net/minecraft/client/gui/components/toasts/ToastComponent.$get$visible()Ljava/util/List;");
            assertNotNull(list, source + ": the slot-range list field");
            assertEquals("visibleList", list.helperName());
            assertTrue(t.bridges.stream().anyMatch(b -> b.owner().equals("net/minecraft/client/gui/components/toasts/ToastComponent") && b.oldName().equals("render")
                    && b.oldDesc().equals("(Lcom/mojang/blaze3d/vertex/PoseStack;)V") && b.newDesc().equals("(Lnet/minecraft/client/gui/GuiGraphics;)V")), source + ": render bridge");
        }
    }


    /** ATM7 pack run 25: CTM (1.18.2) reflects ItemModelMesherForge.locations; the class is 1.21.1's item model shaper for every jar up to 1.20.1. */
    @Test
    void itemModelMesherForgeIsTheShaperForEveryInPlaceJar() {
        for (String source : new String[] {"1.18.2", "1.19.2", "1.20.1"}) {
            assertEquals("net/minecraft/client/renderer/ItemModelShaper", Mc1201Tables.forSource(source).classes.get("net/neoforged/neoforge/client/ItemModelMesherForge"), source);
        }
    }

    /** ATM7 client run 18: Blue Skies' Crogre (1.18.2) read LivingEntity.flyingSpeed, a field until 1.19.2; the rows were in the 1.16.5 stage only. */
    @Test
    void flyingSpeedIsTranslatedForEveryJarUpTo1192() {
        for (String source : new String[] {"1.16.5", "1.18.2", "1.19.2"}) {
            Mc1201Tables t = Mc1201Tables.forSource(source);
            assertEquals("flyingSpeed", t.calls.get("net/minecraft/world/entity/LivingEntity.$get$flyingSpeed()F").helperName(), source);
            assertEquals("setFlyingSpeed", t.calls.get("net/minecraft/world/entity/LivingEntity.$set$flyingSpeed(F)V").helperName(), source);
        }
    }

    @Test
    void doSpecialSpawnOfForge43PostsTheFinalizeEvent() {
        Mc1201Tables.Call c = Mc1201Tables.forSource("1.19.2").calls.get("net/neoforged/neoforge/event/EventHooks.doSpecialSpawn(Lnet/minecraft/world/entity/Mob;"
                + "Lnet/minecraft/world/level/LevelAccessor;FFFLnet/minecraft/world/level/BaseSpawner;Lnet/minecraft/world/entity/MobSpawnType;)Z");
        org.junit.jupiter.api.Assertions.assertNotNull(c);
        assertEquals("doSpecialSpawn", c.helperName());
    }

    /** ATM7 pack run: tklib's state builder subclass calls super.add; that super call must stay a super call (the helper's builder.add recursed). */
    @Test
    void stateBuilderAddRewritesOrdinaryCallsOnly() {
        Mc1201Tables t = Mc1201Tables.forSource("1.18.2");
        String key = "net/minecraft/world/level/block/state/StateDefinition$Builder.add([Lnet/minecraft/world/level/block/state/properties/Property;)"
                + "Lnet/minecraft/world/level/block/state/StateDefinition$Builder;";
        assertNotNull(t.calls.get(key + "@virtual"), "ordinary calls go to the duplicate-property helper");
        assertTrue(t.calls.get(key) == null && t.calls.get(key + "@special") == null, "a subclass's super.add is left alone");
    }
}
