package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.multiplayer.WorldClient;
import legacyconnector.v1_12_2.net.minecraft.client.particle.Particle;
import legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketParticles;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.core.LegacyEnums;
import org.kylebeep.legacyconnector.v1_12_2.bridge.AddedParticle1122;

/** A particle kind a 1.12.2 mod adds reaches the factory the mod registered for it, from the world and from the server. */
class AddedParticles1122Test {
    private static EnumParticleTypes added;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
        // built, not added, for the other tests' sake
        added = LegacyEnums.make(EnumParticleTypes.class, "LCTEST_SMOKE", EnumParticleTypes.values().length,
                new Class<?>[] {String.class, int.class, boolean.class}, new Object[] {"lctestSmoke", 61, true});
    }

    /** A client's level that notes the particles it is given. */
    static final class Seen extends ClientLevel {
        List<ParticleOptions> kinds;
        List<double[]> numbers;
        List<Boolean> forced;

        private Seen() {
            super(null, null, null, null, 0, 0, null, null, false, 0L);
        }

        static Seen of() throws ReflectiveOperationException {
            Seen level = Allocated.of(Seen.class);
            level.kinds = new ArrayList<>();
            level.numbers = new ArrayList<>();
            level.forced = new ArrayList<>();
            Allocated.set(level, Level.class, "isClientSide", true);
            return level;
        }

        @Override
        public void addParticle(ParticleOptions particle, boolean force, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
            kinds.add(particle);
            forced.add(force);
            numbers.add(new double[] {x, y, z, xSpeed, ySpeed, zSpeed});
        }
    }

    @Test
    void onlyAnAddedKindIsTheLayersOwn() {
        int modern = 0;
        for (EnumParticleTypes type : EnumParticleTypes.values()) {
            assertFalse(type.mcc$added(), type.name());
            ParticleOptions options = type.mcc$modern(0.0D, 0.0D, 0.0D);
            assertFalse(options instanceof AddedParticle1122, type.name());
            if (options != null) modern++;
        }
        assertEquals(EnumParticleTypes.values().length - 2, modern); // footstep and take have no modern particle
        assertTrue(added.mcc$added());
        assertEquals(new AddedParticle1122(61, List.of(4, 5)), added.mcc$modern(1.0D, 2.0D, 3.0D, 4, 5));
        assertEquals(new AddedParticle1122(61, List.of()), added.mcc$modern(1.0D, 2.0D, 3.0D, (int[]) null));
    }

    @Test
    void theClientsWorldPassesItOnWithItsSpeed() throws Exception {
        Seen level = Seen.of();
        new WorldClient(level).spawnParticle(added, 1.0D, 2.0D, 3.0D, 0.1D, 0.2D, 0.3D, 7);
        assertEquals(List.of(new AddedParticle1122(61, List.of(7))), level.kinds);
        assertEquals(List.of(true), level.forced); // the kind ignores the range
        assertArrayEquals(new double[] {1.0D, 2.0D, 3.0D, 0.1D, 0.2D, 0.3D}, level.numbers.get(0));
    }

    /** 1.12.2's WorldClient had no particle method of its own: a red dust's colour is no speed there either. */
    @Test
    void aColourIsNoSpeedInTheClientsWorld() throws Exception {
        Seen level = Seen.of();
        new WorldClient(level).spawnParticle(EnumParticleTypes.REDSTONE, 1.0D, 2.0D, 3.0D, 0.5D, 0.25D, 1.0D);
        var dust = assertInstanceOf(DustParticleOptions.class, level.kinds.get(0));
        assertEquals(0.25F, dust.getColor().y());
        assertArrayEquals(new double[] {1.0D, 2.0D, 3.0D, 0.0D, 0.0D, 0.0D}, level.numbers.get(0));
    }

    @Test
    void theServersPacketCarriesIt() {
        var packet = assertInstanceOf(ClientboundLevelParticlesPacket.class,
                new SPacketParticles(added, true, 1.0F, 2.0F, 3.0F, 0.5F, 0.5F, 0.5F, 0.1F, 9, 8).mcc$modern());
        assertEquals(new AddedParticle1122(61, List.of(8)), packet.getParticle());
        assertEquals(9, packet.getCount());
        assertTrue(packet.isOverrideLimiter());
    }

    @Test
    void itIsWrittenAndReadUnchanged() {
        AddedParticle1122 sent = new AddedParticle1122(61, List.of(-3, 0, 70000));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        AddedParticle1122.STREAM_CODEC.encode(buffer, sent);
        assertEquals(sent, AddedParticle1122.STREAM_CODEC.decode(buffer));
        assertEquals(0, buffer.readableBytes());
        var saved = AddedParticle1122.CODEC.codec().encodeStart(JsonOps.INSTANCE, sent).getOrThrow();
        assertEquals(sent, AddedParticle1122.CODEC.codec().parse(JsonOps.INSTANCE, saved).getOrThrow());
        assertSame(AddedParticle1122.TYPE, sent.getType());
    }

    @Test
    void theFactoryTheModRegisteredMakesIt() throws Exception {
        try (RunningGame game = new RunningGame()) {
            Particle made = Allocated.of(Particle.class);
            List<Object> asked = new ArrayList<>();
            ParticleManager manager = new ParticleManager();
            manager.registerParticle(61, (id, world, x, y, z, dx, dy, dz, extra) -> {
                asked.addAll(List.of(id, x, y, z, dx, dy, dz, extra[0]));
                return made;
            });
            LegacyParticles1122.spawnAdded(manager, new AddedParticle1122(61, List.of(8)), 1.0D, 2.0D, 3.0D, 0.1D, 0.2D, 0.3D);
            assertEquals(List.of(61, 1.0D, 2.0D, 3.0D, 0.1D, 0.2D, 0.3D, 8), asked);
            assertTrue(manager.mcc$holds(made));
        }
    }

    /** An emitter around a mob (1.12.2: ParticleEmitter spawned its kind in the world). */
    @Test
    void anEmitterThrowsItToo() throws Exception {
        var emitted = ParticleManager.class.getDeclaredMethod("mcc$emitted", EnumParticleTypes.class);
        emitted.setAccessible(true);
        assertEquals(new AddedParticle1122(61, List.of()), emitted.invoke(null, added));
        assertNotNull(emitted.invoke(null, EnumParticleTypes.CRIT));
    }
}
