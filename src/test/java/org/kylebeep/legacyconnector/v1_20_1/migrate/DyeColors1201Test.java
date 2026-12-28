package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The 1.20.1 float[] dye colour tables written through to 1.21.1's ints, and the 1.20.1 command count of a function. */
class DyeColors1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void diffuseColourWritesReachTheModernInt() {
        DyeColor dye = DyeColor.LIME;
        int before = dye.getTextureDiffuseColor();
        try {
            assertArrayEquals(DyeColors1201.fractions(before), DyeColors1201.textureDiffuseColors(dye));
            DyeColors1201.setTextureDiffuseColors(dye, new float[] {1.0F, 0.5F, 0.0F});
            assertEquals(0xFFFF8000, dye.getTextureDiffuseColor());
            assertArrayEquals(new float[] {1.0F, 128 / 255.0F, 0.0F}, DyeColors1201.textureDiffuseColors(dye), 1e-6F);
        } finally {
            DyeColors1201.setTextureDiffuseColors(dye, DyeColors1201.fractions(before));
        }
        assertEquals(before, dye.getTextureDiffuseColor(), "fractions of a packed colour pack back to it");
    }

    @Test
    void sheepColourMapIsLive() {
        DyeColor dye = DyeColor.BLUE;
        int before = Sheep.getColor(dye);
        Map<DyeColor, float[]> view = DyeColors1201.sheepColorArrays();
        try {
            assertEquals(16, view.size());
            assertArrayEquals(DyeColors1201.fractions(before), view.get(dye));
            // a mod's regeneration: set a fresh map, then fill it through the field
            DyeColors1201.setSheepColorArrays(new EnumMap<>(DyeColor.class));
            view.put(dye, new float[] {0.0F, 0.0F, 1.0F});
            assertEquals(0xFF0000FF, Sheep.getColor(dye));
            assertArrayEquals(new float[] {0.0F, 0.0F, 1.0F}, view.get(dye));
            assertArrayEquals(DyeColors1201.fractions(Sheep.getColor(DyeColor.WHITE)), DyeColors1201.createSheepColor(DyeColor.WHITE));
        } finally {
            view.put(dye, DyeColors1201.fractions(before));
        }
        assertEquals(before, Sheep.getColor(dye));
    }
}
