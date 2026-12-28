package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The glint render types 1.21.1 removed are types of their own that draw as the remaining ones, so a mod's map keyed by every glint type builds. */
class GlintTwinsTest {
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
    void removedGlintTypesAreDistinctTwins() {
        RenderType direct = MiddleClientCompat.glintDirect();
        assertNotSame(RenderType.glint(), direct);
        assertSame(direct, MiddleClientCompat.glintDirect());
        assertEquals(RenderType.glint().format(), direct.format());
        assertEquals(RenderType.glint().mode(), direct.mode());
        assertEquals(RenderType.glint().bufferSize(), direct.bufferSize());
        RenderType armor = MiddleClientCompat.armorGlint();
        assertNotSame(RenderType.armorEntityGlint(), armor);
        assertEquals(RenderType.armorEntityGlint().format(), armor.format());
        // a mod's static map of every glint type (1.19.2 had five distinct ones)
        Map<RenderType, String> byType = Map.of(RenderType.glint(), "a", direct, "b", RenderType.glintTranslucent(), "c",
                RenderType.entityGlint(), "d", RenderType.entityGlintDirect(), "e", RenderType.armorEntityGlint(), "f", armor, "g");
        assertEquals(7, byType.size());
    }
}
