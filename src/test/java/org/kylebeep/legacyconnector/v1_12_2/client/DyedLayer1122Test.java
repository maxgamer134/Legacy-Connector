package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Robes1122;

/** Worn armour of a mod with a colour: once in the colour, once with its overlay in white, by the answers of the mod's class. */
class DyedLayer1122Test {
    static final List<String> DRAWN = new ArrayList<>();

    abstract static class Mob extends EntityLivingBase {
        ItemStack chest;

        Mob() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public ItemStack getItemStackFromSlot(EntityEquipmentSlot slot) {
            return slot == EntityEquipmentSlot.CHEST ? chest : ItemStack.EMPTY;
        }
    }

    static class Body extends Mob {}

    static class Shape extends ModelBase {
        @Override
        public void render(Entity entity, float a, float b, float c, float d, float e, float f) {
            float[] now = GlStateManager.mcc$color();
            DRAWN.add(Integer.toHexString(Math.round(now[0] * 255) << 16 | Math.round(now[1] * 255) << 8 | Math.round(now[2] * 255)));
        }
    }

    abstract static class Renderer extends RenderLivingBase<EntityLivingBase> {
        Renderer() {
            super(null, null, 0);
        }

        @Override
        public void bindTexture(ResourceLocation location) {}

        @Override
        public ModelBase getMainModel() {
            return new Shape();
        }
    }

    static class Plain extends Renderer {
        @Override
        public ResourceLocation getEntityTexture(EntityLivingBase entity) {
            return null;
        }
    }

    static class Layer extends LayerArmorBase<Shape> {
        Layer(RenderLivingBase<?> renderer) {
            super(renderer);
        }

        @Override
        public void initArmor() {
            modelArmor = new Shape();
            modelLeggings = new Shape();
        }

        @Override
        public void setModelSlotVisible(Shape model, EntityEquipmentSlot slot) {}

        @Override
        public Shape getArmorModelHook(EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot, Shape model) {
            return model;
        }

        @Override
        public ResourceLocation getArmorResource(Entity entity, ItemStack stack, EntityEquipmentSlot slot, String type) {
            DRAWN.add(type == null ? "texture" : type);
            return new ResourceLocation("lctest", "robe");
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theColourIsTheItemsOwn() throws ReflectiveOperationException {
        Mob mob = Allocated.of(Body.class);
        mob.chest = new ItemStack(Robes1122.robe());
        DRAWN.clear();
        new Layer(Allocated.of(Plain.class)).doRenderLayer(mob, 0, 0, 0, 0, 0, 0, 0.0625F);
        assertEquals(List.of("texture", "204060", "overlay", "ffffff"), DRAWN);
    }
}
