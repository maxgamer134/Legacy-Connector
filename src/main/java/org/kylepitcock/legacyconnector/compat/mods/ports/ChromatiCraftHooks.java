package org.kylepitcock.legacyconnector.compat.mods.ports;

import net.minecraft.world.phys.Vec3;
import org.kylepitcock.legacyconnector.core.WorldPositions;

/** MOD-SPECIFIC: runtime side of the ChromatiCraft fixes ({@code loader/.../compat/ports/ChromatiCraftFixes}). */
public final class ChromatiCraftHooks {
    private ChromatiCraftHooks() {}

    /**
     * The reach boost overlay's distance: the offset from the player's eye to a looked-at block centre, in the block's stored coordinates.
     * A block of a ship is stored in its plot far away; it is measured where it shows (WorldPositions), as everything else is.
     */
    public static double reachDistance(double dx, double dy, double dz) {
        if (!WorldPositions.active()) return Math.sqrt(dx * dx + dy * dy + dz * dz);
        Vec3 eye = ClientSide.eye();
        if (eye == null) return Math.sqrt(dx * dx + dy * dy + dz * dz);
        return WorldPositions.projectClient(eye.x + dx, eye.y + dy, eye.z + dz).distanceTo(eye);
    }

    /** Keeps client-only types out of the hook class's own signatures (a dedicated server must verify it). */
    private static final class ClientSide {
        static Vec3 eye() {
            var p = net.minecraft.client.Minecraft.getInstance().player;
            return p == null ? null : p.getEyePosition();
        }
    }
}
