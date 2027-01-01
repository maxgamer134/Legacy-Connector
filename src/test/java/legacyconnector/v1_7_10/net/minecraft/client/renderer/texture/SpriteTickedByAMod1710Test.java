package legacyconnector.v1_7_10.net.minecraft.client.renderer.texture;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationFrame;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection;
import org.junit.jupiter.api.Test;

/** TextureAtlasSprite.updateAnimation called by a mod itself: the next picture comes when the time of the one before is over. */
class SpriteTickedByAMod1710Test {
    private static final class Moving extends TextureAtlasSprite {
        final List<Integer> drawn = new ArrayList<>();

        Moving() {
            super("somemod:moving");
            for (int i = 0; i < 3; i++) framesTextureData.add(new int[][] {{i}});
            animationMetadata = new AnimationMetadataSection(List.of(new AnimationFrame(2), new AnimationFrame(0), new AnimationFrame(1, 3)), 16, 16, 2);
        }

        @Override
        public void mcc$upload(int[][] levels) {
            drawn.add(levels[0][0]);
        }

        int showing() {
            return animationMetadata.getFrameIndex(frameCounter);
        }
    }

    @Test
    void thePicturesFollowTheFilesOrderAndTimes() {
        var sprite = new Moving();
        var order = new ArrayList<Integer>();
        for (int i = 0; i < 7; i++) {
            order.add(sprite.showing());
            sprite.updateAnimation();
        }
        assertEquals(List.of(2, 2, 0, 0, 1, 1, 1), order);
        assertEquals(List.of(0, 1, 2), sprite.drawn);
    }
}
