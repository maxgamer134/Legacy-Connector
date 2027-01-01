package dev.kosmx.playerAnim.impl.animation;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kosmx.playerAnim.core.util.Pair;
import io.github.kosmx.bendylib.ModelPartAccessor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/** Stand-in for the tests: the members of playerAnimator 2.0.4 for 1.21.1 that the bridge calls, by their real names and signatures. */
public interface IBendHelper {
    IBendHelper INSTANCE = new IBendHelper() {
        @Override
        public void bend(ModelPart part, float axis, float angle) {
            ModelPartAccessor.cube(part).bend(axis, angle);
        }

        @Override
        public void initBend(ModelPart part, Direction direction) {
            ModelPartAccessor.cube(part).direction = direction;
        }
    };

    static void rotateMatrixStack(PoseStack pose, Pair<Float, Float> pair) {
        pose.translate(pair.getLeft(), pair.getRight(), 0F);
    }

    void bend(ModelPart part, float axis, float angle);

    void initBend(ModelPart part, Direction direction);
}
