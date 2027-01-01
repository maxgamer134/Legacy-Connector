package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.GameRules;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.GameList;
import testmod1710.GridWorld1710;

/**
 * 1.7.10's dragon flies, pushes, bites, breaks blocks and heals as the original class did in the same small scenes: the numbers below are what the game's own class
 * answered for them, with the same seed.
 */
class OldDragon1710Test {
    /** Scene, tick, place, yaw, beat, target, slowed | head | second wing | end of the tail; then what it did to the world. */
    private static final String ORIGINAL = """
            alone 50 28.1442 91.0339 -27.0053 25.4279 1.5930 32.8292 87.5957 -40.0540 false | 30.5374 91.0107 -31.8123 | 24.0802 93.0339 -28.9374 | 24.2441 93.6420 -20.8232
            alone 100 46.9559 84.3190 -45.0709 -173.5482 2.9918 40.0755 84.0018 -13.7334 false | 46.5145 84.3795 -39.5951 | 51.4274 86.3190 -44.5650 | 42.9978 86.1955 -50.9056
            alone 150 40.4460 89.4491 -2.1429 -116.5198 4.1417 -41.2522 113.0691 38.2866 false | 35.7525 89.6054 0.4344 | 42.4549 91.4491 1.8837 | 44.9830 89.9917 -7.6617
            alone 200 -4.9533 102.6207 23.5326 -103.8789 5.2259 -55.9137 113.0691 29.3728 false | -10.1151 102.7019 25.0295 | -3.8741 104.6207 27.9013 | 2.1059 103.0100 21.5660
            alone 250 -58.0240 112.0915 31.6730 -17.6950 6.2339 -10.6573 105.1689 18.3303 false | -62.1963 111.5573 28.1613 | -62.3110 114.0915 33.0406 | -52.8569 112.6061 36.7177
            alone 300 -36.8554 107.2342 19.2421 71.2438 7.7976 2.4085 105.1689 5.6065 false | -31.7636 107.2636 17.2081 | -38.3025 109.2342 14.9811 | -43.9207 109.2043 21.6883
            alone 350 4.4583 105.1623 -5.6554 -37.6121 8.7373 -18.3847 105.1689 -23.0278 false | 2.4693 105.1881 -10.7822 | 0.8938 107.1623 -2.9091 | 4.7771 106.7970 1.5020
            alone 400 -20.2109 95.1828 -31.8197 -157.1383 9.8255 -21.8928 78.3298 -1.3262 false | -24.1021 94.7147 -28.7619 | -16.0644 97.1828 -30.0713 | -14.3983 98.4859 -34.1506
            alone events 0 taken [0, 0, 0, 0] clouds 0 wings 0
            alone bites 0
            player 50 25.6946 87.5992 18.6029 128.8747 2.3542 40.0000 83.6413 30.0000 false | 29.8336 87.5835 21.9705 | 28.5186 89.5992 15.0993 | 20.3809 90.4355 13.6392
            player 100 48.1020 88.3406 29.5920 -34.2442 3.9991 38.6664 89.3924 14.1443 false | 44.4493 88.2703 25.5146 | 44.3821 90.3406 32.1239 | 46.4973 89.2133 36.2752
            player 150 21.7577 95.8309 -9.0567 -18.3787 5.1392 6.2821 112.3429 -61.2571 false | 19.8207 96.0360 -14.0325 | 17.4873 97.8309 -7.6381 | 25.4303 96.2807 -2.8164
            player 200 3.2451 111.0012 -62.2062 4.0400 6.1737 40.0000 84.6289 30.0000 false | 1.9883 110.5619 -67.3702 | -1.2437 113.0012 -62.5230 | 3.3315 111.0766 -54.9653
            player 250 9.8718 101.9700 -60.2582 160.7763 7.7462 40.0000 84.6005 30.0000 false | 11.5840 101.9377 -55.1332 | 14.1208 103.9700 -61.7400 | 8.4167 104.4581 -67.4639
            player 300 27.2844 91.7757 -8.6227 161.7119 8.5283 40.0000 83.9230 30.0000 false | 28.9858 91.7184 -3.4842 | 31.5570 93.7757 -10.0351 | 24.9608 94.1839 -15.6284
            player 350 44.4267 88.1368 38.5929 62.8597 9.5105 43.9356 114.0534 -53.0740 false | 49.6624 88.4175 39.9573 | 42.3739 90.1368 34.5884 | 37.6699 89.4075 36.9848
            player 400 50.7871 100.3625 7.6559 5.0686 11.3081 59.8569 114.0534 -62.5953 false | 51.1031 100.3887 2.2682 | 46.3047 102.3625 7.2586 | 50.1993 100.8114 14.9918
            player events 47 taken [0, 0, 0, 0] clouds 0 wings 0
            player event bite 10.0 mob
            player event bite 10.0 mob
            player event push 1.0759 0.2000 0.6291
            player event push 1.0759 0.2000 0.6291
            player bites 4
            floor 50 13.6309 81.6344 5.2745 122.2071 1.7220 20.0000 79.5074 10.0000 true | 18.1848 81.6684 7.6829 | 16.0293 83.6344 1.4669 | 6.9794 85.0824 3.2063
            floor 100 45.1004 98.5454 33.2249 156.0324 2.4281 46.9422 114.4571 47.5076 false | 47.3938 99.2003 37.5027 | 49.2123 100.5454 31.3966 | 41.8456 97.8056 27.4705
            floor 150 46.1099 116.5862 56.8796 -37.6352 4.1650 29.4036 114.4571 37.0175 false | 43.0673 116.3402 52.3016 | 42.5465 118.5862 59.6273 | 52.6756 117.4785 60.0751
            floor 200 13.6245 108.2989 22.0222 -11.3032 5.0943 20.0000 79.5757 10.0000 false | 10.9082 107.6756 17.6218 | 9.2118 110.2989 22.9040 | 16.9369 110.5178 28.1601
            floor events 23 taken [0, 645, 649, 0] clouds 133 wings 0
            floor event bite 10.0 mob
            floor event push 0.6845 0.2000 0.7087
            floor event bite 10.0 mob
            floor event push 0.7633 0.2000 0.9014
            floor bites 4
            kept 50 2.2864 106.3257 -25.4948 -41.3384 2.0239 -19.0981 113.6296 -50.2184 false | -0.4602 106.2660 -29.9549 | -1.0921 108.3257 -22.5227 | 2.5468 106.0927 -18.7488
            kept 100 -18.7085 114.1785 -62.4834 83.0454 3.2745 0.1742 113.6296 -45.5141 false | -15.3324 114.0487 -66.8180 | -19.2537 116.1785 -66.9502 | -22.9281 115.2055 -56.9670
            kept 150 3.9922 113.6179 -47.8023 -163.5066 4.9091 -26.1395 113.5906 23.5509 false | 3.2291 113.6261 -42.3556 | 8.3070 115.6179 -46.5245 | 1.5029 115.1639 -54.4846
            kept 200 -10.9621 113.5862 -3.0277 -134.0136 5.9143 -40.1492 113.5906 12.0208 false | -14.4915 113.5866 1.1906 | -7.8355 115.5862 0.2087 | -6.2292 115.0862 -8.8288
            kept events 0 taken [0, 0, 0, 0] clouds 0 wings 0
            kept bites 0
            crystal 100 75.5054 110.6792 -56.0993 99.5989 2.7135 89.0879 110.8118 -48.8731 false | 80.9807 110.6272 -55.6542 | 76.2556 112.6792 -60.5363 | 68.1031 111.8360 -55.4515
            crystal health 159.0
            crystal health 159.0
            crystal events 1 taken [0, 0, 0, 0] clouds 0 wings 0
            crystal event hurt 10.0
            crystal bites 0
            client 1 6.6667 96.6667 3.6667 33.3333 0.2000 0.0000 100.0000 0.0000 false | 9.6889 96.6667 -0.9286 | 2.9069 98.6667 1.1939 | 2.5454 98.1667 9.9329
            client 2 8.3333 93.3333 4.3333 36.6667 0.4000 0.0000 100.0000 0.0000 false | 11.6173 90.0000 -0.0786 | 4.7235 95.3333 1.6465 | 3.8552 94.8333 10.3497
            client 3 10.0000 90.0000 5.0000 40.0000 0.6000 0.0000 100.0000 0.0000 false | 13.5350 83.3333 0.7865 | 6.5526 92.0000 2.1077 | 5.1795 91.5000 10.7457
            client 4 10.0000 90.0000 5.0000 40.0000 0.8000 0.0000 100.0000 0.0000 false | 13.5350 80.0000 0.7865 | 6.5526 92.0000 2.1077 | 5.1795 91.5000 10.7457
            client 100 10.0000 90.0000 5.0000 40.0000 20.8000 0.0000 100.0000 0.0000 false | 13.5350 90.0000 0.7865 | 6.5526 92.0000 2.1077 | 5.1795 91.5000 10.7457
            client events 0 taken [0, 0, 0, 0] clouds 0 wings 20
            client bites 0
            client dying clouds 1 10.0000 90.0000 5.0000 40.0000 20.8000 0.0000 100.0000 0.0000 false | 13.5350 90.0000 0.7865 | 6.5526 92.0000 2.1077 | 5.1795 91.5000 10.7457
            """;

