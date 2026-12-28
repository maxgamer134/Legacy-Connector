package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The elements of a flat item built from a sprite's contents: the side faces stand on the edges of the texels. */
class ItemElements1201Test {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void sideFacesStandOnTheTexelEdges() {
        NativeImage image = new NativeImage(16, 16, true);
        for (int x = 2; x < 5; x++) for (int y = 3; y < 7; y++) image.setPixelRGBA(x, y, 0xFFFFFFFF);
        SpriteContents contents = new SpriteContents(Identifier.withDefaultNamespace("blade"), new FrameSize(16, 16), image, ResourceMetadata.EMPTY);
        float left = 16, right = 0, bottom = 16, top = 0;
        for (BlockElement element : Round3ClientCompat.itemElements(0, contents)) {
            if (element.faces.size() != 1) continue;
            boolean flat = element.faces.keySet().iterator().next().getAxis() == Direction.Axis.Y;
            if (flat) {
                bottom = Math.min(bottom, element.from.y);
                top = Math.max(top, element.to.y);
            } else {
                left = Math.min(left, element.from.x);
                right = Math.max(right, element.to.x);
            }
        }
        assertEquals("2.0 5.0 9.0 13.0", left + " " + right + " " + bottom + " " + top);
    }
}
