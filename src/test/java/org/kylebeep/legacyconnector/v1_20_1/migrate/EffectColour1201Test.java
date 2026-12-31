package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SyncedDataHolder;
import net.minecraft.network.syncher.SynchedEntityData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Entities1165;

/**
 * Up to 1.20.1 a living entity synced the colour of its effects as a number, 1.21.1 syncs a list of particles in its place. A mod's own number there ended
 * the game at the next tick (Galosphere: "Integer cannot be cast to List" in {@code LivingEntity.tickEffects}).
 */
class EffectColour1201Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theColourAModWritesBecomesTheParticlesOfTheGame() {
        EntityDataAccessor<Integer> colour = Entities1165.effectColorAccessor();
        EntityDataAccessor<List<ParticleOptions>> particles = new EntityDataAccessor<>(colour.id(), EntityDataSerializers.PARTICLES);
        SynchedEntityData.DataItem<?>[] items = new SynchedEntityData.DataItem<?>[colour.id() + 1];
        items[colour.id()] = new SynchedEntityData.DataItem<>(particles, List.<ParticleOptions>of());
        SynchedEntityData data = new SynchedEntityData(new SyncedDataHolder() {
            @Override
            public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
            }

            @Override
            public void onSyncedDataUpdated(List<SynchedEntityData.DataValue<?>> values) {
            }
        }, items);

        Entities1165.setColour(data, colour, 0x336699);
        assertEquals(1, data.get(particles).size());
        assertTrue(data.get(particles).get(0) instanceof ColorParticleOption);
        assertEquals(0x336699, Entities1165.getColour(data, colour));
        Entities1165.setColour(data, colour, 0, true);
        assertEquals(List.of(), data.get(particles));
        assertEquals(0, Entities1165.getColour(data, colour));
    }

    /** The stand-in key reaches every jar up to 1.20.1, so the rows that translate it stand in the table every such jar reads. */
    @Test
    void theRowsStandWhereTheKeyStands() throws Exception {
        Path tables = Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1");
        assertTrue(Files.readString(tables.resolve("mc-fields.tsv")).contains("Entities1165.effectColorAccessor"));
        List<String> calls = Files.readAllLines(tables.resolve("mc-calls.tsv"));
        String owner = "net/minecraft/network/syncher/SynchedEntityData\t", key = "(Lnet/minecraft/network/syncher/EntityDataAccessor;";
        for (String member : List.of("set\t" + key + "Ljava/lang/Object;)V\t", "set\t" + key + "Ljava/lang/Object;Z)V\t", "get\t" + key + ")Ljava/lang/Object;\t"))
            assertEquals(1, calls.stream().filter(l -> l.startsWith(owner + member) && l.contains("Entities1165")).count(), member);
    }
}
