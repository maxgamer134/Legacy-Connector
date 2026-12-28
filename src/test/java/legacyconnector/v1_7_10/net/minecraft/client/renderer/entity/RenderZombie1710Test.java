package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.client.model.ModelZombieVillager;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** RenderZombie.func_82427_a of 1.7.10 (its bytecode): a zombie that was a villager is drawn, and dressed, with the villager's models. */
class RenderZombie1710Test {
    // the shim's client reads the game directory, and a renderer asks a real client only on a client dist: both are set here, whatever an
    // earlier test of the JVM left (as in FrameRenderers1710Test)
    private static net.neoforged.api.distmarker.Dist before;

    @BeforeAll
    static void game(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        org.kylebeep.legacyconnector.GameForTests.boot();
        var loaderDist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        loaderDist.setAccessible(true);
        if (loaderDist.get(null) == null) loaderDist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        before = net.neoforged.fml.loading.FMLEnvironment.getDist();
        setEnvironmentDist(net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
    }

    @org.junit.jupiter.api.AfterAll
    static void restoreSide() throws Exception {
        setEnvironmentDist(before);
    }

    @SuppressWarnings("removal")
    private static void setEnvironmentDist(net.neoforged.api.distmarker.Dist d) throws Exception {
        var uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        uf.setAccessible(true);
        sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
        var field = net.neoforged.fml.loading.FMLEnvironment.class.getDeclaredField("dist");
        u.putObjectVolatile(u.staticFieldBase(field), u.staticFieldOffset(field), d);
    }

    public static class Villager extends EntityZombie {
        public Villager() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public boolean isVillager() {
            return true;
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return null;
        }
    }

    public static class Plain extends Villager {
        @Override
        public boolean isVillager() {
            return false;
        }
    }

    @Test
    void aZombieVillagerHasTheVillagersModels() throws ReflectiveOperationException {
        var renderer = new RenderZombie();
        var own = renderer.mainModel;
        var armour = renderer.modelArmourChestplate;
        renderer.shouldRenderPass(Allocated.of(Villager.class), 0, 0.0F);
        assertInstanceOf(ModelZombieVillager.class, renderer.mainModel);
        assertSame(renderer.mainModel, renderer.modelBipedMain);
        assertInstanceOf(ModelZombieVillager.class, renderer.modelArmourChestplate);
        assertInstanceOf(ModelZombieVillager.class, renderer.field_82425_h);
        renderer.shouldRenderPass(Allocated.of(Plain.class), 0, 0.0F);
        assertSame(own, renderer.mainModel);
        assertSame(armour, renderer.modelArmourChestplate);
        assertFalse(renderer.field_82425_h instanceof ModelZombieVillager);
    }
}
