package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** NetworkModHolder's constructor and testVanillaAcceptance: a mod's {@code @NetworkCheckHandler} is asked about a game without mods, as client and as server. */
class NetworkChecksTest {
    public static final class New {
        final List<String> asked = new ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkCheckHandler
        public boolean accepts(Map<String, String> mods, legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side side) {
            asked.add(mods + " " + side);
            return side == legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT;
        }
    }

    public static final class Old {
        final List<String> asked = new ArrayList<>();

        @legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkCheckHandler
        private boolean accepts(Map<String, String> mods, legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side side) {
            asked.add(mods + " " + side);
            return side == legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.SERVER;
        }
    }

    public static final class Strange {
        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.NetworkCheckHandler
        public boolean accepts(Map<String, String> mods) {
            return false;
        }
    }

    private static <T> T container(Class<T> type, Object mod) {
        return type.cast(Proxy.newProxyInstance(NetworkChecksTest.class.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> switch (m.getName()) {
            case "getMod" -> mod;
            case "toString" -> "mod";
            case "hashCode" -> 1;
            case "equals" -> p == a[0];
            default -> null;
        }));
    }

    @Test
    void aModOf1122IsAskedTwice() {
        var mod = new New();
        var holder = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.NetworkModHolder(
                container(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer.class, mod));
        assertTrue(holder.mcc$ownCheck(New.class));
        assertEquals(List.of("{} CLIENT", "{} SERVER"), mod.asked);
        assertTrue(holder.acceptsVanilla(legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.CLIENT));
        assertFalse(holder.acceptsVanilla(legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER));
        assertEquals("Failed mod's custom NetworkCheckHandler mod",
                holder.checkCompatible(Map.of("a", "1"), legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER));
        assertEquals("{a=1} SERVER", mod.asked.get(2));
    }

    @Test
    void aModOf1710IsAskedTwice() {
        var mod = new Old();
        var holder = new legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.NetworkModHolder(
                container(legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer.class, mod));
        assertTrue(holder.mcc$ownCheck(Old.class));
        assertEquals(List.of("{} CLIENT", "{} SERVER"), mod.asked);
        assertFalse(holder.acceptsVanilla(legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.CLIENT));
        assertTrue(holder.acceptsVanilla(legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side.SERVER));
    }

    @Test
    void aMethodOfAnotherShapeIsNoCheck() {
        var holder = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.internal.NetworkModHolder(
                container(legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModContainer.class, new Strange()));
        assertFalse(holder.mcc$ownCheck(Strange.class));
        assertTrue(holder.acceptsVanilla(legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side.SERVER));
    }
}
