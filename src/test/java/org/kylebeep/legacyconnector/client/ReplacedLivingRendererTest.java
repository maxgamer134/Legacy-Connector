package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyEntityRenderer1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityRenderer;

/** What the dispatcher answers for a mob of the game whose renderer an old mod replaced. */
class ReplacedLivingRendererTest {
    private static final List<String> CALLS = new ArrayList<>();
    private static EntityRendererProvider.Context context;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        context = Allocated.of(EntityRendererProvider.Context.class);
    }

    static class Model extends EntityModel<LivingEntity> {
        @Override
        public void setupAnim(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch) {
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        }
    }

    static class Game extends LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>> {
        Game() {
            super(context, new Model(), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(LivingEntity entity) {
            return null;
        }

        List<RenderLayer<LivingEntity, EntityModel<LivingEntity>>> layers() {
            return layers;
        }
    }

    static class Old1710 extends LegacyEntityRenderer {
        Old1710() {
            super(context);
        }

        @Override
        public void render(Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
            CALLS.add("old " + yaw);
            shadowRadius = 0.75F;
            shadowStrength = 0.25F;
        }
    }

    static class Old1122 extends LegacyEntityRenderer1122 {
        Old1122() {
            super(context);
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void itIsALivingEntitysRenderer() throws Exception {
        CALLS.clear();
        var game = new Game();
        var old = new Old1710();
        EntityRenderer<Entity> answer = ReplacedLivingRenderer.around(context, game, old);
        var living = assertInstanceOf(LivingEntityRenderer.class, answer);
        assertSame(game.getModel(), living.getModel());
        var layer = new RenderLayer<LivingEntity, EntityModel<LivingEntity>>(game) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float swing, float amount, float partialTicks, float age, float yaw, float pitch) {
            }
        };
        living.addLayer((RenderLayer) layer);
        assertEquals(List.of(layer), game.layers(), "drawn with the game's renderer");
        ((LivingEntityRenderer) answer).render((LivingEntity) null, 7.0F, 0.0F, new PoseStack(), null, 0);
        assertEquals(List.of("old 7.0"), CALLS);
        assertEquals(0.75F, ((ReplacedLivingRenderer) (Object) answer).getShadowRadius(null));
        assertEquals(0.25F, Declared.openField(EntityRenderer.class, "shadowStrength").getFloat(answer));
        assertSame(old, ReplacedLivingRenderer.inside(answer));
        assertInstanceOf(LivingEntityRenderer.class, ReplacedLivingRenderer.around(context, game, new Old1122()));
    }

    /** A dragon's or a boat's is none in the game either. */
    @Test
    void whatIsNoneInTheGameStaysNone() {
        var old = new Old1710();
        assertSame(old, ReplacedLivingRenderer.around(context, new EntityRenderer<Entity>(context) {
            @Override
            public ResourceLocation getTextureLocation(Entity entity) {
                return null;
            }
        }, old));
        assertSame(old, ReplacedLivingRenderer.inside(old));
    }
}
