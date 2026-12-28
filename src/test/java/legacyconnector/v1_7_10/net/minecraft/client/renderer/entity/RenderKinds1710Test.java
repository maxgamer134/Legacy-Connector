package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelPig;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityMobSpawnerRenderer;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLeashKnot;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.*;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.*;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.client.renderoracle.RenderTrace;

/** The mob renderers mods extend, against 1.7.10's bytecode (and Forge's patch of RenderBiped): numbers, passes and the typed methods a mod overrides. */
class RenderKinds1710Test {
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

    private static Object trace(String method) throws Exception {
        var m = RenderTrace.class.getDeclaredMethod(method);
        m.setAccessible(true);
        return m.invoke(null);
    }

    /** The GL calls of {@code drawing}, by name and argument. */
    private static List<String> calls(Runnable drawing) throws Exception {
        List<String> calls = new java.util.ArrayList<>();
        trace("start");
        try {
            drawing.run();
        } finally {
            for (Object op : (List<?>) trace("stop")) calls.add(((RenderTrace.Op) op).name() + java.util.Arrays.toString(((RenderTrace.Op) op).args()));
        }
        return calls;
    }

    // ---- armour of a biped

    public static class Dressed extends EntityZombie {
        ItemStack[] worn;

        public Dressed() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public ItemStack getEquipmentInSlot(int slot) {
            return worn[slot];
        }
    }

    private static final class Biped extends RenderBiped {
        final List<String> bound = new java.util.ArrayList<>();

        Biped() {
            super(new ModelBiped(0.0F), 0.5F);
        }

        @Override
        public void bindTexture(ResourceLocation texture) {
            bound.add(texture.getResourcePath());
        }
    }

    private static Dressed wearing(int slot, net.minecraft.world.item.Item item, boolean enchanted) throws Exception {
        var dressed = Allocated.of(Dressed.class);
        dressed.worn = new ItemStack[5];
        var stack = new net.minecraft.world.item.ItemStack(item);
        if (enchanted) stack.enchant(net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 1);
        dressed.worn[slot] = ItemStack.mcc$wrap(stack);
        return dressed;
    }

    @Test
    void colouredArmourIsTintedAndHasASecondLayer() throws Exception {
        var renderer = new Biped();
        var leather = wearing(3, Items.LEATHER_CHESTPLATE, false);
        int[] result = new int[1];
        assertTrue(calls(() -> result[0] = renderer.shouldRenderPass((EntityLivingBase) leather, 1, 0.0F))
                .contains("GL11.glColor3f[" + 160 / 255.0F + ", " + 101 / 255.0F + ", " + 64 / 255.0F + "]"), "leather's own brown, 0xA06540");
        assertEquals(16, result[0]);
        assertEquals(List.of("GL11.glColor3f[1.0, 1.0, 1.0]"), calls(() -> renderer.func_82408_c((EntityLivingBase) leather, 1, 0.0F)));
        assertEquals(List.of("textures/models/armor/leather_layer_1.png", "textures/models/armor/leather_layer_1_overlay.png"), renderer.bound);
        assertEquals(31, renderer.shouldRenderPass((EntityLivingBase) wearing(3, Items.LEATHER_CHESTPLATE, true), 1, 0.0F));
    }

    @Test
    void otherArmourGlintsWhenEnchanted() throws Exception {
        var renderer = new Biped();
        assertEquals(1, renderer.shouldRenderPass((EntityLivingBase) wearing(2, Items.IRON_LEGGINGS, false), 2, 0.0F));
        assertEquals(15, renderer.shouldRenderPass((EntityLivingBase) wearing(2, Items.IRON_LEGGINGS, true), 2, 0.0F));
        assertEquals(-1, renderer.shouldRenderPass((EntityLivingBase) wearing(2, Items.IRON_LEGGINGS, false), 1, 0.0F), "nothing on the chest");
        assertEquals("textures/models/armor/iron_layer_2.png", renderer.bound.get(0));
    }

    @Test
    void aSkeletonHoldsItsWeaponFurtherIn() throws Exception {
        assertEquals(List.of("GL11.glTranslatef[0.0, 0.1875, 0.0]"), calls(() -> new Biped().func_82422_c()));
        assertEquals(List.of("GL11.glTranslatef[0.09375, 0.1875, 0.0]"), calls(() -> new RenderSkeleton().func_82422_c()));
    }

    // ---- sizes, passes and turns

    public static class Child extends EntityVillager {
        int age;

