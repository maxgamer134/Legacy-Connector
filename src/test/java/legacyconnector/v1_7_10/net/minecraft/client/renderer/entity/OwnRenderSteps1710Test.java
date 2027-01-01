package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.RenderEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityMooshroom;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.NoPicture;
import testmod1710.OwnRenderers1710;
import testmod1710.OwnRenderers1710.Naming;
import testmod1710.OwnRenderers1710.OwnLead;

/** The steps of 1.7.10's renderers that a mod's subclass replaces, and the renderer a mod registers for a mob of the game. */
class OwnRenderSteps1710Test {
    static final List<String> CALLS = OwnRenderers1710.CALLS;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void forget() {
        CALLS.clear();
    }

    public static class Pig extends EntityPig {
        boolean sleeps;

        Pig() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public IChatComponent getFormattedCommandSenderName() {
            return new ChatComponentText("Bert");
        }

        @Override
        public boolean isSneaking() {
            return false;
        }

        @Override
        public boolean isPlayerSleeping() {
            return sleeps;
        }
    }

    private static Pig pig() throws ReflectiveOperationException {
        return Allocated.of(Pig.class);
    }

    @Test
    void aLivingRendererDrawsTheNameWhenItsClassAllowsIt() throws Exception {
        var renderer = Allocated.of(Naming.class);
        renderer.names = true;
        var pig = pig();
        renderer.passSpecialRender(pig, 1, 2, 3);
        assertEquals(List.of("asked", "Bert\u00a7r 2.0 64"), CALLS);
        CALLS.clear();
        pig.sleeps = true;
        renderer.passSpecialRender(pig, 1, 2, 3);
        assertEquals(List.of("asked", "Bert\u00a7r 0.5 64"), CALLS);
        CALLS.clear();
        renderer.names = false;
        assertTrue(Render.mcc$drawsOwnTag(pig, () -> renderer.passSpecialRender(pig, 1, 2, 3)), "a hidden name is not the game's to draw");
        assertEquals(List.of("asked"), CALLS);
    }