    /** Made without a constructor. */
    public static class Land extends GridWorld1710 {
        List<String> events;
        List<Entity> victims;
        EntityEnderCrystal crystal;
        boolean floor;
        boolean griefing;
        Set<List<Integer>> gone;
        int[] taken;
        int clouds;
        int wings;

        int kind(int x, int y, int z) {
            return !floor || y > 92 || gone.contains(List.of(x, y, z)) ? 3 : Math.floorMod(x + y + z, 4);
        }

        @Override public Block getBlock(int x, int y, int z) {
            return switch (kind(x, y, z)) {
                case 0 -> Blocks.end_stone;
                case 1 -> Blocks.dirt;
                case 2 -> Blocks.iron_bars;
                default -> Blocks.air;
            };
        }

        @Override public boolean setBlockToAir(int x, int y, int z) {
            taken[kind(x, y, z)]++;
            gone.add(List.of(x, y, z));
            return true;
        }

        @Override public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB box) {
            List<Entity> out = new ArrayList<>();
            for (Entity e : victims) {
                double x = Entity.mcc$get$posX(e), y = Entity.mcc$get$posY(e), z = Entity.mcc$get$posZ(e);
                if (x > box.minX && x < box.maxX && y > box.minY && y < box.maxY && z > box.minZ && z < box.maxZ) out.add(e);
            }
            return out;
        }