        public Child() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public int getGrowingAge() {
            return age;
        }
    }

    @Test
    void aVillagerChildIsHalfTheSizeWithHalfTheShadow() throws Exception {
        var renderer = new RenderVillager();
        var villager = Allocated.of(Child.class);
        villager.age = -1;
        assertEquals(List.of("GL11.glScalef[0.46875, 0.46875, 0.46875]"), calls(() -> renderer.preRenderCallback((EntityLivingBase) villager, 0.0F)));
        assertEquals(0.25F, renderer.shadowSize);
        villager.age = 0;
        assertEquals(List.of("GL11.glScalef[0.9375, 0.9375, 0.9375]"), calls(() -> renderer.preRenderCallback((EntityLivingBase) villager, 0.0F)));
        assertEquals(0.5F, renderer.shadowSize);
    }

    public static class Mount extends EntityPig {
        boolean saddled;

        public Mount() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public boolean getSaddled() {
            return saddled;
        }
    }

    @Test
    void aSaddledPigHasASaddlePass() throws Exception {
        List<String> bound = new java.util.ArrayList<>();
        var renderer = new RenderPig(new ModelPig(), new ModelPig(0.5F), 0.7F) {
            @Override
            public void bindTexture(ResourceLocation texture) {
                bound.add(texture.getResourcePath());
            }
        };
        var pig = Allocated.of(Mount.class);
        assertEquals(-1, renderer.shouldRenderPass((EntityLivingBase) pig, 0, 0.0F));
        pig.saddled = true;
        assertEquals(1, renderer.shouldRenderPass((EntityLivingBase) pig, 0, 0.0F));
        assertEquals(-1, renderer.shouldRenderPass((EntityLivingBase) pig, 1, 0.0F));
        assertEquals(List.of("textures/entity/pig/pig_saddle.png"), bound);
    }

    public static class Swimmer extends EntitySquid {
        public Swimmer() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    @Test
    void aSquidTurnsAboutItsMiddle() throws Exception {
        var renderer = new RenderSquid(new ModelBase() {}, 0.7F);
        var squid = Allocated.of(Swimmer.class);
        squid.prevSquidPitch = 10.0F;
        squid.squidPitch = 30.0F;
        squid.squidYaw = 8.0F;
        squid.tentacleAngle = 1.0F;
        assertEquals(List.of("GL11.glTranslatef[0.0, 0.5, 0.0]", "GL11.glRotatef[90.0, 0.0, 1.0, 0.0]", "GL11.glRotatef[20.0, 1.0, 0.0, 0.0]",
                "GL11.glRotatef[4.0, 0.0, 1.0, 0.0]", "GL11.glTranslatef[0.0, -1.2, 0.0]"),
                calls(() -> renderer.rotateCorpse((EntityLivingBase) squid, 0.0F, 90.0F, 0.5F)));
        assertEquals(0.5F, renderer.handleRotationFloat((EntityLivingBase) squid, 0.5F));
    }

    public static class Aiming extends EntityGhast {
        public Aiming() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    @Test
    void aGhastSwellsAsItAims() throws Exception {
        var renderer = new RenderGhast();
        var ghast = Allocated.of(Aiming.class);
        assertTrue(calls(() -> renderer.preRenderCallback((EntityLivingBase) ghast, 0.0F)).contains("GL11.glScalef[4.5, 4.5, 4.5]"), "at rest");
        ghast.prevAttackCounter = ghast.attackCounter = 20;
        float third = 1.0F / 3.0F;
        float wide = (8.0F + 1.0F / third) / 2.0F, tall = (8.0F + third) / 2.0F;
        assertTrue(calls(() -> renderer.preRenderCallback((EntityLivingBase) ghast, 0.0F)).contains("GL11.glScalef[" + wide + ", " + tall + ", " + wide + "]"), "about to shoot");
    }

    // ---- a mod's renderer that only overrides the typed method

    private static final class OwnSquid extends RenderSquid {
        int drawn;

        OwnSquid() {
            super(new ModelBase() {}, 0.7F);
        }

        @Override
        public void doRender(EntitySquid squid, double x, double y, double z, float yaw, float partialTicks) {
            drawn++;
        }
    }

    private static final class OwnOrb extends RenderXPOrb {
        int drawn;

        @Override
        public void doRender(EntityXPOrb orb, double x, double y, double z, float yaw, float partialTicks) {
            drawn++;
        }

