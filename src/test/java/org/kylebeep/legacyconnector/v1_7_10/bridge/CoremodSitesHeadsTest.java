package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.FoodStats;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.client.GameParticles;

/** Hooks at the head of short methods, bound to the places as a start binds them: by their declared types, with the op the loader lists. */
class CoremodSitesHeadsTest {
    public static final List<String> TOLD = new ArrayList<>();

    public static class Hooks {
        public static boolean place(World world, int x, int y, int z, Block block, int meta, int flags) {
            TOLD.add("place " + x + " " + y + " " + z + " " + (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone) + " " + meta + " " + flags);
            return y > 100;
        }

        public static boolean eats(FoodStats stats, int food, float modifier) {
            TOLD.add("eats " + stats.getFoodLevel() + " " + food + " " + modifier);
            return food == 13;
        }

        public static void ate(FoodStats stats, int food, float modifier) {
            TOLD.add("ate " + stats.getFoodLevel() + " " + food + " " + modifier);
        }

        public static void ate1122(legacyconnector.v1_12_2.net.minecraft.util.FoodStats stats, int food, float modifier) {
            TOLD.add("ate1122 " + stats.getFoodLevel());
        }

        public static Object asked;

        public static boolean eatsFrom(FoodStats stats, int food, float modifier) {
            asked = stats;
            return food == 13;
        }

        public static void eatsFrom1122(legacyconnector.v1_12_2.net.minecraft.util.FoodStats stats, int food, float modifier) {
            asked = stats;
        }

        public static void counted() {
            TOLD.add("particle");
        }

        public static boolean dropped(legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX fx) {
            TOLD.add(fx.getClass().getSuperclass().getSimpleName() + " " + Entity.mcc$get$posY(fx) + " " + Entity.mcc$get$motionX(fx) + " " + fx.getRedColorF() + " " + fx.getFXLayer());
            fx.setRBGColorF(0.25F, 0.5F, 0.75F);
            fx.multipleParticleScaleBy(2.0F);
            Entity.mcc$set$motionX(fx, 9.0D);
            return Entity.mcc$get$posY(fx) > 100;
        }

        public static boolean dropped1122(legacyconnector.v1_12_2.net.minecraft.client.particle.Particle particle) {
            TOLD.add("1122 " + particle.getRedColorF() + " " + particle.getFXLayer());
            particle.setMaxAge(77);
            particle.setAlphaF(0.5F);
            return false;
        }

        public static float heal(EntityLivingBase entity, float amount) {
            return amount * 2;
        }

        public static void primed(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper creeper, String sound, float volume, float pitch, EntityLivingBase self) {
            TOLD.add("primed " + sound + " " + volume + " " + pitch + " " + (creeper == self));
        }

        public static float healedAlone(float amount) {
            return amount * 3;
        }

        public static boolean stays(World world, int x, int y, int z) {
            return y == 70;
        }

        public static void draws(legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render render, legacyconnector.v1_7_10.net.minecraft.entity.Entity entity,
                double x, double y, double z, float yaw, float partialTicks) {
            TOLD.add("draws " + render.getClass().getName());
        }

        public static boolean fuel(ItemStack stack) {
            return stack != null;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void forget() {
        TOLD.clear();
    }

    /** The hook listed at the place while {@code run} runs. */
    @SuppressWarnings("unchecked")
    private static void with(CoremodSites.Site site, String name, String desc, String op, Runnable run) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.7.10", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        var ready = CoremodSites.class.getDeclaredField("ready");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        var any = CoremodSites.Site.class.getDeclaredField("any");
        for (var f : List.of(ready, list, hooks, any)) f.setAccessible(true);
        Object readyBefore = ready.get(null), hooksBefore = hooks.get(site), anyBefore = any.get(site);
        var listed = new CoremodSites.Listed("test#head", Hooks.class.getName().replace('.', '/'), name, desc, op);
        try {
            mods.clear();
            mods.add(rec);
            ready.set(null, true);
            ((List<Object>) list.get(site)).add(listed);
            any.set(site, true);
            hooks.set(site, null);
            assertTrue(site.active(), name + " is bound");
            run.run();
            assertEquals(0, site.failureCount(), name);
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            any.set(site, anyBefore);
            hooks.set(site, hooksBefore);
            ready.set(null, readyBefore);
            mods.clear();
            mods.addAll(previous);
        }
    }

