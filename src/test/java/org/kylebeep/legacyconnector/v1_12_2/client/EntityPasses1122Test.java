package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraftforge.client.MinecraftForgeClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.client.LatePasses;

/** 1.12.2 drew an entity, and the second part of its renderer (renderMultipass), inside pass 0 and pass 1; renderers ask which one it is. */
class EntityPasses1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** An entity that is drawn in both passes, like one with a glow. */
    public static class Glowing extends EntityItem {
        public Glowing() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public boolean shouldRenderInPass(int pass) {
            return true;
        }
    }

    private static List<Integer> passes(Class<? extends EntityItem> type) throws ReflectiveOperationException {
        List<Integer> seen = new ArrayList<>();
        LegacyEntityRenderer1122.inEachPass(Allocated.of(type), false, pass -> seen.add(MinecraftForgeClient.getRenderPass()));
        assertEquals(-1, MinecraftForgeClient.getRenderPass(), "no pass once the entity is drawn");
        return seen;
    }

    /** A kept pass turns depth writes off; the drawing context of a game puts that back, here there is none. */
    @AfterEach
    void depthIsWrittenAgain() {
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.resetState();
    }

    @Test
    void aRendererIsToldThePassItsEntityIsDrawnIn() throws ReflectiveOperationException {
        assertEquals(List.of(0), passes(EntityItem.class));
        assertEquals(List.of(0, 1), passes(Glowing.class));
    }

    /** Notes the pass each of its two parts is drawn in. */
    public static class TwoParts extends Render<Entity> {
        List<Integer> second;

        public TwoParts() {
            super(null);
        }

        @Override
        public void renderMultipass(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
            second.add(MinecraftForgeClient.getRenderPass());
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }
    }

    @Test
    void theSecondPartIsDrawnInTheSamePassesAndAPassPutOffReachesItLater() throws ReflectiveOperationException {
        TwoParts renderer = Allocated.of(TwoParts.class);
        renderer.second = new ArrayList<>();
        Entity glowing = Allocated.of(Glowing.class);
        LegacyEntityRenderer1122.multipass(renderer, glowing, false, 0, 0, 0, 0, 0);
        assertEquals(List.of(0, 1), renderer.second, "nothing put off");
        renderer.second.clear();
        LegacyEntityRenderer1122.multipass(renderer, glowing, true, 0, 0, 0, 0, 0);
        assertEquals(List.of(0), renderer.second, "pass 1 put off");
        LatePasses.late(() -> LegacyEntityRenderer1122.multipass(renderer, glowing, false, 0, 0, 0, 0, 0));
        assertEquals(List.of(0, 1), renderer.second, "and drawn with the kept passes, once");
    }

    @Test
    void aPassPutOffIsReportedOnlyWhenTheEntityHasIt() throws ReflectiveOperationException {
        List<Integer> seen = new ArrayList<>();
        assertEquals(true, LegacyEntityRenderer1122.inEachPass(Allocated.of(Glowing.class), true, seen::add));
        assertEquals(false, LegacyEntityRenderer1122.inEachPass(Allocated.of(EntityItem.class), true, seen::add));
        assertEquals(List.of(0, 0), seen);
    }
}
