package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_12_2.HeldBlockGrip189Test;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_8_9.bridge.HeldBlockGrip189;

/** A 1.8 mod's block in the hand of a player or mob that a 1.7.10 mod's own renderer draws: where the item renderer is when it is asked for it. */
class HeldBlockGripDraw189Test {
    private static final List<Matrix4f> DRAWN = new ArrayList<>();

    private static final class Recorder extends ItemRenderer {
        private Recorder() {
            super(null, null, null, null, null);
        }

        @Override
        public void renderStatic(LivingEntity holder, net.minecraft.world.item.ItemStack stack, ItemDisplayContext place, boolean left, PoseStack pose,
                MultiBufferSource buffers, Level level, int light, int overlay, int seed) {
            assertEquals(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, place);
            DRAWN.add(new Matrix4f(pose.last().pose()));
        }
    }

    public static class Holder extends EntityZombie {
        ItemStack held;

        public Holder() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public ItemStack getHeldItem() {
            return held;
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        HeldBlockGrip189Test.boot();
    }

    private static Matrix4f drawn(net.minecraft.world.item.ItemStack stack) throws Exception {
        var holder = Allocated.of(Holder.class);
        holder.held = ItemStack.mcc$wrap(stack);
        var arm = new ModelBiped().bipedRightArm;
        arm.rotateAngleX = -0.4F;
        var instance = Minecraft.class.getDeclaredField("instance");
        instance.setAccessible(true);
        Object before = instance.get(null);
        var game = Allocated.of(Minecraft.class);
        Allocated.set(game, Minecraft.class, "itemRenderer", Allocated.of(Recorder.class));
        DRAWN.clear();
        RenderContext.beginWorld(new PoseStack(), type -> null, 0, 0);
        try {
            instance.set(null, game);
            RenderBiped.mcc$renderHeldItem(holder, arm, null);
        } finally {
            instance.set(null, before);
            RenderContext.end();
        }
        assertEquals(1, DRAWN.size());
        return DRAWN.get(0);
    }

    @Test
    void theItemRendererStartsFromTheGrip() throws Exception {
        HeldBlockGrip189Test.withOldBlock(block -> {
            Matrix4f plain = drawn(new net.minecraft.world.item.ItemStack(Items.CHEST));
            Matrix4f want = new Matrix4f(plain).mul(HeldBlockGrip189.of(block, HumanoidArm.RIGHT));
            Matrix4f got = drawn(block);
            assertTrue(want.equals(got, 1.0E-4F), () -> want + " but " + got);
        });
    }
}
