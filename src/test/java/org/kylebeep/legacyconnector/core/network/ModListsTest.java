package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyPlatform;

/** What FML's handshake told the mods with a {@code @NetworkCheckHandler}: the other side's mods, and a refusal ends the connection. */
class ModListsTest {
    private static LegacyPlatform platform(String version, Map<String, String> mods, java.util.function.Function<Map<String, String>, Map<String, String>> refusing, List<String> asked) {
        return (LegacyPlatform) Proxy.newProxyInstance(ModListsTest.class.getClassLoader(), new Class<?>[] {LegacyPlatform.class}, (p, m, a) -> switch (m.getName()) {
            case "version" -> version;
            case "modsToTell" -> mods;
            case "refusing" -> {
                asked.add(version + " " + a[0] + " " + a[1]);
                @SuppressWarnings("unchecked")
                var there = (Map<String, String>) a[0];
                yield refusing.apply(there);
            }
            default -> null;
        });
    }

    /** A mod that wants its own version on the other side. */
    private static List<LegacyPlatform> wantsItself(Map<String, String> mods) {
        return List.of(platform("1.12.2", mods, there -> mods.get("enderio").equals(there.get("enderio")) ? Map.of() : Map.of("enderio", "Ender IO"), new ArrayList<>()));
    }

    @Test
    void eachVersionHearsOfItsOwnMods() {
        List<String> asked = new ArrayList<>();
        var server = List.of(platform("1.12.2", Map.of("a", "1", "b", ""), m -> Map.of(), asked));
        var client = List.of(platform("1.7.10", Map.of("old", "3"), m -> Map.of(), asked), platform("1.12.2", Map.of(), m -> Map.of(), asked));
        assertNull(ModLists.refused(client, ModLists.own(server), true, false));
        assertEquals(List.of("1.7.10 {} true", "1.12.2 {a=1, b=} true"), asked);
        asked.clear();
        assertNull(ModLists.refused(server, ModLists.own(client), false, false));
        assertEquals(List.of("1.12.2 {} false"), asked);
    }

    @Test
    void theRefusalSaysWhichModAndVersions() {
        var server = wantsItself(Map.of("enderio", "5.3.72", "jei", "4.16", "same", "1"));
        var client = wantsItself(Map.of("enderio", "5.3.70", "map", "", "same", "1"));
        String told = "Mods that refuse this connection:\nEnder IO: server 5.3.72, client 5.3.70\nAlso different: jei: server 4.16, client does not have it; map: server does not have it, client without a version";
        assertEquals(told, ModLists.refused(server, ModLists.own(client), false, false));
        assertEquals(told, ModLists.refused(client, ModLists.own(server), true, false));
        // a side without old mods
        assertEquals("Mods that refuse this connection:\nEnder IO: server 5.3.72, client does not have it", ModLists.refused(wantsItself(Map.of("enderio", "5.3.72")), new net.minecraft.nbt.CompoundTag(), false, false));
        assertNull(ModLists.refused(List.of(), ModLists.own(server), true, false));
    }

    @Test
    void theSameModsAndOnesOwnGameAreNeverRefused() {
        var never = List.of(platform("1.12.2", Map.of("a", "1"), m -> Map.of("a", "A"), new ArrayList<>()));
        assertNull(ModLists.refused(never, ModLists.own(never), false, false));
        assertNull(ModLists.refused(never, new net.minecraft.nbt.CompoundTag(), false, true));
        assertNotNull(ModLists.refused(never, new net.minecraft.nbt.CompoundTag(), false, false));
    }

    @Test
    void aVersionThatCannotBeAskedRefusesNobody() {
        var broken = platform("1.7.10", Map.of("a", "1"), m -> {
            throw new IllegalStateException("broken");
        }, new ArrayList<>());
        assertNull(ModLists.refused(List.of(broken), new net.minecraft.nbt.CompoundTag(), false, false));
    }

    /** An older build on the other side knows nothing of the list: the joining goes on at once, without a question and without waiting for an answer. */
    @Test
    void aSideThatCannotTellIsNotAsked() {
        List<String> done = new ArrayList<>(), sent = new ArrayList<>();
        for (boolean knows : new boolean[] {false, true}) {
            var listener = (net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener) Proxy.newProxyInstance(ModListsTest.class.getClassLoader(),
                    new Class<?>[] {net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener.class}, (p, m, a) -> switch (m.getName()) {
                        case "hasChannel" -> knows;
                        case "finishCurrentTask" -> {
                            done.add(String.valueOf(knows));
                            yield null;
                        }
                        default -> null;
                    });
            new ModLists.Task(listener).run(payload -> sent.add(String.valueOf(knows)));
        }
        assertEquals(List.of("false"), done);
        assertEquals(List.of("true"), sent);
    }

    public static final class New {
        Map<String, String> told;

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkCheckHandler
        public boolean accepts(Map<String, String> mods, legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
            if (side == legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER) told = mods;
            if (mods.containsKey("broken")) throw new IllegalStateException("broken");
            return mods.containsKey("mine");
        }
    }

    public static final class Old {
        @legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkCheckHandler
        public boolean accepts(Map<String, String> mods, legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side side) {
            if (mods.containsKey("broken")) throw new NoClassDefFoundError("broken");
            return mods.containsKey("mine");
        }
    }

    private static <T> T container(Class<T> type, Object mod) {
        return type.cast(Proxy.newProxyInstance(ModListsTest.class.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> switch (m.getName()) {
            case "getMod" -> mod;
            case "getModId" -> "mine";
            case "getName" -> "Mine";
            case "toString" -> "FMLMod:mine{1}";
            case "hashCode" -> 1;
            case "equals" -> p == a[0];
            default -> null;
        }));
    }

    @Test
    void theModsOf1122AreAsked() throws Exception {
        var mod = new New();
        var container = container(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer.class, mod);
        var registry = legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.registry();
        registry.get(container).mcc$ownCheck(New.class);
        try {
            var platform = org.kylebeep.legacyconnector.v1_12_2.PlatformForTests1122.make();
            assertEquals(Map.of(), platform.refusing(Map.of("mine", "1"), true));
            assertEquals(Map.of(), platform.refusing(Map.of("broken", "1"), false));
            assertEquals(Map.of("mine", "1"), mod.told);
            assertEquals(Map.of("mine", "Mine"), platform.refusing(Map.of("other", "1"), false));
        } finally {
            registry.remove(container);
        }
    }

    @Test
    void theModsOf1710AreAsked() {
        var container = container(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer.class, new Old());
        var registry = legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry.INSTANCE.registry();
        registry.get(container).mcc$ownCheck(Old.class);
        try {
            var platform = new org.kylebeep.legacyconnector.v1_7_10.Platform1710();
            assertEquals(Map.of(), platform.refusing(Map.of("mine", "1"), true));
            assertEquals(Map.of(), platform.refusing(Map.of("broken", "1"), false));
            assertEquals(Map.of("mine", "Mine"), platform.refusing(Map.of(), false));
        } finally {
            registry.remove(container);
        }
    }
}
