package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemDye;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.BonemealEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.core.perf.LegacySlot;
import org.kylebeep.legacyconnector.mixin.MobInteractInvoker1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityEvents1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** What mods call on the game's own creatures and players themselves, and what the events of such a call say. */
class CalledByMods1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
    }

    private boolean refused;
    private final IEventBus bridge = BusBuilder.builder().build();
    private final Consumer<net.neoforged.neoforge.event.entity.player.BonemealEvent> bonemeal = bridge::post;
    private final Consumer<PlayerEvent.BreakSpeed> speed = e -> e.setCanceled(refused);
    private final Heard heard = new Heard();
    private boolean wasShutDown;

    private static java.lang.reflect.Field shutdown() throws ReflectiveOperationException {
        var f = NeoForge.EVENT_BUS.getClass().getDeclaredField("shutdown");
        f.setAccessible(true);
        return f;
    }

    @BeforeEach
    void listen() throws ReflectiveOperationException {
        wasShutDown = shutdown().getBoolean(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.BonemealEvent.class, bonemeal);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.BreakSpeed.class, speed);
        MinecraftForge.EVENT_BUS.register(heard);
    }

    @AfterEach
    void stop() throws ReflectiveOperationException {
        MinecraftForge.EVENT_BUS.unregister(heard);
        NeoForge.EVENT_BUS.unregister(bonemeal);
        NeoForge.EVENT_BUS.unregister(speed);
        shutdown().setBoolean(NeoForge.EVENT_BUS, wasShutDown);
    }

    /** A mod's listeners. */
    public static final class Heard {
        final List<Entity> knockers = new ArrayList<>();
        final List<ItemStack> stacks = new ArrayList<>();
        final List<EnumHand> hands = new ArrayList<>();
        boolean allows;

        @SubscribeEvent
        public void knocked(LivingKnockBackEvent event) {
            knockers.add(event.getAttacker());
        }

        @SubscribeEvent
        public void fed(BonemealEvent event) {
            stacks.add(event.getStack());
            hands.add(event.getHand());
            if (allows) event.setResult(Event.Result.ALLOW);
            else event.setCanceled(true);
        }
    }

    private static final class View extends EntityLiving {
        View(LivingEntity modern) {
            super(modern);
        }

        boolean click(EntityPlayer player, EnumHand hand) {
            return processInteract(player, hand);
        }
    }

    private static final class Clicked extends Pig implements MobInteractInvoker1122 {
        final List<InteractionHand> clicks = new ArrayList<>();
        InteractionResult answer = InteractionResult.SUCCESS;

        Clicked(Level level) {
            super(EntityType.PIG, level);
        }

        @Override
        public InteractionResult legacyconnector$mobInteract(Player player, InteractionHand hand) {
            clicks.add(hand);
            return answer;
        }
    }

    /** {@code EntityWolf.processInteract} and its like: a mod calls it to feed or tame the animal. */
    @Test
    void aCreatureOfTheGameAnswersAClickTheModMakes() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var pig = new Clicked(level);
        var view = new View(pig);
        EntityBridge1122.bind(view, pig);
        var player = (EntityPlayer) EntityBridge1122.wrap(AServerPlayer.source(level));
        assertTrue(view.click(player, EnumHand.OFF_HAND));
        assertEquals(List.of(InteractionHand.OFF_HAND), pig.clicks);
        pig.answer = InteractionResult.PASS;
        assertFalse(view.click(player, EnumHand.MAIN_HAND));
        assertEquals(2, pig.clicks.size());
    }

    private static final class Struck extends Pig {
        IEventBus game;

        Struck(Level level) {
            super(EntityType.PIG, level);
        }

        @Override
        public void knockback(double strength, double x, double z) {
            game.post(new net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent(this, (float) strength, x, z));
        }
    }

    /** {@code EntityLivingBase.knockBack(source, ...)} told the event its source; the last attacker is another matter. */
    @Test
    void theKnockBackEventNamesWhoTheModGave() throws Exception {
        var combat = EntityEvents1122.class.getDeclaredMethod("registerCombat", IEventBus.class);
        combat.setAccessible(true);
        combat.invoke(null, bridge);
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var struck = new Struck(level);
        struck.game = bridge;
        var target = new View(struck);
        EntityBridge1122.bind(target, struck);
        var other = new Pig(EntityType.PIG, level);
        var source = new View(other);
        EntityBridge1122.bind(source, other);
        target.knockBack(source, 0.5F, 1.0D, 0.0D);
        struck.knockback(0.5D, 1.0D, 0.0D);
        assertEquals(2, heard.knockers.size());
        assertSame(source, heard.knockers.get(0));
        assertEquals(null, heard.knockers.get(1), "nobody attacked it: the game's own push");
    }

    /** {@code ItemDye.applyBonemeal(stack, world, pos, player, hand)} gives the event the very stack and hand. */
    @Test
    void theBoneMealEventHoldsTheModsStackAndHand() throws Exception {
        ForgeEvents1122.register(bridge);
        var at = new net.minecraft.core.BlockPos(1, 64, 1);
        var level = BlocksLevel.of(Map.of(at, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState())).withWorldData().withServer();
        var player = (EntityPlayer) EntityBridge1122.wrap(AServerPlayer.of(level, GameType.SURVIVAL));
        var world = WorldBridge1122.wrap((Level) level);
        var stack = new ItemStack(Items.DYE, 3, 15);
        assertFalse(ItemDye.applyBonemeal(stack, world, new BlockPos(1, 64, 1), player, EnumHand.OFF_HAND));
        assertEquals(1, heard.stacks.size());
        assertSame(stack, heard.stacks.get(0));
        assertSame(EnumHand.OFF_HAND, heard.hands.get(0));
        assertEquals(3, stack.getCount());
        heard.allows = true;
        assertTrue(ItemDye.applyBonemeal(stack, world, new BlockPos(1, 64, 1), player, EnumHand.MAIN_HAND));
        assertSame(stack, heard.stacks.get(1));
        assertSame(EnumHand.MAIN_HAND, heard.hands.get(1));
        assertEquals(2, stack.getCount(), "the allowed one is used up");
        assertEquals(null, ItemDye.mcc$given(net.minecraft.world.item.ItemStack.EMPTY), "nothing is left behind");
    }

    /** Forge's {@code getDigSpeed} (1.12.2) and {@code getBreakSpeed} (1.7.10) answer 0 for a refused event, not the -1 it is refused with. */
    @Test
    void aRefusedBreakSpeedIsNought() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var modern = AServerPlayer.source(level);
        var player = (EntityPlayer) EntityBridge1122.wrap(modern);
        assertTrue(player.getDigSpeed(Blocks.STONE.getDefaultState(), new BlockPos(1, 2, 3)) > 0.0F);
        refused = true;
        assertEquals(0.0F, player.getDigSpeed(Blocks.STONE.getDefaultState(), new BlockPos(1, 2, 3)));
        assertEquals(0.0F, player.getDigSpeed(Blocks.STONE.getDefaultState()));
        var older = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(AServerPlayer.source(level));
        assertEquals(0.0F, older.getBreakSpeed(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, false, 0, 1, 2, 3));
        refused = false;
        assertTrue(older.getBreakSpeed(legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, false, 0, 1, 2, 3) > 0.0F);
    }

    /** Somebody with a creature on the shoulder, whom a hit hurts or not. */
    private static final class Perch extends Player implements LegacySlot {
        private Object view;
        boolean hurts;

        Perch(Level level) {
            super(level, net.minecraft.core.BlockPos.ZERO, 0.0F, new GameProfile(new UUID(7, 8), "Perch"));
        }

        @Override
        public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
            return hurts;
        }

        void carry() {
            var bird = new CompoundTag();
            bird.putString("id", "legacytest:no_such_bird"); // it goes when let down: there is none to put into the level
            setShoulderEntityLeft(bird);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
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

    /** {@code EntityPlayer.attackEntityFrom} let the shoulder's creatures down with every hit that hurt. */
    @Test
    void aHitLetsTheShoulderDownAtOnce() throws Exception {
        var modern = new Perch(BlocksLevel.of(Map.of()).withWorldData().withDamage());
        modern.carry();
        var player = (EntityPlayer) EntityBridge1122.wrap(modern);
        assertNotNull(player);
        assertFalse(player.attackEntityFrom(DamageSource.GENERIC, 1.0F));
        assertFalse(modern.getShoulderEntityLeft().isEmpty(), "a hit that did nothing");
        modern.hurts = true;
        assertTrue(player.attackEntityFrom(DamageSource.GENERIC, 1.0F));
        assertTrue(modern.getShoulderEntityLeft().isEmpty());
    }
}
