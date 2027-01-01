package legacyconnector.v1_12_2.net.minecraft.entity.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.ScorePlayerTeam;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.Team;
import legacyconnector.v1_12_2.net.minecraft.server.management.PlayerInteractionManager;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityCommandBlock;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BaseCommandBlock;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.material.Fluid;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyFakePlayers;

/** Answers of 1.12.2's EntityPlayer and EntityPlayerMP. */
class PlayerAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        hosts = new org.kylebeep.legacyconnector.EmptiedForTest().and(org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.class, "FALLBACK");
    }

    /** The types of hosts another test made: they have no attributes, which the game asks for at an event. */
    private static org.kylebeep.legacyconnector.EmptiedForTest hosts;

    @org.junit.jupiter.api.AfterAll
    static void theHostsAgain() {
        hosts.close();
    }

    private static AServerPlayer modern() throws ReflectiveOperationException {
        return AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
    }

    /** A server player whose way of moving is set by the test, and which notes what it is given. */
    private static final class Walker extends ServerPlayer implements org.kylebeep.legacyconnector.core.perf.LegacySlot,
            org.kylebeep.legacyconnector.mixin.ServerPlayerDimensionChangeAccess {
        private Object view;
        boolean eyes, water, ladder, ground, sprinting, gliding;
        Map<ResourceLocation, Integer> stats;
        float exhaustion;

        private Walker() {
            super(null, null, null, null);
        }

        static Walker of() throws ReflectiveOperationException {
            var walker = Allocated.of(Walker.class);
            Player from = AServerPlayer.source(BlocksLevel.of(Map.of()));
            for (Class<?> c = Player.class; c != null && c != Object.class; c = c.getSuperclass()) {
                for (var f : c.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) Allocated.copy(from, walker, f);
            }
            var game = Allocated.of(net.minecraft.server.level.ServerPlayerGameMode.class);
            Allocated.set(game, net.minecraft.server.level.ServerPlayerGameMode.class, "gameModeForPlayer", GameType.SURVIVAL);
            Allocated.set(walker, ServerPlayer.class, "gameMode", game);
            walker.stats = new HashMap<>();
            return walker;
        }

        @Override
        public boolean isEyeInFluid(TagKey<Fluid> fluid) {
            return eyes && fluid == FluidTags.WATER;
        }

        @Override
        public boolean isInWater() {
            return water;
        }

        @Override
        public boolean onClimbable() {
            return ladder;
        }

        @Override
        public boolean onGround() {
            return ground;
        }

        @Override
        public boolean isSprinting() {
            return sprinting;
        }

        @Override
        public boolean isCrouching() {
            return false;
        }

        @Override
        public boolean isFallFlying() {
            return gliding;
        }

        @Override
        public void awardStat(ResourceLocation stat, int amount) {
            stats.merge(stat, amount, Integer::sum);
        }

        @Override
        public void causeFoodExhaustion(float amount) {
            exhaustion += amount;
        }

        @Override
        public void legacyconnector$setChangingDimension(boolean changing) {
            try {
                Allocated.set(this, ServerPlayer.class, "isChangingDimension", changing);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    /** A client player that notes which screens it is asked to open, with the jump timer the mixin gives. */
    private static final class Screens extends LocalPlayer implements org.kylebeep.legacyconnector.mixin.PlayerJumpTriggerAccess {
        List<Object> opened;
        int jumpTicks;

        private Screens() {
            super(null, null, null, null, null, false, false);
        }

        @Override
        public void openCommandBlock(CommandBlockEntity block) {
            opened.add(block);
        }

        @Override
        public void openMinecartCommandBlock(BaseCommandBlock logic) {
            opened.add(logic);
        }

        @Override
        public int legacyconnector$jumpTriggerTime() {
            return jumpTicks;
        }

        @Override
        public void legacyconnector$setJumpTriggerTime(int ticks) {
            jumpTicks = ticks;
        }
    }

    private static EntityPlayerSP client(Screens screens) throws ReflectiveOperationException {
        var legacy = Allocated.of(EntityPlayerSP.class);
        Allocated.set(legacy, Entity.class, "mcc$entity", screens);
        return legacy;
    }

    private static Screens screens() throws ReflectiveOperationException {
        var screens = Allocated.of(Screens.class);
        screens.opened = new ArrayList<>();
        return screens;
    }

    /** Forge keeps the components in the player's prefix and suffix lists. */
    @Test
    void prefixesAndSuffixesAreThePlayers() throws Exception {
        var modern = modern();
        var player = new EntityPlayerMP(modern);
        player.addPrefix(new TextComponentString("[A] "));
        player.addSuffix(new TextComponentString(" (B)"));
        assertEquals(List.of("[A] "), modern.getPrefixes().stream().map(MutableComponent::getString).toList());
        assertEquals(List.of(" (B)"), modern.getSuffixes().stream().map(MutableComponent::getString).toList());
    }

    private static NBTTagCompound parrot(String name) {
        var tag = new NBTTagCompound();
        tag.setString("id", "minecraft:parrot");
        tag.setString("name", name);
        return tag;
    }

    /** 1.12.2: only on the ground, not riding or in water; the left shoulder first, then the right, then no. */
    @Test
    void aParrotTakesAFreeShoulder() throws Exception {
        var modern = modern();
        var player = new EntityPlayerMP(modern);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "onGround", false);
        assertFalse(player.addShoulderEntity(parrot("air")));
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "onGround", true);
        assertTrue(player.addShoulderEntity(parrot("first")));
        assertTrue(player.addShoulderEntity(parrot("second")));
        assertFalse(player.addShoulderEntity(parrot("third")));
        assertEquals("first", modern.getShoulderEntityLeft().getString("name"));
        assertEquals("second", modern.getShoulderEntityRight().getString("name"));
    }

    private static CommandBlockEntity commandBlock(BaseCommandBlock logic) throws ReflectiveOperationException {
        var block = Allocated.of(CommandBlockEntity.class);
        Allocated.set(block, CommandBlockEntity.class, "commandBlock", logic);
        return block;
    }

    /** A game command logic made without its constructor. */
    private static BaseCommandBlock cartLogic() throws ReflectiveOperationException {
        return (BaseCommandBlock) Allocated.of(Class.forName("net.minecraft.world.entity.vehicle.MinecartCommandBlock$MinecartCommandBase"));
    }

    /** 1.12.2's client player opens the command block's screen for the block it is given. */
    @Test
    void aCommandBlockOpensItsScreen() throws Exception {
        var screens = screens();
        var block = commandBlock(cartLogic());
        client(screens).displayGuiCommandBlock(new TileEntityCommandBlock(block));
        assertEquals(1, screens.opened.size());
        assertSame(block, screens.opened.get(0));
    }

    @Test
    void aCommandCartOpensItsScreen() throws Exception {
        var screens = screens();
        var logic = cartLogic();
        client(screens).displayGuiEditCommandCart(new TileEntityCommandBlock(commandBlock(logic)).getCommandBlockLogic());
        assertEquals(1, screens.opened.size());
        assertSame(logic, screens.opened.get(0));
    }

    /** 1.12.2's flyToggleTimer: the ticks left for the second jump press. */
    @Test
    void theJumpTimerIsReadAndWritten() throws Exception {
        var screens = screens();
        var player = client(screens);
        screens.jumpTicks = 7;
        assertEquals(7, EntityPlayer.mcc$get$flyToggleTimer(player));
        EntityPlayer.mcc$set$flyToggleTimer(player, 0);
        assertEquals(0, screens.jumpTicks);
    }

    /** 1.12.2: one set of command result targets for each entity, never null. */
    @Test
    void eachPlayerHasItsOwnCommandStats() throws Exception {
        var one = new EntityPlayerMP(modern());
        var two = new EntityPlayerMP(modern());
        assertNotNull(one.getCommandStats());
        assertSame(one.getCommandStats(), one.getCommandStats());
        assertNotSame(one.getCommandStats(), two.getCommandStats());
    }

    /** 1.12.2: the player has a team and it is the same team as the asked one. */
    @Test
    void aTeamIsTheOwnTeamOrNot() throws Exception {
        var board = new Scoreboard();
        var red = new ScorePlayerTeam(board, "red");
        var blue = new ScorePlayerTeam(board, "blue");
        var alone = new EntityPlayerMP(modern()) {
            @Override
            public Team getTeam() {
                return null;
            }
        };
        assertFalse(alone.isOnScoreboardTeam(red));
        var member = new EntityPlayerMP(modern()) {
            @Override
            public Team getTeam() {
                return red;
            }
        };
        assertTrue(member.isOnScoreboardTeam(red));
        assertFalse(member.isOnScoreboardTeam(blue));
    }

    /** 1.12.2's sleepTimer, which mods write by reflection to keep a player asleep or wake it sooner. */
    @Test
    void theSleepTimerIsReadAndWritten() throws Exception {
        var modern = modern();
        var player = new EntityPlayerMP(modern);
        EntityPlayer.mcc$set$sleepTimer(player, 99);
        assertEquals(99, modern.getSleepTimer());
        assertEquals(99, EntityPlayer.mcc$get$sleepTimer(player));
    }

    private interface Made {
        void check(EntityPlayerMP made, PlayerInteractionManager manager, ServerPlayer fake) throws Exception;
    }

    /** A player built with 1.12.2's four argument constructor, the modern player it gets made beforehand. */
    private static void constructed(Made then) throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var profile = new GameProfile(new UUID(7, 8), "Builder");
        var fake = Allocated.of(LegacyFakePlayers.Own.class);
        Allocated.set(fake, net.minecraft.world.entity.Entity.class, "level", level);
        Allocated.set(fake, net.minecraft.world.entity.Entity.class, "passengers", com.google.common.collect.ImmutableList.of());
        Allocated.set(fake, net.minecraft.world.entity.LivingEntity.class, "attributes",
                new net.minecraft.world.entity.ai.attributes.AttributeMap(Player.createAttributes().build()));
        Allocated.set(fake, Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(fake));
        Allocated.set(fake, Player.class, "foodData", new net.minecraft.world.food.FoodData());
        Allocated.set(fake, ServerPlayer.class, "server", level.getServer());
        var making = LegacyFakePlayers.class.getDeclaredField("making");
        making.setAccessible(true);
        Object before = making.get(null);
        java.util.function.BiFunction<net.minecraft.server.level.ServerLevel, GameProfile, net.neoforged.neoforge.common.util.FakePlayer> own = (l, p) -> fake;
        making.set(null, own);
        try {
            var world = (WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
            var manager = new PlayerInteractionManager(world);
            then.check(new EntityPlayerMP(null, world, profile, manager), manager, fake);
        } finally {
            making.set(null, before);
        }
    }

    /** 1.12.2's constructor makes the manager and the player know each other. */
    @Test
    void aConstructedServerPlayerHasItsManager() throws Exception {
        constructed((made, manager, fake) -> {
            assertSame(made, manager.player);
            assertSame(manager, EntityPlayerMP.mcc$get$interactionManager(made));
            assertSame(fake, made.mcc$serverPlayer());
        });
    }

    /** 1.12.2's constructor ends by giving the player a step height of a whole block. */
    @Test
    void aConstructedServerPlayerStepsAWholeBlock() throws Exception {
        constructed((made, manager, fake) -> assertEquals(1.0F, Entity.mcc$get$stepHeight(made)));
    }

    private static Walker step(java.util.function.Consumer<Walker> how, double x, double y, double z) throws ReflectiveOperationException {
        var walker = Walker.of();
        how.accept(walker);
        new EntityPlayerMP(walker).addMovementStat(x, y, z);
        return walker;
    }

    /**
     * 1.12.2 (distances in centimetres): under water by all three axes, swimming by the two level ones, gliding by all three,
     * walking and flying by the level ones; 0.01 exhaustion a metre in water, 0.1 sprinting, none walking.
     */
    @Test
    void theDistanceMovedIsCounted() throws Exception {
        var dive = step(w -> w.eyes = w.water = true, 0.3D, 0.4D, 0.0D);
        assertEquals(Map.of(Stats.WALK_UNDER_WATER_ONE_CM, 50), dive.stats);
        assertEquals(0.01F * 50 * 0.01F, dive.exhaustion, 1.0E-7F);
        var swim = step(w -> w.water = true, 0.3D, 0.4D, 0.0D);
        assertEquals(Map.of(Stats.SWIM_ONE_CM, 30), swim.stats);
        assertEquals(0.01F * 30 * 0.01F, swim.exhaustion, 1.0E-7F);
        assertEquals(Map.of(Stats.AVIATE_ONE_CM, 50), step(w -> w.gliding = true, 0.3D, 0.4D, 0.0D).stats);
        assertEquals(Map.of(Stats.CLIMB_ONE_CM, 40), step(w -> w.ladder = true, 0.3D, 0.4D, 0.0D).stats);
        var walk = step(w -> w.ground = true, 0.3D, 0.4D, 0.0D);
        assertEquals(Map.of(Stats.WALK_ONE_CM, 30), walk.stats);
        assertEquals(0.0F, walk.exhaustion);
        var run = step(w -> w.ground = w.sprinting = true, 0.3D, 0.4D, 0.0D);
        assertEquals(Map.of(Stats.SPRINT_ONE_CM, 30), run.stats);
        assertEquals(0.1F * 30 * 0.01F, run.exhaustion, 1.0E-7F);
        assertEquals(Map.of(Stats.FLY_ONE_CM, 30), step(w -> {}, 0.3D, 0.4D, 0.0D).stats);
        assertEquals(Map.of(), step(w -> {}, 0.2D, 0.0D, 0.0D).stats);
    }

    /** 1.12.2 makes the player listen to the container that is open, not to its own inventory alone. */
    @Test
    void theOpenContainerTellsThePlayer() throws Exception {
        var modern = modern();
        List<AbstractContainerMenu> told = new ArrayList<>();
        ContainerListener listener = (ContainerListener) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ContainerListener.class}, (p, m, a) -> {
            if (m.getName().equals("slotChanged")) told.add((AbstractContainerMenu) a[0]);
            return m.getName().equals("equals") ? p == a[0] : m.getName().equals("hashCode") ? 1 : null;
        });
        ContainerSynchronizer sync = (ContainerSynchronizer) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ContainerSynchronizer.class},
                (p, m, a) -> null);
        Allocated.set(modern, ServerPlayer.class, "containerListener", listener);
        Allocated.set(modern, ServerPlayer.class, "containerSynchronizer", sync);
        modern.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
        var chest = ChestMenu.threeRows(5, modern.getInventory());
        modern.containerMenu = chest;
        new EntityPlayerMP(modern).addSelfToInternalCraftingInventory();
        assertTrue(told.contains(chest), "the open container");
    }

    /** 1.12.2 sets the elytra flag, and for ending the flight sets and clears it. */
    @Test
    void elytraFlightStartsAndEnds() throws Exception {
        var modern = modern();
        var player = new EntityPlayerMP(modern);
        player.clearElytraFlying();
        assertFalse(modern.isFallFlying());
        player.setElytraFlying();
        assertTrue(modern.isFallFlying());
        player.setElytraFlying();
        assertTrue(modern.isFallFlying());
        player.clearElytraFlying();
        assertFalse(modern.isFallFlying());
    }

    /** 1.12.2's flag of a player who is changing dimension. */
    @Test
    void theDimensionChangeFlagIsKeptAndCleared() throws Exception {
        var modern = Walker.of();
        var player = new EntityPlayerMP(modern);
        assertFalse(player.isInvulnerableDimensionChange());
        EntityPlayerMP.mcc$set$invulnerableDimensionChange(player, true);
        assertTrue(EntityPlayerMP.mcc$get$invulnerableDimensionChange(player));
        assertTrue(player.isInvulnerableDimensionChange());
        player.clearInvulnerableDimensionChange();
        assertFalse(player.isInvulnerableDimensionChange());
        assertFalse(EntityPlayerMP.mcc$get$invulnerableDimensionChange(player));
    }

    /** 1.12.2: the clock time in milliseconds of the player's last action. The layer keeps it on the game's timer. */
    @Test
    void theLastActiveTimeIsTheOneKept() throws Exception {
        var player = new EntityPlayerMP(modern());
        EntityPlayerMP.mcc$set$playerLastActiveTime(player, 1_000_000_000L);
        assertTrue(Math.abs(player.getLastActiveTime() - 1_000_000_000L) <= 100L);
    }
}
