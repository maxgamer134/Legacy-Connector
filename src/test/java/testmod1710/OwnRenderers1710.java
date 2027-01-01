package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/** Renderers of a mod, outside the layer's packages: the layer's own classes count as the game's. */
public final class OwnRenderers1710 {
    public static final List<String> CALLS = new ArrayList<>();

    private OwnRenderers1710() {}

    public static class Naming extends RenderLiving {
        public boolean names = true;

        public Naming() {
            super(null, 0);
        }

        @Override
        public ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }

        @Override
        public boolean canRenderName(EntityLivingBase entity) {
            CALLS.add("asked");
            return names;
        }

        @Override
        public void renderLivingLabel(Entity entity, String label, double x, double y, double z, int distance) {
            CALLS.add(label + " " + y + " " + distance);
        }
    }

    public static class OwnLead extends Naming {
        @Override
        public void func_110827_b(EntityLiving entity, double x, double y, double z, float yaw, float partialTicks) {
            CALLS.add("lead " + x);
        }
    }
}
