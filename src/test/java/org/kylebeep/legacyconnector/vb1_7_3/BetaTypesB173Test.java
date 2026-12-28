package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import legacyconnector.vb1_7_3.net.minecraft.achievement.Achievements;
import legacyconnector.vb1_7_3.net.minecraft.block.*;
import legacyconnector.vb1_7_3.net.minecraft.block.entity.DispenserBlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import legacyconnector.vb1_7_3.net.minecraft.client.gui.hud.InGameHud;
import legacyconnector.vb1_7_3.net.minecraft.client.util.Timer;
import legacyconnector.vb1_7_3.net.minecraft.entity.Entity;
import legacyconnector.vb1_7_3.net.minecraft.entity.mob.*;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.*;
import legacyconnector.vb1_7_3.net.minecraft.inventory.SimpleInventory;
import legacyconnector.vb1_7_3.net.minecraft.item.*;
import legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound;
import legacyconnector.vb1_7_3.net.minecraft.screen.DispenserScreenHandler;
import legacyconnector.vb1_7_3.net.minecraft.stat.*;
import legacyconnector.vb1_7_3.net.minecraft.world.BlockEvent;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import legacyconnector.vb1_7_3.net.minecraft.world.dimension.Dimension;
import legacyconnector.vb1_7_3.org.lwjgl.util.Point;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Small Beta types mods build, extend or read: what each answers without a running game. */
class BetaTypesB173Test {
    @BeforeAll static void boot() throws Exception { InteractionManagerB173Test.bootstrap(); }

    /** A column with a block at y 10 and nothing else but what the test places. */
    private static final class Column extends World {
        final int[] ids = new int[128];
        final List<String> scheduled = new ArrayList<>();
        final List<Entity> spawned = new ArrayList<>();
        boolean loaded;
        Column() { super(null, "Column", new Dimension(), 0L); }
        @Override public int getBlockId(int x, int y, int z) { return y < 0 || y > 127 ? 0 : ids[y]; }
        @Override public Material getMaterial(int x, int y, int z) { return getBlockId(x, y, z) == 9 ? Material.WATER : getBlockId(x, y, z) == 0 ? Material.AIR : Material.STONE; }
        @Override public boolean setBlock(int x, int y, int z, int id) { ids[y] = id; return true; }
        @Override public boolean isRegionLoaded(int x, int y, int z, int range) { return loaded; }
        @Override public void scheduleBlockUpdate(int x, int y, int z, int id, int delay) { scheduled.add(y + ":" + id + ":" + delay); }
        @Override public boolean spawnEntity(Entity entity) { spawned.add(entity); return true; }
    }

    @Test void sandWaitsThreeTicksThenFalls() {
        int[] mark = ContentB173.mark();
        Block before = Block.BLOCKS[252];
        Block.BLOCKS[252] = null;
        try {
            var sand = new SandBlock(252, 18);
            assertSame(Material.SAND, sand.material);
            var column = new Column();
            sand.onPlaced(column, 0, 20, 0);
            sand.neighborUpdate(column, 0, 20, 0, 1);
            assertEquals(List.of("20:252:3", "20:252:3"), column.scheduled);

            column.ids[10] = 1; column.ids[11] = 9; column.ids[12] = 51; column.ids[20] = 252;
            column.loaded = true;
            sand.onTick(column, 0, 20, 0, new Random(0));
            assertEquals(1, column.spawned.size());
            assertEquals(252, column.ids[20], "the falling entity takes the block away itself");

            // with fallInstantly, or at the border of the loaded land, it drops at once through air, fire and water
            column.spawned.clear();
            SandBlock.fallInstantly = true;
            sand.onTick(column, 0, 20, 0, new Random(0));
            assertTrue(column.spawned.isEmpty());
            assertEquals(0, column.ids[20]);
            assertEquals(252, column.ids[11]);

            column.ids[10] = 0; column.ids[11] = 0; column.ids[15] = 252;
            sand.onTick(column, 0, 15, 0, new Random(0));
            for (int id : column.ids) assertNotEquals(252, id, "fell out of the world");
        } finally {
            SandBlock.fallInstantly = false;
            Block.BLOCKS[252] = before;
            ContentB173.release(mark);
        }
    }

