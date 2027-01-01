package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Old mods start and queue sounds while the sound engine goes through its lists. */
class SoundWalksTest {
    private final Map<SoundInstance, Integer> queue = new HashMap<>();
    private RunningGame game;

    @BeforeEach
    void engine() throws ReflectiveOperationException {
        GameForTests.boot();
        game = new RunningGame();
        var engine = Allocated.of(SoundEngine.class);
        Allocated.set(engine, SoundEngine.class, "queuedSounds", queue);
        var manager = Allocated.of(SoundManager.class);
        Allocated.set(manager, SoundManager.class, "soundEngine", engine);
        Allocated.set(game.minecraft, Minecraft.class, "soundManager", manager);
        Allocated.set(game.minecraft, Minecraft.class, "gameThread", Thread.currentThread());
    }

    @AfterEach
    void end() throws ReflectiveOperationException {
        game.close();
    }

    /** The engine's walk through its queue at {@code tick} (the end of SoundEngine.tickNonPaused), with what hears each start. */
    private int walk(int tick, Consumer<SoundInstance> start) {
        int started = 0;
        var all = SoundWalks.waiting(queue.entrySet());
        while (all.hasNext()) {
            var one = all.next();
            if (tick >= one.getValue()) {
                started++;
                start.accept(one.getKey());
                all.remove();
            }
        }
        return started;
    }

    private static legacyconnector.v1_7_10.net.minecraft.client.audio.ISound old(String name) {
        return new legacyconnector.v1_7_10.net.minecraft.client.audio.PositionedSoundRecord(
                new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(name), 1.0F, 1.0F, 1.0F, 2.0F, 3.0F);
    }

    private static legacyconnector.v1_12_2.net.minecraft.client.audio.ISound newer(String name) {
        return new legacyconnector.v1_12_2.net.minecraft.client.audio.PositionedSoundRecord(
                new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", name), legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.BLOCKS,
                1.0F, 1.0F, false, 0, legacyconnector.v1_12_2.net.minecraft.client.audio.ISound.AttenuationType.LINEAR, 1, 2, 3);
    }

    @Test
    void aSoundQueuedAgainWhileItStartsIsGoneAfterwards1710() {
        var handler = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE;
        var sound = old("random.click");
        handler.playDelayedSound(sound, 3);
        assertEquals(1, queue.size());
        assertEquals(1, walk(3, s -> handler.playDelayedSound(sound, 3)));
        assertEquals(0, queue.size());
    }

    @Test
    void aSoundQueuedAgainWhileItStartsIsGoneAfterwards1122() {
        var sound = newer("ui.button.click");
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.play(sound, 3);
        assertEquals(1, queue.size());
        assertEquals(1, walk(3, s -> org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.play(sound, 3)));
        assertEquals(0, queue.size());
    }

    /** SoundManager.delayedSounds is the old queue itself: a put for the starting sound changes its tick only. */
    @Test
    void theViewOfTheQueueKeepsTheStartingSound() {
        var made = new HashMap<String, SoundInstance>();
        var view = new DelayedSounds<String>(() -> made, name -> {
            var one = instance(name);
            made.put(name, one);
            return one;
        });
        view.put("a", 3);
        assertEquals(1, walk(3, s -> view.put("a", 6)));
        assertEquals(0, queue.size());
    }

    private static SoundInstance instance(String name) {
        return new net.minecraft.client.resources.sounds.SimpleSoundInstance(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", name),
                net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F, net.minecraft.util.RandomSource.create(1L), false, 0,
                SoundInstance.Attenuation.LINEAR, 1, 2, 3, false);
    }

    @Test
    void anotherSoundQueuedMeanwhileWaits() {
        var handler = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE;
        var first = old("random.click");
        var second = old("random.pop");
        handler.playDelayedSound(first, 3);
        assertEquals(1, walk(3, s -> handler.playDelayedSound(second, 9)));
        assertEquals(List.of(9), List.copyOf(queue.values()));
        assertEquals(0, walk(8, s -> {}));
        assertEquals(1, walk(9, s -> {}));
        assertEquals(0, queue.size());
    }

    @Test
    void aWaitingSoundQueuedOnceMoreWaitsOnce() {
        var handler = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE;
        var sound = old("random.click");
        handler.playDelayedSound(sound, 3);
        handler.playDelayedSound(sound, 5);
        assertEquals(List.of(5), List.copyOf(queue.values()));
        var later = newer("ui.button.click");
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.play(later, 4);
        org.kylebeep.legacyconnector.v1_12_2.client.LegacySounds1122.play(later, 7);
        assertEquals(java.util.Set.of(5, 7), java.util.Set.copyOf(queue.values()));
        assertEquals(2, queue.size());
    }

    @Test
    void aWaitingSoundTakenOutMeanwhileDoesNotStart() {
        SoundInstance a = instance("a"), b = instance("b");
        queue.put(a, 1);
        queue.put(b, 1);
        assertEquals(1, walk(1, s -> queue.remove(s == a ? b : a)));
        assertEquals(0, queue.size());
    }

    @Test
    void aSoundStartedByATickingOneTicksNextTime() {
        var ticking = new ArrayList<>(List.of("a", "b"));
        var heard = new ArrayList<String>();
        for (var all = SoundWalks.ticking(ticking); all.hasNext();) {
            String one = all.next();
            heard.add(one);
            if (one.equals("a")) ticking.add("c");
        }
        assertEquals(List.of("a", "b"), heard);
        assertEquals(List.of("a", "b", "c"), ticking);
    }

    @Test
    void anotherThreadsSoundIsQueuedOnTheGamesThread() throws Exception {
        var todo = new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();
        Allocated.set(game.minecraft, net.minecraft.util.thread.BlockableEventLoop.class, "pendingRunnables", todo);
        var sound = old("random.click");
        var other = new Thread(() -> legacyconnector.v1_7_10.net.minecraft.client.audio.SoundHandler.INSTANCE.playDelayedSound(sound, 3));
        other.start();
        other.join(20_000);
        assertFalse(other.isAlive());
        assertEquals(0, queue.size());
        assertEquals(1, todo.size());
        todo.poll().run();
        assertEquals(1, queue.size());
    }

    /** The places the hooks stand on: the one list walked in the engine's tick is that of the ticking sounds, the second set is the queue. */
    @Test
    void theWalksAreWhereTheHooksAre() throws Exception {
        ClassNode engine = new ClassNode();
        try (var in = SoundEngine.class.getResourceAsStream("SoundEngine.class")) {
            new ClassReader(in).accept(engine, 0);
        }
        var tick = engine.methods.stream().filter(m -> m.name.equals("tickNonPaused")).findFirst().orElseThrow();
        var lists = new ArrayList<String>();
        var sets = new ArrayList<String>();
        String field = null;
        for (AbstractInsnNode at : tick.instructions) {
            if (at instanceof FieldInsnNode f && f.owner.equals(engine.name)) field = f.name;
            if (!(at instanceof MethodInsnNode call) || !call.name.equals("iterator")) continue;
            if (call.owner.equals("java/util/List")) lists.add(field);
            if (call.owner.equals("java/util/Set")) sets.add(field);
        }
        assertEquals(List.of("tickingSounds"), lists);
        assertEquals(List.of("instanceToChannel", "queuedSounds"), sets);
        try (var in = SoundWalksTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).contains("\"SoundEngineWalksMixin\""));
        }
    }
}
