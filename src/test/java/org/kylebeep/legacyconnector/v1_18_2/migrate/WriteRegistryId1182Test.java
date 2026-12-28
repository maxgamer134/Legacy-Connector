package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 36-40's {@code writeRegistryId(entry)} writes the name of the registry holding the entry, then its id. A defaulted registry (game events) answers
 * its default name for any object; it must not be taken for the entry's registry (a machine mod's chemicals were written as game events, the client read a
 * game event back and the recipe packet failed).
 */
class WriteRegistryId1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Object roundTrip(Object entry, String registry) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        Misc1182.writeRegistryId(buf, entry);
        FriendlyByteBuf copy = new FriendlyByteBuf(buf.copy());
        assertEquals(registry, copy.readIdentifier().toString());
        return legacyconnector.v1_20_1.ForgeApi1201.readRegistryIdAny(buf);
    }

    @Test
    void anEntryOfAPlainRegistryIsNotTakenForADefaultedOne() {
        MobEffect speed = MobEffects.SPEED.value();
        assertSame(speed, roundTrip(speed, "minecraft:mob_effect"));
    }

    @Test
    void anEntryOfADefaultedRegistryKeepsIt() {
        assertSame(Items.DIAMOND, roundTrip(Items.DIAMOND, "minecraft:item"));
    }
}
