package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers that cannot change are worked out once: they are asked for every packet, block entity and vertex. */
class AskedOnce1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void forget() {
        MigrateContext.reset();
    }

    /** Counts how often its registries are looked through. */
    private static final class Counted implements RegistryAccess {
        final AtomicInteger looks = new AtomicInteger();
        final RegistryAccess of;

        Counted(List<? extends Registry<?>> registries) {
            of = new RegistryAccess.ImmutableRegistryAccess(registries);
        }

        @Override
        public <E> Optional<Registry<E>> registry(ResourceKey<? extends Registry<? extends E>> key) {
            looks.incrementAndGet();
            return of.registry(key);
        }

        @Override
        public Stream<RegistryEntry<?>> registries() {
            looks.incrementAndGet();
            return of.registries();
        }
    }

    private static Counted aWorld() {
        return new Counted(List.of(new MappedRegistry<>(Registries.DIMENSION_TYPE, Lifecycle.stable())));
    }

    @Test
    void aWorldsRegistriesAreLookedThroughOnce() {
        var world = aWorld();
        MigrateContext.remember(world);
        int first = world.looks.get();
        assertTrue(first > 0);
        for (int i = 0; i < 5; i++) MigrateContext.remember(world);
        assertEquals(first, world.looks.get());
        assertSame(world, MigrateContext.registries());
    }

    @Test
    void anotherWorldIsLookedAtAndRemembered() {
        var world = aWorld();
        var other = aWorld();
        MigrateContext.remember(world);
        MigrateContext.remember(other);
        assertTrue(other.looks.get() > 0);
        assertSame(other, MigrateContext.registries());
        MigrateContext.remember(world);
        assertSame(world, MigrateContext.registries());
        var none = new Counted(List.of());
        MigrateContext.remember(none);
        assertSame(world, MigrateContext.registries(), "an access of nothing hides no world");
        int before = world.looks.get();
        MigrateContext.reset();
        MigrateContext.remember(world);
        assertTrue(world.looks.get() > before, "a world that was left is looked at again");
    }

    @Test
    void theGamesOwnModifiersKeepTheirIds() {
        assertSame(EntityCompat.baseAttackDamageUuid(), EntityCompat.baseAttackDamageUuid());
        assertSame(EntityCompat.baseAttackSpeedUuid(), EntityCompat.baseAttackSpeedUuid());
        assertEquals(net.minecraft.world.item.Item.BASE_ATTACK_DAMAGE_ID, HolderCompat.modifierId("cb3f55d3-645c-4f38-a497-9c13a33db5cf"));
        assertEquals(net.minecraft.world.item.Item.BASE_ATTACK_SPEED_ID, HolderCompat.modifierId("fa233e1c-4180-4865-b01b-bcce9785aca3"));
    }

    private static List<?> siblings(SimpleChannel channel) throws ReflectiveOperationException {
        var m = SimpleChannel.class.getDeclaredMethod("siblings");
        m.setAccessible(true);
        return (List<?>) m.invoke(channel);
    }

    @Test
    void theChannelsOfANameAreListedOnceUntilAnotherIsMade() throws ReflectiveOperationException {
        var name = ResourceLocation.parse("askedonce:main");
        var first = new SimpleChannel(name, () -> "1", v -> true, v -> true);
        assertEquals(List.of(first), siblings(first));
        assertSame(siblings(first), siblings(first));
        var stranger = new SimpleChannel(ResourceLocation.parse("askedonce:other"), () -> "1", v -> true, v -> true);
        assertEquals(List.of(first), siblings(first));
        var second = new SimpleChannel(name, () -> "1", v -> true, v -> true);
        assertEquals(List.of(first, second), siblings(first));
        assertEquals(List.of(first, second), siblings(second));
        assertEquals(List.of(stranger), siblings(stranger));
    }

    @Test
    void aVertexWrittenRawHasOneBuffer() throws ReflectiveOperationException {
        var m = CompatBufferBuilder.class.getDeclaredMethod("rawView");
        m.setAccessible(true);
        var builder = new CompatBufferBuilder(256);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        try {
            Object view = m.invoke(builder);
            builder.putFloat(0, 1.0F);
            builder.putFloat(4, 2.0F);
            assertSame(view, m.invoke(builder));
            assertEquals(2.0F, ((java.nio.ByteBuffer) view).getFloat(4));
        } finally {
            builder.discard();
        }
    }
}
