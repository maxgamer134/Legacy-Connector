package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.channel.local.LocalChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IdMappingEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_18_2.migrate.IdMapping1182;

class IdMappings1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Identifier rl(String name) {
        return Identifier.parse(name);
    }

    @Test
    void theEventListsTheChangedIdsByNewIdAndEveryLoadedRegistry() {
        var event = new IdMapping1182(Map.of(
                rl("minecraft:item"), Map.of(rl("a:late"), new IdMappingEvent.IdRemapping(3, 9), rl("a:early"), new IdMappingEvent.IdRemapping(9, 3)),
                rl("minecraft:block"), Map.of()), false);
        assertEquals(java.util.Set.of(rl("minecraft:item"), rl("minecraft:block")), event.getRegistries());
        var items = event.getRemaps(rl("minecraft:item"));
        assertEquals(List.of(rl("a:early"), rl("a:late")), items.stream().map(r -> r.key).toList());
        assertEquals(9, items.get(0).oldId);
        assertEquals(3, items.get(0).newId);
        assertTrue(event.getRemaps(rl("minecraft:block")).isEmpty());
        assertNull(event.getRemaps(rl("minecraft:fluid")));
        assertFalse(event.isFrozen);
        assertTrue(new IdMapping1182(Map.of(), true).isFrozen);
        assertTrue(new IdMapping1182(Map.of(), true).isFrozen());
    }

    @Test
    void onePostReachesTheListenersOfBothShapes() {
        IEventBus bus = BusBuilder.builder().build();
        List<String> got = new ArrayList<>();
        bus.addListener(IdMapping1182.class, e -> got.add("1.18.2 " + e.isFrozen));
        bus.addListener(IdMappingEvent.class, e -> got.add("1.20.1 " + e.isFrozen()));
        bus.post(new IdMapping1182(Map.of(), true));
        got.sort(null);
        assertEquals(List.of("1.18.2 true", "1.20.1 true"), got);
    }

    @Test
    void onlyEntriesWithAnotherIdCount() {
        int stone = BuiltInRegistries.ITEM.getId(Items.STONE), dirt = BuiltInRegistries.ITEM.getId(Items.DIRT);
        var server = new Int2ObjectLinkedOpenHashMap<Identifier>();
        server.put(stone, rl("minecraft:stone"));
        server.put(dirt + 5000, rl("minecraft:dirt"));
        server.put(7000, rl("gone:entry"));
        assertEquals(Map.of(rl("minecraft:dirt"), new IdMappingEvent.IdRemapping(dirt, dirt + 5000)), IdMappings1201.changed(BuiltInRegistries.ITEM, server));
    }

    /** A client's own world is over when its server stops; only another's server is left with a post of its own. */
    @Test
    void leavingAWorldOfOnesOwnIsNoSecondPost() throws Exception {
        var channel = Connection.class.getDeclaredField("channel");
        channel.setAccessible(true);
        Connection own = new Connection(PacketFlow.CLIENTBOUND), other = new Connection(PacketFlow.CLIENTBOUND);
        channel.set(own, new LocalChannel());
        channel.set(other, new EmbeddedChannel());
        assertFalse(IdMappings1201.anotherServers(own));
        assertTrue(IdMappings1201.anotherServers(other));
        assertFalse(IdMappings1201.anotherServers(null));
    }

    /** A client's new world posted the event up to 1.15.2 (its level.dat was read back); a dedicated server's did not. */
    @Test
    void aClientsNewWorldPostsTooAndOnlyOnce() {
        assertTrue(IdMappings1201.newWorld(false, false));
        assertFalse(IdMappings1201.newWorld(false, true));
        assertFalse(IdMappings1201.newWorld(true, false));
    }
}