    @Test void oreDropsItself() {
        int[] mark = ContentB173.mark();
        Block before = Block.BLOCKS[253];
        Block.BLOCKS[253] = null;
        try {
            var ore = new OreBlock(253, 33);
            assertSame(Material.STONE, ore.material);
            var random = new Random(5);
            assertEquals(253, ore.getDroppedItemId(3, random));
            assertEquals(1, ore.getDroppedItemCount(random));
            assertEquals(new Random(5).nextInt(), random.nextInt(), "no random number used");
        } finally {
            Block.BLOCKS[253] = before;
            ContentB173.release(mark);
        }
        var sound = new SandSoundGroup("sand", 1, 1);
        assertEquals("step.gravel", sound.getBreakSound());
        assertEquals("step.sand", sound.getSound());
    }

    @Test void blockEventsSortByTimeThenAge() {
        var late = new BlockEvent(1, 2, 3, 4).get(9L);
        var first = new BlockEvent(1, 2, 3, 5).get(5L);
        var second = new BlockEvent(1, 2, 3, 4).get(5L);
        assertEquals(List.of(first, second, late), new ArrayList<>(new TreeSet<>(List.of(late, second, first))));
        assertEquals(late, second, "equal by place and block, not by time");
        assertEquals(1, new HashSet<>(List.of(late)).stream().filter(second::equals).count());
        assertEquals((((1 * 1024 + 3) * 128) + 2) * 256 + 4, late.hashCode());
        assertNotEquals(first, second);
    }

    @Test void pointIsLwjglsPoint() {
        var point = new Point(3, 4);
        point.translate(1, -1);
        assertEquals(new Point(4, 3), point);
        assertEquals(new Point(point), point);
        assertEquals(7 * 8 / 2 + 4, point.hashCode());
        point.setLocation(new Point(9, 8));
        assertEquals(9, point.getX());
        assertEquals(8, point.getY());
        assertNotEquals(point, null);
    }

    @Test void statisticsWriteTimeAndDistance() {
        assertEquals("1.5 s", Stat.TIME_PROVIDER.format(30));
        assertEquals("1.00 m", Stat.TIME_PROVIDER.format(1200).replace(',', '.'));
        assertEquals("50 cm", Stat.DISTANCE_PROVIDER.format(50));
        assertEquals("0.51 m", Stat.DISTANCE_PROVIDER.format(51).replace(',', '.'));
        assertEquals("1.00 km", Stat.DISTANCE_PROVIDER.format(100000).replace(',', '.'));
        assertEquals("1,234,567", Stat.INTEGER_FORMAT.format(1234567));
        assertEquals("1.00 km", Stats.WALK_ONE_CM.format(100000).replace(',', '.'));
        var own = new SimpleStat(91931, "own", value -> "<" + value + ">").addStat();
        assertEquals("<4>", own.format(4));
        assertEquals("own", own.toString());
        assertTrue(Stats.GENERAL_STATS.contains(own));
        assertThrows(RuntimeException.class, () -> new SimpleStat(91931, "again").addStat());
    }

    @Test void achievementTreeIsBetas() {
        assertSame(Achievements.CRAFT_WORKBENCH, Achievements.CRAFT_SWORD.parent);
        assertSame(Achievements.CRAFT_SWORD, Achievements.KILL_COW.parent);
        assertSame(Achievements.KILL_COW, Achievements.FLY_PIG.parent);
        assertSame(Achievements.CRAFT_HOE, Achievements.CRAFT_CAKE.parent);
        assertTrue(Achievements.FLY_PIG.isChallenge());
        assertTrue(Achievements.CRAFT_RAIL.isChallenge());
        assertFalse(Achievements.KILL_ENEMY.isChallenge());
        assertEquals(5242880 + 13, Achievements.KILL_ENEMY.id);
    }