        @Override
        public ResourceLocation getEntityTexture(EntityXPOrb orb) {
            return new ResourceLocation("own:orb.png");
        }
    }

    public static class Orb extends EntityXPOrb {
        public Orb() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    @Test
    void theErasedCallReachesTheTypedMethod() throws Exception {
        var squid = new OwnSquid();
        squid.doRender((EntityLiving) Allocated.of(Swimmer.class), 0, 0, 0, 0.0F, 0.0F);
        assertEquals(1, squid.drawn);
        var orb = new OwnOrb();
        orb.doRender((Entity) Allocated.of(Orb.class), 0, 0, 0, 0.0F, 0.0F);
        assertEquals(1, orb.drawn);
        assertEquals("own", orb.getEntityTexture((Entity) Allocated.of(Orb.class)).getResourceDomain());
    }

    private static void typed(Class<?> renderer, Class<?> entity, String... names) throws Exception {
        for (String name : names) {
            Class<?>[] args = switch (name) {
                case "doRender" -> new Class<?>[] {entity, double.class, double.class, double.class, float.class, float.class};
                case "getEntityTexture" -> new Class<?>[] {entity};
                case "shouldRenderPass" -> new Class<?>[] {entity, int.class, float.class};
                case "rotateCorpse" -> new Class<?>[] {entity, float.class, float.class, float.class};
                case "renderModel" -> new Class<?>[] {entity, float.class, float.class, float.class, float.class, float.class, float.class};
                default -> new Class<?>[] {entity, float.class};
            };
            // not private; whether it is protected cannot be read here, the build widens the classes
            assertFalse(java.lang.reflect.Modifier.isPrivate(renderer.getDeclaredMethod(name, args).getModifiers()), renderer.getSimpleName() + "." + name);
        }
    }

    @Test
    void theTypedMethodsExist() throws Exception {
        typed(RenderBlaze.class, EntityBlaze.class, "doRender", "getEntityTexture");
        typed(RenderCaveSpider.class, EntityCaveSpider.class, "preRenderCallback", "getEntityTexture");
        typed(RenderChicken.class, EntityChicken.class, "doRender");
        typed(RenderDragon.class, EntityDragon.class, "doRender", "rotateCorpse", "renderModel", "shouldRenderPass", "renderEquippedItems", "getEntityTexture");
        typed(RenderEnderman.class, EntityEnderman.class, "doRender", "renderEquippedItems");
        typed(RenderGhast.class, EntityGhast.class, "preRenderCallback");
        typed(RenderGiantZombie.class, EntityGiantZombie.class, "preRenderCallback", "getEntityTexture");
        typed(RenderIronGolem.class, EntityIronGolem.class, "doRender");
        typed(RenderMagmaCube.class, EntityMagmaCube.class, "preRenderCallback", "getEntityTexture");
        typed(RenderMooshroom.class, EntityMooshroom.class, "doRender", "renderEquippedItems");
        typed(RenderSilverfish.class, EntitySilverfish.class, "doRender");
        typed(RenderSnowMan.class, EntitySnowman.class, "renderEquippedItems", "getEntityTexture");
        typed(RenderVillager.class, EntityVillager.class, "doRender", "shouldRenderPass", "renderEquippedItems", "getEntityTexture");
        typed(RenderWitch.class, EntityWitch.class, "doRender", "renderEquippedItems", "preRenderCallback", "getEntityTexture");
        typed(RenderTNTPrimed.class, EntityTNTPrimed.class, "getEntityTexture");
        typed(RenderFallingBlock.class, EntityFallingBlock.class, "getEntityTexture");
        typed(RenderFireball.class, EntityFireball.class, "doRender", "getEntityTexture");
        typed(RenderLeashKnot.class, EntityLeashKnot.class, "doRender", "getEntityTexture");
        typed(RenderPainting.class, EntityPainting.class, "doRender", "getEntityTexture");
        typed(RenderLightningBolt.class, EntityLightningBolt.class, "doRender", "getEntityTexture");
        typed(RenderEnderCrystal.class, EntityEnderCrystal.class, "doRender", "getEntityTexture");
        TileEntityMobSpawnerRenderer.class.getDeclaredMethod("renderTileEntityAt", TileEntityMobSpawner.class, double.class, double.class, double.class, float.class);
        assertEquals(0.5F, new RenderTNTPrimed().shadowSize);
        assertEquals(0.5F, new RenderFallingBlock().shadowSize);
    }
}