        @Override public List getEntitiesWithinAABB(Class type, AxisAlignedBB box) {
            return crystal == null ? List.of() : List.of(crystal);
        }

        @Override public GameRules getGameRules() {
            return new GameRules() {
                @Override public boolean getGameRuleBooleanValue(String name) { return griefing && name.equals("mobGriefing"); }
            };
        }

        @Override public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) { clouds++; }
        @Override public void playSound(double x, double y, double z, String name, float volume, float pitch, boolean delay) { wings++; }
    }

    public static class Victim extends EntityLiving {
        private final Land land;

        Victim(Land land) {
            super((World) null);
            this.land = land;
        }

        @Override public void addVelocity(double x, double y, double z) { land.events.add(String.format(Locale.ROOT, "push %.4f %.4f %.4f", x, y, z)); }

        @Override public boolean attackEntityFrom(DamageSource source, float amount) {
            land.events.add("bite " + amount + " " + source.damageType);
            return true;
        }
    }

    public static class Dragon extends EntityDragon {
        Land land;

        public Dragon(World world) { super(world); }
        @Override public World mcc$world() { return land != null ? land : super.mcc$world(); }

        @Override public boolean func_82195_e(DamageSource source, float damage) {
            land.events.add("hurt " + damage);
            return true;
        }

        void seed(long seed) { rand.setSeed(seed); }
    }

    private final List<String> lines = new ArrayList<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static Land land() throws ReflectiveOperationException {
        Land land = Allocated.of(Land.class);
        land.reset();
        land.events = new ArrayList<>();
        land.victims = new ArrayList<>();
        land.gone = new HashSet<>();
        land.taken = new int[4];
        land.griefing = true;
        List<EntityPlayer> players = (List) land.victims;
        Allocated.set(land, World.class, "mcc$playerView", new GameList<EntityPlayer>(() -> players, () -> 0L));
        return land;
    }

    private static Dragon dragon(Land land, long seed, double y) throws ReflectiveOperationException {
        Dragon dragon = HostedMob1710.of(Dragon.class);
        dragon.land = land;
        dragon.seed(seed);
        dragon.setPosition(5, y, 3);
        Entity.mcc$set$rotationYaw(dragon, 30);
        return dragon;
    }

    private static String at(Dragon d) {
        return String.format(Locale.ROOT, "%.4f %.4f %.4f %.4f %.4f %.4f %.4f %.4f %s | %s | %s | %s", Entity.mcc$get$posX(d), Entity.mcc$get$posY(d), Entity.mcc$get$posZ(d),
                Entity.mcc$get$rotationYaw(d), EntityDragon.mcc$get$animTime(d), d.targetX, d.targetY, d.targetZ, d.slowed, place(d.dragonPartHead), place(d.dragonPartWing2), place(d.dragonPartTail3));
    }

    private static String place(Entity part) {
        return String.format(Locale.ROOT, "%.4f %.4f %.4f", Entity.mcc$get$posX(part), Entity.mcc$get$posY(part), Entity.mcc$get$posZ(part));
    }

    private void fly(String name, Dragon dragon, int ticks, int every) {
        for (int t = 1; t <= ticks; t++) {
            Entity.mcc$set$ticksExisted(dragon, t);
            dragon.onLivingUpdate();
            if (t % every == 0) lines.add(name + " " + t + " " + at(dragon));
        }
    }

    private void done(String name, Land land) {
        lines.add(name + " events " + land.events.size() + " taken " + java.util.Arrays.toString(land.taken) + " clouds " + land.clouds + " wings " + land.wings);
        land.events.stream().limit(4).forEach(e -> lines.add(name + " event " + e));
        lines.add(name + " bites " + land.events.stream().filter(e -> e.startsWith("bite")).count());
    }

    /** The original's lines of a scene against ours: words and whole numbers as they are, places within a twentieth of a block. */
    private void same(String scene) {
        List<String> wanted = ORIGINAL.lines().filter(l -> l.startsWith(scene + " ")).toList();
        assertFalse(wanted.isEmpty());
        assertEquals(wanted.size(), lines.size(), lines::toString);
        for (int i = 0; i < wanted.size(); i++) {
            String[] a = wanted.get(i).split(" "), b = lines.get(i).split(" ");
            String said = "the original: " + wanted.get(i) + "; ours: " + lines.get(i);
            assertEquals(a.length, b.length, said);
            for (int k = 0; k < a.length; k++) {
                if (a[k].matches("-?\\d+\\.\\d{4}")) assertEquals(Double.parseDouble(a[k]), Double.parseDouble(b[k]), 0.05, said);
                else assertEquals(a[k], b[k], said);
            }
        }
    }

    @Test
    void itFliesAsTheOriginal() throws ReflectiveOperationException {
        Land land = land();
        fly("alone", dragon(land, 7, 100), 400, 50);
        done("alone", land);
        same("alone");
    }

    @Test
    void itFollowsPushesAndBitesAPlayer() throws ReflectiveOperationException {
        Land land = land();
        victim(land, 40, 84, 30);
        fly("player", dragon(land, 11, 100), 400, 50);
        done("player", land);
        same("player");
    }

    private static void victim(Land land, double x, double y, double z) {
        Victim victim = new Victim(land);
        victim.setPosition(x, y, z);
        land.victims.add(victim);
    }

    /** End stone stays and slows it; dirt and iron bars go. */
    @Test
    void itBreaksWhatItTouches() throws ReflectiveOperationException {
        Land land = land();
        land.floor = true;
        victim(land, 20, 80, 10);
        fly("floor", dragon(land, 13, 90), 200, 50);
        done("floor", land);
        same("floor");
    }

    @Test
    void theRuleAgainstGriefingKeepsTheBlocks() throws ReflectiveOperationException {
        Land land = land();
        land.floor = true;
        land.griefing = false;
        victim(land, 20, 80, 10);
        fly("kept", dragon(land, 13, 90), 200, 50);
        done("kept", land);
        same("kept");
    }

    @Test
    void aCrystalHealsItAndItsEndHurts() throws ReflectiveOperationException {
        Land land = land();
        land.crystal = new EntityEnderCrystal((World) null);
        land.crystal.setPosition(10, 100, 0);
        Dragon dragon = dragon(land, 17, 100);
        dragon.setHealth(150);
        fly("crystal", dragon, 100, 100);
        lines.add("crystal health " + dragon.getHealth());
        Entity.mcc$set$isDead(land.crystal, true);
        fly("crystal", dragon, 1, 50);
        lines.add("crystal health " + dragon.getHealth());
        done("crystal", land);
        same("crystal");
    }

    @Test
    void theClientFollowsTheServer() throws ReflectiveOperationException {
        Land land = land();
        Allocated.set(land, World.class, "isRemote", true);
        Dragon dragon = dragon(land, 19, 100);
        dragon.setPositionAndRotation2(10, 90, 5, 40, 3, 3);
        fly("client", dragon, 4, 1);
        fly("client", dragon, 100, 100);
        done("client", land);
        dragon.setHealth(0);
        dragon.onLivingUpdate();
        lines.add("client dying clouds " + land.clouds + " " + at(dragon));
        same("client");
    }

    /** Only the parts are hit; the dragon itself takes nothing. */
    @Test
    void onlyItsPartsAreHit() throws ReflectiveOperationException {
        Land land = land();
        Dragon dragon = dragon(land, 23, 100);
        assertFalse(dragon.canBeCollidedWith());
        assertFalse(dragon.attackEntityFrom(DamageSource.setExplosionSource(null), 20));
        assertEquals(List.of(), land.events);
        dragon.dragonPartHead.attackEntityFrom(DamageSource.setExplosionSource(null), 20);
        dragon.dragonPartBody.attackEntityFrom(DamageSource.setExplosionSource(null), 20);
        assertEquals(List.of("hurt 20.0", "hurt 6.0"), land.events);
    }

    /** What a mod makes with {@code new EntityDragon(world)} is saved and comes back as the same class; a class nothing registered is still not saved. */
    @org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.HostTypesForTests.class)
    @Test
    @SuppressWarnings("unchecked")
    void aPlainDragonIsSavedAndComesBack() throws ReflectiveOperationException {
        ((MappedRegistry<EntityType<?>>) (MappedRegistry<?>) BuiltInRegistries.ENTITY_TYPE).unfreeze();
        LegacyHosts.registerFallbacks();
        var given = new java.util.HashMap<>(net.neoforged.neoforge.common.CommonHooks.getAttributesView());
        var any = net.minecraft.world.entity.monster.Monster.createMonsterAttributes().add(net.minecraft.world.entity.ai.attributes.Attributes.SPAWN_REINFORCEMENTS_CHANCE)
                .add(net.minecraft.world.entity.ai.attributes.Attributes.FLYING_SPEED).build();
        for (EntityType<?> type : LegacyHosts.allTypes()) given.putIfAbsent((EntityType<? extends net.minecraft.world.entity.LivingEntity>) type, any);
        var field = net.neoforged.neoforge.common.CommonHooks.class.getDeclaredField("FORGE_ATTRIBUTES");
        field.setAccessible(true);
        var attributes = (Map<Object, Object>) field.get(null);
        var before = Map.copyOf(attributes);
        attributes.putAll(given);
        try {
            comesBack();
        } finally {
            attributes.keySet().retainAll(before.keySet());
        }
    }

    private static void comesBack() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var plain = (net.minecraft.world.entity.Entity) LegacyHosts.adopt(new EntityDragon((World) null), World.mcc$wrap(level));
        var tag = new CompoundTag();
        assertTrue(plain.saveAsPassenger(tag), "it is saved");
        assertEquals("legacyconnector:legacy_ender_dragon", tag.getString("id"));
        assertSame(EntityDragon.class, LegacyHosts.info(EntityType.by(tag).orElseThrow()).legacyClass());
        var back = (LegacyHost) EntityType.by(tag).orElseThrow().create(level);
        assertSame(EntityDragon.class, back.mcc$legacy().getClass());
        assertNull(LegacyHosts.info(EntityDragon.class), "it is no mod's mob");
        var own = (net.minecraft.world.entity.Entity) LegacyHosts.adopt(new Dragon(null), World.mcc$wrap(level));
        assertFalse(own.saveAsPassenger(new CompoundTag()), "1.7.10 did not save a class without a name");
    }
}