    private static final String WORLD = "Lnet/minecraft/world/World;";

    @Test
    void aBlockIsRefusedWithWhatTheMethodReturned() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        String desc = "(" + WORLD + "IIILnet/minecraft/block/Block;II)Z";
        with(CoremodSitesHeads.SET_BLOCK, "place", desc, "answers:true:0", () -> {
            assertEquals(false, CoremodSitesHeads.setBlock(level, new BlockPos(1, 120, 3), Blocks.STONE.defaultBlockState(), 3));
            assertNull(CoremodSitesHeads.setBlock(level, new BlockPos(1, 50, 3), Blocks.STONE.defaultBlockState(), 2));
        });
        assertEquals(List.of("place 1 120 3 true 0 3", "place 1 50 3 true 0 2"), TOLD);
        with(CoremodSitesHeads.SET_BLOCK, "place", desc, "answers:true:1",
                () -> assertEquals(true, CoremodSitesHeads.setBlock(level, new BlockPos(1, 120, 3), Blocks.STONE.defaultBlockState(), 3)));
        with(CoremodSitesHeads.SET_BLOCK, "place", desc, "",
                () -> assertNull(CoremodSitesHeads.setBlock(level, new BlockPos(1, 120, 3), Blocks.STONE.defaultBlockState(), 3), "a hook that is only told"));
    }

    /** A generator writes into chunks being made, which are no level: the legacy call asks there. */
    @Test
    void aGeneratorsBlockIsRefusedToo() throws Exception {
        var region = GenRegionForTests.readable();
        with(CoremodSitesHeads.SET_BLOCK, "place", "(" + WORLD + "IIILnet/minecraft/block/Block;II)Z", "answers:true:0",
                () -> assertFalse(World.mcc$wrap(region).setBlock(1, 120, 3, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2)));
        assertEquals(List.of("place 1 120 3 true 0 2"), TOLD);
        assertTrue(region.blocks.isEmpty());
    }

    /** The game's food data as the mixin of the places leaves it. */
    private static class HookedFood extends FoodData {
        @Override
        public void eat(int food, float modifier) {
            if (CoremodSitesHeads.foodRefused(this, food, modifier)) return;
            super.eat(food, modifier);
        }
    }

    /** {@code this} of the method, not another view of the same data; also one of a mod's own class. */
    @Test
    void theFoodHookGetsTheObjectTheMethodRunsOn() throws Exception {
        String desc = "(Lnet/minecraft/util/FoodStats;IF)";
        var data = new HookedFood();
        data.setFoodLevel(5);
        var own = new FoodStats(data) {};
        with(CoremodSitesHeads.FOOD_BEFORE, "eatsFrom", desc + "Z", "", () -> {
            own.addStats(4, 0.5F);
            assertSame(own, Hooks.asked);
            assertEquals(9, data.getFoodLevel());
            own.addStats(13, 0.5F);
            assertEquals(9, data.getFoodLevel());
            data.eat(1, 0.5F);
            assertFalse(Hooks.asked == own, "the method is over");
        });
        var newer = legacyconnector.v1_12_2.net.minecraft.util.FoodStats.mcc$of(data);
        with(CoremodSitesHeads.FOOD_BEFORE, "eatsFrom1122", desc + "V", "", () -> newer.addStats(1, 0.5F));
        assertSame(newer, Hooks.asked);
    }

