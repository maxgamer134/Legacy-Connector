package legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** FML's network entry points that mods call directly (GUI opening). */
public class FMLNetworkHandler {
    /** Asks every mod's check about the mods of the other side: id and name of those that refuse it. */
    public static java.util.Map<String, String> mcc$refusing(java.util.Map<String, String> mods, legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side side) {
        java.util.Map<String, String> refusing = new java.util.TreeMap<>();
        for (var holder : legacyconnector.v1_7_10.cpw.mods.fml.common.network.NetworkRegistry.INSTANCE.registry().values()) {
            if (holder.getContainer() != null && holder.mcc$refuses(new java.util.LinkedHashMap<>(mods), side))
                refusing.put(String.valueOf(holder.getContainer().getModId()), String.valueOf(holder.getContainer().getName()));
        }
        return refusing;
    }

    /** Opens the GUI itself, as in FML: {@code EntityPlayer.openGui} calls this, never the other way round (a coremod's replacement of that method ends here). */
    public static void openGui(EntityPlayer entityPlayer, Object mod, int modGuiId, World world, int x, int y, int z) {
        if (entityPlayer != null) org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge.openGui(entityPlayer, mod, modGuiId, world, x, y, z);
    }

    /** The packet that spawns a mod entity on a client (Factorization sends it again when its spawn data changed); null for an entity no mod registered, as in FML. */
    public static legacyconnector.v1_7_10.net.minecraft.network.Packet getEntitySpawningPacket(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        var registered = legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry.instance().lookupModSpawn(entity.getClass(), false);
        if (registered == null || registered.usesVanillaSpawning()) return null;
        return new SpawnPacket(entity);
    }

    /** Told a client where the server counted an entity's moves from; the game's own tracker sends each entity's place itself. */
    public static void makeEntitySpawnAdjustment(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player, int serverX, int serverY, int serverZ) {
    }

    private static final class SpawnPacket extends legacyconnector.v1_7_10.net.minecraft.network.Packet {
        private final legacyconnector.v1_7_10.net.minecraft.entity.Entity entity;

        SpawnPacket(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
            this.entity = entity;
        }

        @Override
        public void mcc$send(net.minecraft.server.level.ServerPlayer player) {
            var packet = org.kylebeep.legacyconnector.core.network.SpawnAgain.packet(entity.mcc$entity, player);
            if (packet != null) player.connection.send(packet);
        }
    }
}
