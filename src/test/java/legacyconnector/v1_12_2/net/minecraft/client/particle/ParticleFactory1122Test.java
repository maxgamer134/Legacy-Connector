package legacyconnector.v1_12_2.net.minecraft.client.particle;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2 asks the factory registered for a particle id and adds what it answers. */
class ParticleFactory1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    @Test
    void theRegisteredFactoryMakesTheParticleThatIsAdded() throws Exception {
        try (RunningGame game = new RunningGame()) {
            Particle made = Allocated.of(Particle.class);
            List<Object> asked = new ArrayList<>();
            ParticleManager manager = new ParticleManager();
            manager.registerParticle(26, (id, world, x, y, z, dx, dy, dz, extra) -> {
                asked.add(id);
                asked.add(x);
                asked.add(y);
                asked.add(z);
                asked.add(dx);
                asked.add(dy);
                asked.add(dz);
                asked.add(extra);
                return made;
            });
            assertSame(made, manager.spawnEffectParticle(26, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7, 8));
            assertTrue(manager.mcc$holds(made));
            assertEquals(List.of(26, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0), asked.subList(0, 7));
            assertArrayEquals(new int[] {7, 8}, (int[]) asked.get(7));
        }
    }
}