    @Test void inventoryRemembersAChangeAndWornArmourCountsLess() {
        int[] mark = ContentB173.mark();
        try {
            var player = new ClientPlayerEntity(null) {};
            var inventory = player.inventory;
            assertEquals(0, inventory.getTotalArmorDurability());
            inventory.dirty = false;
            inventory.markDirty();
            assertTrue(inventory.dirty);
            for (int slot = 0; slot < 4; slot++) inventory.armor[3 - slot] = new ItemStack(new ArmorItem(30110 + slot, 2, 0, slot));
            assertEquals(20, inventory.getTotalArmorDurability());
            inventory.armor[0].setDamage(1);
            assertEquals(19, inventory.getTotalArmorDurability());
        } finally {
            ContentB173.release(mark);
        }
    }

    private static final class Flagged extends Entity {
        Flagged() { super(null); }
        boolean flag(int bit) { return getFlag(bit); }
        void flag(int bit, boolean on) { setFlag(bit, on); }
    }

    @Test void entityFlags() {
        var entity = new Flagged();
        for (int bit = 0; bit < 8; bit++) assertFalse(entity.flag(bit));
        entity.flag(1, true);
        entity.flag(7, true);
        assertTrue(entity.isSneaking());
        assertTrue(entity.flag(7));
        entity.flag(1, false);
        assertFalse(entity.isSneaking());
        assertTrue(entity.flag(7));
        entity.fireTicks = 5;
        assertTrue(entity.flag(0));
        assertTrue(entity.isOnFire());
        entity.vehicle = new Flagged();
        assertTrue(entity.flag(2));
    }

    @Test void dispenserKeepsNineStacks() {
        var dispenser = new DispenserBlockEntity();
        assertEquals("Trap", dispenser.getName());
        assertEquals(9, dispenser.size());
        assertNull(dispenser.getItemToDispense());
        dispenser.setStack(8, new ItemStack(287, 70, 0));
        assertEquals(64, dispenser.getStack(8).count);
        assertEquals(1, dispenser.getItemToDispense().count);
        assertEquals(63, dispenser.getStack(8).count);
        assertEquals(3, dispenser.removeStack(8, 3).count);
        var nbt = new NbtCompound();
        dispenser.writeNbt(nbt);
        var read = new DispenserBlockEntity();
        read.readNbt(nbt);
        assertEquals(60, read.getStack(8).count);
        assertEquals(287, read.getStack(8).itemId);
        assertNull(read.getStack(0));
        assertEquals(60, read.removeStack(8, 64).count);
        assertNull(read.getStack(8));

        var handler = new DispenserScreenHandler(new SimpleInventory("player", 36), dispenser);
        assertEquals(45, handler.slots.size());
    }

    @Test void slimeSizesAndGhast() {
        var world = new Column();
        var slime = new SlimeEntity(world);
        assertTrue(List.of(1, 2, 4).contains(slime.getSize()));
        slime.setSize(4);
        assertEquals(4, slime.getSize());
        assertEquals(16, slime.health);
        assertEquals(2.4F, slime.width);
        var nbt = new NbtCompound();
        slime.writeNbt(nbt);
        assertEquals(3, nbt.getInt("Size"));
        slime.health = 0;
        slime.markDead();
        assertEquals(4, world.spawned.size());
        for (var part : world.spawned) assertEquals(2, ((SlimeEntity) part).getSize());
        var ghast = new GhastEntity(world);
        assertEquals(4.0F, ghast.width);
        assertEquals("/mob/ghast.png", ghast.getTexture());
        assertEquals(1, ghast.getLimitPerChunk());
        assertTrue(VanillaMobsB173.handles(SlimeEntity.class));
        assertTrue(VanillaMobsB173.handles(GhastEntity.class));
        assertFalse(VanillaMobsB173.handles(new SlimeEntity(world) {}.getClass()), "a mod's own slime runs its own code");
    }

