package legacyconnector.v1_12_2.net.minecraft.client.particle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** {@code ParticleManager.fxLayers}: mods read the living particles from it by reflection and take out those they draw themselves. */
class ParticleLayers1122Test {
    private static final class Spark extends Particle {
        int layer, ticks;
        boolean writesNoDepth;

        Spark() {
            super(null, 0, 0, 0);
        }

        @Override public int getFXLayer() { return layer; }
        @Override public boolean shouldDisableDepth() { return writesNoDepth; }
        @Override public void onUpdate() { ticks++; }
    }

    private static Spark spark(int layer, boolean writesNoDepth) throws Exception {
        Spark s = Allocated.of(Spark.class);
        s.layer = layer;
        s.writesNoDepth = writesNoDepth;
        return s;
    }

    @SuppressWarnings("unchecked")
    private static ArrayDeque<Particle>[][] read(ParticleManager manager) throws Exception {
        var field = ParticleManager.class.getDeclaredField("fxLayers");
        field.setAccessible(true);
        return (ArrayDeque<Particle>[][]) field.get(manager);
    }

    @Test
    void theQueuesHoldTheLivingParticles() throws Exception {
        var manager = new ParticleManager();
        Spark plain = spark(0, false), glow = spark(0, true), lit = spark(3, false);
        for (Spark s : new Spark[] {lit, plain, glow}) manager.addEffect(s);
        assertTrue(manager.mcc$particles().isEmpty(), "they wait for the next update");
        manager.updateEffects();
        var layers = read(manager);
        assertEquals(List.of(plain), List.copyOf(layers[0][1]));
        assertEquals(List.of(glow), List.copyOf(layers[0][0]));
        assertEquals(List.of(lit), List.copyOf(layers[3][1]));
        assertEquals(List.of(glow, plain, lit), manager.mcc$particles(), "drawn layer by layer, those that write no depth first");
        assertEquals("3", manager.getStatistics());
        assertSame(layers[0][1], read(manager)[0][1]);
    }

    /** A mod that draws a kind of particle in one go takes them out of the queue. */
    @Test
    void aParticleTakenOutIsNotTickedOrDrawn() throws Exception {
        var manager = new ParticleManager();
        Spark own = spark(1, false), other = spark(1, false);
        manager.addEffect(own);
        manager.addEffect(other);
        manager.updateEffects();
        assertTrue(read(manager)[1][1].remove(own));
        manager.updateEffects();
        assertEquals(0, own.ticks);
        assertEquals(1, other.ticks);
        assertFalse(manager.mcc$holds(own));
        assertEquals(List.of(other), manager.mcc$particles());
        manager.clearEffects(null);
        assertTrue(read(manager)[1][1].isEmpty());
    }
}