    @Test
    void aMobsOwnLeadTakesThePlaceOfTheGames() throws Exception {
        var pig = pig();
        var own = Allocated.of(OwnLead.class);
        Render.mcc$drawsOwnTag(pig, () -> own.doRender((EntityLiving) pig, 1, 2, 3, 0, 0));
        assertEquals(List.of("lead 1.0"), CALLS);
        assertTrue(Render.mcc$takeOwnLead());
        assertFalse(Render.mcc$takeOwnLead(), "asked once");
        var games = Allocated.of(Naming.class);
        Render.mcc$drawsOwnTag(pig, () -> games.doRender((EntityLiving) pig, 1, 2, 3, 0, 0));
        assertFalse(Render.mcc$takeOwnLead());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aRendererRegisteredForAMobOfTheGameIsTheOneForIt() throws Exception {
        var manager = RenderManager.instance;
        Map<Class<?>, Render> map = manager.entityRenderMap;
        Render mods = Allocated.of(Naming.class);
        assertNull(manager.mcc$replacement(EntityCow.class));
        assertInstanceOf(RendererLivingEntity.class, manager.getEntityClassRenderObject(EntityCow.class), "mods take the model of the game's renderer");
        Render before = map.put(EntityCow.class, mods);
        try {
            assertSame(mods, manager.mcc$replacement(EntityCow.class));
            assertSame(mods, manager.getEntityClassRenderObject(EntityCow.class));
            assertNull(manager.mcc$replacement(EntityMooshroom.class), "a mooshroom had a renderer of its own in 1.7.10's map");
            assertNull(manager.mcc$replacement(EntityPig.class));
        } finally {
            if (before == null) map.remove(EntityCow.class);
            else map.put(EntityCow.class, before);
        }
    }

    public static class Charged extends RenderCreeper {
        @Override
        public int inheritRenderPass(EntityCreeper creeper, int pass, float partialTicks) {
            return 7;
        }
    }

    @Test
    void aCreepersInheritedPassIsAskedWithTheCreeper() throws Exception {
        assertEquals(7, Allocated.of(Charged.class).inheritRenderPass((EntityLivingBase) Allocated.of(EntityCreeper.class), 0, 0.0F));
    }

    @Test
    void theSnowGolemHasTheFileNameOf1710() throws Exception {
        var texture = Allocated.of(RenderSnowMan.class).getEntityTexture((Entity) Allocated.of(EntitySnowman.class));
        assertEquals("textures/entity/snowman.png", texture.getResourcePath());
        assertEquals("minecraft:textures/entity/snow_golem.png",
                org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations.modern("minecraft", texture.getResourcePath()).toString());
    }

    /** Ends the draw where the texture is bound: what follows is the game's renderer, which needs a client. */
    private static final class Bound extends RuntimeException {}

    public static class Tnt extends RenderTNTPrimed {
        @Override
        public void bindEntityTexture(Entity entity) {
            throw new Bound();
        }
    }

    public static class Crystal extends RenderEnderCrystal {
        @Override
        public void bindTexture(ResourceLocation location) {
            CALLS.add(location.getResourcePath());
            throw new Bound();
        }
    }

    @Test
    void tntAndTheCrystalBindTheirTextures() throws Exception {
        var tnt = Allocated.of(Tnt.class);
        assertThrows(Bound.class, () -> tnt.doRender(Allocated.of(EntityTNTPrimed.class), 0, 0, 0, 0, 0));
        var crystal = Allocated.of(Crystal.class);
        assertThrows(Bound.class, () -> crystal.doRender(Allocated.of(EntityEnderCrystal.class), 0, 0, 0, 0, 0));
        assertEquals(List.of("textures/entity/endercrystal/endercrystal.png"), CALLS);
    }

    public static class Items extends RenderItem {
        @Override
        public void renderItemOverlayIntoGUI(FontRenderer font, TextureManager tm, ItemStack stack, int x, int y, String text) {
            CALLS.add("long " + text);
        }

        @Override
        public void renderEffect(TextureManager manager, int x, int y) {
            CALLS.add("shimmer " + x + " " + y);
        }
    }

    @Test
    void anItemRendererIsAskedForTheLongOverlayAndItsShimmer() {
        var items = new Items();
        items.renderItemOverlayIntoGUI(null, null, null, 1, 2);
        assertEquals(List.of("long null"), CALLS);
        CALLS.clear();
        var apple = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE));
        items.renderItemIntoGUI(null, null, apple, 3, 4, true);
        assertEquals(List.of("shimmer 3 4"), CALLS);
        CALLS.clear();
        items.renderItemIntoGUI(null, null, apple, 3, 4, false);
        items.renderItemIntoGUI(null, null, ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE)), 3, 4, true);
        assertEquals(List.of(), CALLS);
    }

    public static class Npc extends AbstractClientPlayer {
        Npc() {
            super(null, null);
        }

        @Override
        public String getCommandSenderName() {
            return "deadmau5";
        }

        @Override
        public boolean hasSkin() {
            return true;
        }

        @Override
        public boolean hasCape() {
            return true;
        }

        @Override
        public boolean getHideCape() {
            return false;
        }

        @Override
        public boolean isInvisible() {
            return false;
        }

        @Override
        public boolean isSneaking() {
            return false;
        }

        @Override
        public ResourceLocation getLocationSkin() {
            return new ResourceLocation("skins/test");
        }

        @Override
        public ResourceLocation getLocationCape() {
            return new ResourceLocation("capes/test");
        }
    }

    public static class Model extends ModelBiped {
        @Override
        public void renderEars(float scale) {
            CALLS.add("ear " + scale);
        }

        @Override
        public void renderCloak(float scale) {
            CALLS.add("cloak " + scale);
        }
    }

    @Test
    void aPlayerAModMadeHasItsCloakAndEars() throws Exception {
        var renderer = Allocated.of(RenderPlayer.class);
        renderer.modelBipedMain = Allocated.of(Model.class);
        var npc = Allocated.of(Npc.class);
        NoPicture.during(() -> {
            renderer.mcc$renderCape(npc, 0.5F);
            renderer.mcc$renderEars(npc, 0.5F);
        });
        assertEquals(List.of("cloak 0.0625", "ear 0.0625", "ear 0.0625"), CALLS);
    }

    /** A mod that asks its renderer between two frames is told the same steps. */
    @Test
    void theyAreAskedOutsideAFrameToo() throws Exception {
        var renderer = Allocated.of(RenderPlayer.class);
        renderer.modelBipedMain = Allocated.of(Model.class);
        var npc = Allocated.of(Npc.class);
        renderer.mcc$renderEars(npc, 0.5F);
        renderer.mcc$renderCape(npc, 0.5F);
        assertEquals(List.of("ear 0.0625", "ear 0.0625", "cloak 0.0625"), CALLS);
    }

    @Test
    void theCloakOfSuchAPlayerHangsWhereItStandsUntilTheModSaysOtherwise() throws Exception {
        var npc = Allocated.of(Npc.class);
        Entity.mcc$set$posX(npc, 5.0D);
        assertEquals(5.0D, Npc.mcc$get$field_71094_bP(npc));
        Npc.mcc$set$field_71094_bP(npc, 3.0D);
        assertEquals(3.0D, Npc.mcc$get$field_71094_bP(npc));
        assertEquals(0.0D, Npc.mcc$get$field_71085_bR(npc));
    }
}