    @Test void ghastsMissALittle() {
        var draws = new Random(3);
        double x = 10 + draws.nextGaussian() * 0.4, y = -2 + draws.nextGaussian() * 0.4, z = 5 + draws.nextGaussian() * 0.4;
        var way = GhastEntity.mcc$aim(new Random(3), 10, -2, 5);
        assertEquals(1, way.length(), 1e-9);
        assertEquals(x / z, way.x / way.z, 1e-9);
        assertEquals(y / z, way.y / way.z, 1e-9);
    }

    @Test void aSittingWolfTurnsItsHeadSlower() throws Exception {
        var pitch = legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity.class.getDeclaredMethod("getMaxLookPitchChange");
        pitch.setAccessible(true);
        var wolf = new legacyconnector.vb1_7_3.net.minecraft.entity.passive.WolfEntity(new Column());
        assertEquals(40, pitch.invoke(wolf));
        wolf.setSitting(true);
        assertEquals(20, pitch.invoke(wolf));
    }

    @Test void aSpawnedMobKeepsHealthOriginalCodeChose() {
        var slime = new SlimeEntity(new Column());
        slime.setSize(4);
        assertEquals(slime.health, VanillaMobsB173.freshHealth(slime));
        slime.health = 3;
        assertEquals(16, VanillaMobsB173.freshHealth(slime));
    }

    @Test void timerRateStaysInWhatTheGameAllows() {
        assertEquals(20, TimerB173.rate(new Timer(20)));
        assertEquals(1, TimerB173.rate(new Timer(0)));
        assertEquals(600, TimerB173.rate(new Timer(1e9F)));
        assertEquals(20, TimerB173.rate(new Timer(Float.NaN)));
        var slow = new Timer(20);
        slow.tpsScale = .5F;
        assertEquals(10, TimerB173.rate(slow));
    }

    @Test void chatListHoldsWhatTheClientShows() {
        InGameHud.mcc$cleared();
        try {
            InGameHud.mcc$received("a".repeat(120), text -> text.length() * 4);
            assertEquals(List.of("a".repeat(40), "a".repeat(80)), InGameHud.mcc$lines().stream().map(line -> line.text).toList());
            InGameHud.mcc$tick();
            InGameHud.mcc$received("new", text -> 0);
            assertEquals(0, InGameHud.mcc$lines().get(0).age);
            assertEquals(1, InGameHud.mcc$lines().get(1).age);
            for (int i = 0; i < 60; i++) InGameHud.mcc$received("" + i, text -> 0);
            assertEquals(50, InGameHud.mcc$lines().size());
            assertEquals("59", InGameHud.mcc$lines().get(0).text);
            // a mod reaches the list as Beta's private field
            assertDoesNotThrow(() -> InGameHud.class.getDeclaredField("messages"));
        } finally {
            InGameHud.mcc$cleared();
        }
    }

    @Test void achievementBoxGoesOverTheWire() {
        var shown = new HudOverlayB173.Achievement(true, false, "N\u00e4me", "Text", net.minecraft.resources.Identifier.parse("minecraft:book"));
        assertEquals(shown, HudOverlayB173.decodeAchievement(HudOverlayB173.encodeAchievement(shown)));
        var plain = new HudOverlayB173.Achievement(false, true, "a", "b", null);
        assertEquals(plain, HudOverlayB173.decodeAchievement(HudOverlayB173.encodeAchievement(plain)));
        assertNull(HudOverlayB173.decodeAchievement(new byte[] {1}));
        assertNull(HudOverlayB173.encodeAchievement(new HudOverlayB173.Achievement(false, false, "x".repeat(70000), "", null)));
    }

    @Test void newPlayersLookNorth() {
        var minecraft = new InteractionManagerB173Test.CallbackMinecraft();
        var player = new ClientPlayerEntity(null) {};
        minecraft.interactionManager.preparePlayer(player);
        assertEquals(-180, player.yaw);
    }
}