    /** A particle of the game with the fields as the accessors give them. */
    private static final class GameParticle extends net.minecraft.client.particle.Particle
            implements org.kylebeep.legacyconnector.mixin.ParticleFieldsAccess, org.kylebeep.legacyconnector.mixin.ParticleSizeAccess {
        float size = 0.1F;

        GameParticle(double y) {
            super(null, 1, y, 3);
            setParticleSpeed(0.5, 0, 0);
            setColor(0.6F, 0.6F, 0.6F);
        }

        @Override public void render(com.mojang.blaze3d.vertex.VertexConsumer to, net.minecraft.client.Camera camera, float partial) {}
        @Override public net.minecraft.client.particle.ParticleRenderType getRenderType() { return net.minecraft.client.particle.ParticleRenderType.TERRAIN_SHEET; }
        @Override public double legacyconnector$xo() { return xo; }
        @Override public double legacyconnector$yo() { return yo; }
        @Override public double legacyconnector$zo() { return zo; }
        @Override public double legacyconnector$xd() { return xd; }
        @Override public double legacyconnector$yd() { return yd; }
        @Override public double legacyconnector$zd() { return zd; }
        @Override public float legacyconnector$red() { return rCol; }
        @Override public float legacyconnector$green() { return gCol; }
        @Override public float legacyconnector$blue() { return bCol; }
        @Override public float legacyconnector$alpha() { return alpha; }
        @Override public int legacyconnector$age() { return age; }
        @Override public void legacyconnector$age(int value) { age = value; }
        @Override public float legacyconnector$gravity() { return gravity; }
        @Override public void legacyconnector$gravity(float value) { gravity = value; }
        @Override public float legacyconnector$size() { return size; }
        @Override public void legacyconnector$size(float value) { size = value; }
    }

    @Test
    void aParticleOfTheGameIsShownChangedAndDropped() throws Exception {
        assertFalse(GameParticles.refused(new GameParticle(5)), "no hook");
        with(CoremodSitesHeads.Client.PARTICLE, "counted", "()V", "", () -> assertFalse(GameParticles.refused(new GameParticle(5))));
        with(CoremodSitesHeads.Client.PARTICLE, "dropped", "(Lnet/minecraft/client/particle/EntityFX;)Z", "", () -> {
            var particle = new GameParticle(5);
            int life = particle.getLifetime();
            assertFalse(GameParticles.refused(particle));
            assertEquals(List.of(9.0, 0.25F, 0.5F, 0.75F, 0.2F, life, 5.0, true),
                    List.of(particle.legacyconnector$xd(), particle.legacyconnector$red(), particle.legacyconnector$green(), particle.legacyconnector$blue(), particle.size,
                            particle.getLifetime(), particle.getPos().y, particle.isAlive()));
            assertTrue(GameParticles.refused(new GameParticle(120)));
        });
        with(CoremodSitesHeads.Client.PARTICLE_1122, "dropped1122", "(Lnet/minecraft/client/particle/Particle;)Z", "", () -> {
            var particle = new GameParticle(5);
            assertFalse(GameParticles.refused(particle));
            assertEquals(77, particle.getLifetime());
            assertEquals(0.5F, particle.legacyconnector$alpha());
        });
        assertEquals(List.of("particle", "EntityFX 5.0 0.5 0.6 1", "EntityFX 120.0 0.5 0.6 1", "1122 0.6 1"), TOLD);
    }

    @Test
    void foodIsAskedBeforeAndToldAfter() throws Exception {
        String desc = "(Lnet/minecraft/util/FoodStats;IF)";
        var data = new FoodData();
        data.setFoodLevel(5);
        with(CoremodSitesHeads.FOOD_BEFORE, "eats", desc + "Z", "", () -> {
            assertFalse(CoremodSitesHeads.foodRefused(data, 4, 0.5F));
            assertTrue(CoremodSitesHeads.foodRefused(data, 13, 0.5F));
        });
        with(CoremodSitesHeads.FOOD_AFTER, "ate", desc + "V", "", () -> CoremodSitesHeads.foodAdded(data, 4, 0.5F));
        with(CoremodSitesHeads.FOOD_AFTER, "ate1122", desc + "V", "", () -> CoremodSitesHeads.foodAdded(data, 4, 0.5F));
        assertEquals(List.of("eats 5 4 0.5", "eats 5 13 0.5", "ate 5 4 0.5", "ate1122 5"), TOLD);
    }

