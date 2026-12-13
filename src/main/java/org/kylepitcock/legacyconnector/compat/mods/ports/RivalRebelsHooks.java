package org.kylepitcock.legacyconnector.compat.mods.ports;

import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.LanguageRegistry;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;

/** MOD-SPECIFIC: runtime side of the Rival Rebels fixes ({@code loader/.../compat/ports/RivalRebelsFixes}). */
public final class RivalRebelsHooks {
    /** Whether the current startBombRun had a zero offset (set by {@link #runX}, read by {@link #runZ} right after, same thread). */
    private static final ThreadLocal<boolean[]> ZERO = ThreadLocal.withInitial(() -> new boolean[1]);

    /** RivalRebels block field, English name: the blocks RivalRebelsTranslations never named. */
    private static final String[][] NAMES = {
            {"tsarbombablock", "Tsar Bomba"},
            {"theoreticaltsarbombablock", "Theoretical Tsar Bomba"},
            {"antimatterbombblock", "Antimatter Bomb"},
            {"tachyonbombblock", "Tachyon Bomb"},
            {"forcefield", "Force Field"},
            {"meltdown", "Meltdown"},
    };

    private RivalRebelsHooks() {}

    /** B2 Spirit startBombRun: the x offset, or the plane's heading when the offset is zero (it divided by zero). */
    public static double runX(Object plane, double dx, double dz) {
        boolean zero = dx * dx + dz * dz < 1.0E-12;
        ZERO.get()[0] = zero;
        if (!zero || !(plane instanceof Entity e)) return dx;
        return -Math.sin(Math.toRadians(Entity.mcc$get$rotationYaw(e)));
    }

    /** B2 Spirit startBombRun: the z offset, or the plane's heading when {@link #runX} found the offset zero. */
    public static double runZ(Object plane, double dx, double dz) {
        boolean zero = ZERO.get()[0];
        ZERO.get()[0] = false;
        if (!zero || !(plane instanceof Entity e)) return dz;
        return -Math.cos(Math.toRadians(Entity.mcc$get$rotationYaw(e)));
    }

    /** RivalRebelsTranslations.registerLanguage: English names for the six blocks it left out. */
    public static void missingNames(Class<?> rivalRebels) {
        for (String[] entry : NAMES) {
            Object block;
            try {
                block = Reflect.field(rivalRebels, entry[0]).get(null);
            } catch (IllegalAccessException | IllegalStateException e) {
                continue;
            }
            if (block instanceof Block b && b.getUnlocalizedName() != null) {
                LanguageRegistry.instance().addStringLocalization(b.getUnlocalizedName() + ".name", "en_US", entry[1]);
            }
        }
    }
}
