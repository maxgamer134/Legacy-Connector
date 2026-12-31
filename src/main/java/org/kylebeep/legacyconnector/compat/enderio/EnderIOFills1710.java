package org.kylebeep.legacyconnector.compat.enderio;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.kylebeep.legacyconnector.core.crossversion.CrossVersion;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Compat label, keyed by mod id {@code EnderIO}; remove it with its rows in {@code compat/enderio/cross-fills.tsv}. Members of EnderIO's 1.12.2 API
 * that 1.7.10 add-ons call in the 1.7.10 shape: its wrench interface took the held stack and a position as three numbers, and takes the hand and a
 * position in 1.12.2. A 1.7.10 player holds a tool in the main hand only.
 */
public final class EnderIOFills1710 {
    private EnderIOFills1710() {}

    public static boolean canUse(Object tool, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z) {
        return Boolean.TRUE.equals(call(tool, "canUse", player, x, y, z));
    }

    public static void used(Object tool, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, int x, int y, int z) {
        call(tool, "used", player, x, y, z);
    }

    private static Object call(Object tool, String name, Object player, int x, int y, int z) {
        for (Method m : Declared.publicMethods(tool.getClass())) {
            Class<?>[] p = m.getParameterTypes();
            if (!m.getName().equals(name) || p.length != 3 || p[0] != EnumHand.class || p[2] != BlockPos.class) continue;
            try {
                return m.invoke(tool, EnumHand.MAIN_HAND, CrossVersion.convert(player, p[1]), new BlockPos(x, y, z));
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException r) throw r;
                if (e.getCause() instanceof Error r) throw r;
                throw new IllegalStateException(e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return null;
    }
}