    @Test
    void theAmountHealedIsTheHooks() throws Exception {
        with(CoremodSitesHeads.HEAL_AMOUNT, "heal", "(Lnet/minecraft/entity/EntityLivingBase;F)F", "",
                () -> assertEquals(6F, CoremodSitesHeads.HEAL_AMOUNT.modify(2, null, null, 3F)));
        with(CoremodSitesHeads.HEAL_AMOUNT, "healedAlone", "(F)F", "", () -> assertEquals(9F, CoremodSitesHeads.HEAL_AMOUNT.modify(2, null, null, 3F)));
    }

    /** A mixin's replacement of the call gets the call's values, then the object it is made in. */
    @Test
    void theFuseSoundIsTheHooks() throws Exception {
        var creeper = org.kylebeep.legacyconnector.Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper.class);
        String type = "Lnet/minecraft/entity/monster/EntityCreeper;";
        with(CoremodSitesMobs.CREEPER_PRIMED, "primed", "(" + type + "Ljava/lang/String;FFLnet/minecraft/entity/EntityLivingBase;)V", "",
                () -> assertTrue(CoremodSitesMobs.CREEPER_PRIMED.stands(creeper, "creeper.primed", 1F, 0.5F, creeper)));
        assertEquals(List.of("primed creeper.primed 1.0 0.5 true"), TOLD);
        assertFalse(CoremodSitesMobs.creeperPrimed(creeper, 1F, 0.5F), "without a hook the game's sound is played");
    }

    @Test
    void theCactusStaysWhereTheHookSays() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        var cactus = Blocks.CACTUS.defaultBlockState();
        with(CoremodSitesHeads.CACTUS, "stays", "(" + WORLD + "III)Z", "answers:true:1", () -> {
            assertEquals(true, CoremodSitesHeads.cactusStays(cactus, level, new BlockPos(0, 70, 0)));
            assertNull(CoremodSitesHeads.cactusStays(cactus, level, new BlockPos(0, 71, 0)), "the cactus decides");
        });
        with(CoremodSitesHeads.CACTUS, "stays", "(" + WORLD + "III)Z", "answers:itself",
                () -> assertEquals(false, CoremodSitesHeads.cactusStays(cactus, level, new BlockPos(0, 71, 0))));
    }

    /** A mob of the game whose renderer a mod replaced: the hook is asked where the mod's renderer runs, and gets that one. */
    @Test
    void aReplacedMobsRendererIsHandedOutWhereItRuns() throws Exception {
        var context = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.renderer.entity.EntityRendererProvider.Context.class);
        var game = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.client.renderer.entity.PigRenderer.class);
        var old = org.kylebeep.legacyconnector.Allocated.of(org.kylebeep.legacyconnector.v1_7_10.client.LegacyEntityRenderer.class);
        var answer = org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.around(context, game, old);
        org.junit.jupiter.api.Assertions.assertNotSame(old, answer);
        assertFalse(CoremodSitesRender.runsAnOldOne(game), "the game's own");
        assertTrue(CoremodSitesRender.runsAnOldOne(old));
        assertTrue(CoremodSitesRender.runsAnOldOne(answer));
        var pig = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.animal.Pig.class);
        with(CoremodSitesRender.ENTITY_RENDER, "draws", "(Lnet/minecraft/client/renderer/entity/Render;Lnet/minecraft/entity/Entity;DDDFF)V", "",
                () -> assertFalse(CoremodSitesRender.modernEntity(answer, pig, 0, 0, 0, 0, 0, new com.mojang.blaze3d.vertex.PoseStack(), null, 0, null)));
        assertEquals(List.of(), TOLD);
    }

    @Test
    void anItemIsFuelWhenTheHookSays() throws Exception {
        with(CoremodSitesHeads.FUEL, "fuel", "(Lnet/minecraft/item/ItemStack;)Z", "answers:true:1", () -> {
            assertEquals(true, CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)));
            assertTrue(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace.isItemFuel(
                    ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE))));
        });
        assertNull(CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)), "nobody asks without a hook");
    }
}
