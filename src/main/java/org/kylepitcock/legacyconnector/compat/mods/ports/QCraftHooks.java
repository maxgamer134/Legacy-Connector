package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.KeyPair;
import java.security.PublicKey;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTSizeTracker;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.Direction;
import legacyconnector.v1_7_10.net.minecraft.util.Facing;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks;

/** MOD-SPECIFIC: runtime side of the qCraft fixes ({@code loader/.../compat/ports/QCraftFixes}). */
public final class QCraftHooks {
    private QCraftHooks() {}

    /**
     * How fast a player mines a quantum block: like the block it shows ({@code ForgeHooks.blockStrength} with that block's tool and
     * harvest rules); a blank block (nothing shown) keeps its own strength, so it still breaks at once.
     */
    public static float qblockStrength(Block impostor, int meta, Block self, EntityPlayer player, World world, int x, int y, int z) {
        if (impostor == null || impostor == self) return ForgeHooks.blockStrength(self, player, world, x, y, z);
        float hardness = self.getBlockHardness(world, x, y, z); // the shown block's hardness
        if (hardness < 0.0F) return 0.0F;
        boolean harvest = ForgeHooks.canHarvestBlock(impostor, player, meta);
        return player.getBreakSpeed(impostor, !harvest, meta, x, y, z) / hardness / (harvest ? 30.0F : 100.0F);
    }

    /** An Automatic Observer that is removed while powered stops observing the block in front of it (1.7.10 left it observed). */
    public static void observerRemoved(Object observer, World world, int x, int y, int z, int meta) {
        if (world == null || world.isRemote || ((meta >> 2) & 3) != 1) return;
        int facing = Facing.oppositeSide[Direction.directionToFacing[meta & 3]];
        try {
            Method observe = observer.getClass().getDeclaredMethod("observe", World.class, int.class, int.class, int.class, int.class, boolean.class);
            observe.setAccessible(true);
            observe.invoke(observer, world, x, y, z, facing, false);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the observer is gone either way; only the observed block keeps its state, as in 1.7.10
        }
    }

    // ------------------------------------------------------------------ quantum computer packets

    /** A trip question the server sent a player (QCraft.requestQueryGoToServer): only that computer may be confirmed, for a minute. */
    private record Query(Object level, int x, int y, int z, long time) {}

    private static final long QUERY_TIMEOUT_MS = 60_000L;
    private static final Map<UUID, Query> QUERIES = new ConcurrentHashMap<>();

    /** QCraft.requestQueryGoToServer: remembers that the server asked this player about this computer. */
    public static void queryAsked(EntityPlayer player, Object computer) {
        if (player == null || !(computer instanceof TileEntity tile) || tile.getWorldObj() == null) return;
        QUERIES.put(player.getUniqueID(), new Query(tile.getWorldObj().mcc$level(), tile.xCoord, tile.yCoord, tile.zCoord, System.currentTimeMillis()));
    }

    /**
     * QCraft.handleServerPacket, in front of the mod's own handler. 1.7.10 took whatever a client sent: a computer action needs a
     * well-formed packet for a loaded position within 8 blocks of the player (the computer screen's own reach), a confirmed remote trip
     * the question the server asked (same computer, within a minute, once). Everything else goes to the handler unchanged.
     */
    public static void serverPacket(Class<?> qcraft, Object packet, EntityPlayer sender) {
        if (packet == null || sender == null || !wellFormed(packet, sender)) return;
        Original.callStatic(qcraft, "handleServerPacket", packet, sender);
    }

    private static boolean wellFormed(Object packet, EntityPlayer sender) {
        int type = ((Number) Reflect.get(packet, "packetType")).intValue();
        int[] ints = (int[]) Reflect.get(packet, "dataInt");
        String[] strings = (String[]) Reflect.get(packet, "dataString");
        int nInts = ints == null ? 0 : ints.length;
        int nStrings = strings == null ? 0 : strings.length;
        switch (type) {
            case 1, 2, 3, 7, 8, 9 -> {
                int needStrings = type == 1 ? 0 : type == 8 ? 2 : 1;
                if (nInts < 3 || nStrings < needStrings) return false;
                World world = sender.getEntityWorld();
                int x = ints[0], y = ints[1], z = ints[2];
                return world != null && world.blockExists(x, y, z) && sender.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
            }
            case 6 -> {
                byte[][] bytes = (byte[][]) Reflect.get(packet, "dataByte");
                return nInts >= 1 && bytes != null && bytes.length >= 1 && bytes[0] != null;
            }
            case 11 -> {
                if (nInts < 4 || nStrings < 1) return false;
                Query q = QUERIES.remove(sender.getUniqueID());
                World world = sender.getEntityWorld();
                return q != null && world != null && q.level == world.mcc$level() && q.x == ints[0] && q.y == ints[1] && q.z == ints[2]
                        && System.currentTimeMillis() - q.time <= QUERY_TIMEOUT_MS;
            }
            default -> {
                return true;
            }
        }
    }

    /**
     * QCraft.handleServerPacket, the energize request: a computer that is a teleporter is energized only by a player who may create
     * portals (1.7.10 greyed the button out but energized for anybody); any other computer energizes as before.
     */
    public static Object energize(Object computer, EntityPlayer sender) {
        if (Boolean.TRUE.equals(invoke(computer, "isTeleporter")) && !Boolean.TRUE.equals(invokeStatic(qcraft(computer), "canPlayerCreatePortals", sender))) {
            return null;
        }
        return invoke(computer, "tryEnergize");
    }

    /**
     * QCraft.verifyIncomingLuggage, in front of the mod's own check. With /qcraft verify (force) and a key this server neither owns nor
     * trusts, the luggage's signature is checked before the key is trusted: a bad one fails as a signature violation, as 1.7.10 failed it
     * only after it had added the key to the verified servers. Everything else is the mod's own check.
     */
    public static Object verifyLuggage(Class<?> qcraft, EntityPlayer instigator, EntityPlayer player, byte[] data, boolean forceVerify) {
        if (forceVerify && data != null && player != null && badSignatureOfUntrustedKey(qcraft, data)) {
            invokeStatic(qcraft, "log", "Player " + player.getDisplayName() + "'s luggage failed signature check. Ignoring.");
            player.addChatMessage(new ChatComponentText("Portal Link failed:"));
            player.addChatMessage(new ChatComponentText("Signature violation."));
            try {
                invokeStatic(qcraft, "requestDiscardLuggage", player, data);
            } catch (RuntimeException e) {
                // the client keeps its copy; it is untrusted either way
            }
            return untrusted(qcraft);
        }
        return Original.callStatic(qcraft, "verifyIncomingLuggage", instigator, player, data, forceVerify);
    }

    private static boolean badSignatureOfUntrustedKey(Class<?> qcraft, byte[] data) {
        try {
            NBTTagCompound signed = CompressedStreamTools.decompress(data, NBTSizeTracker.INFINITE);
            if (signed == null || !signed.hasKey("key")) return false; // the mod's own "signature missing"
            Class<?> registryClass = Class.forName("dan200.qcraft.shared.EncryptionRegistry", false, qcraft.getClassLoader());
            Object registry = registryClass.getField("Instance").get(null);
            Object key = invoke(registry, "decodePublicKey", (Object) signed.getByteArray("key"));
            if (!(key instanceof PublicKey publicKey)) return false;
            Object local = invoke(registry, "getLocalKeyPair");
            if (local instanceof KeyPair pair && publicKey.equals(pair.getPublic())) return false;
            Object verified = invoke(registry, "getVerifiedPublicKeys");
            if (verified instanceof Set<?> set && set.contains(publicKey)) return false;
            Object ok = invoke(registry, "verifyData", publicKey, signed.getByteArray("signature"), signed.getByteArray("luggage"));
            return !Boolean.TRUE.equals(ok);
        } catch (java.io.IOException | ReflectiveOperationException | RuntimeException e) {
            return false; // unreadable luggage: the mod's own check reports it as before
        }
    }

    private static Object untrusted(Class<?> qcraft) {
        for (Class<?> inner : qcraft.getDeclaredClasses()) {
            if (inner.isEnum() && inner.getSimpleName().equals("LuggageVerificationResult")) {
                for (Object constant : inner.getEnumConstants()) if (((Enum<?>) constant).name().equals("UNTRUSTED")) return constant;
            }
        }
        throw new IllegalStateException("no LuggageVerificationResult.UNTRUSTED in " + qcraft.getName());
    }

    /** dan200.QCraft, from the class loader of one of the mod's objects (the computer). */
    private static Class<?> qcraft(Object modObject) {
        try {
            return Class.forName("dan200.QCraft", false, modObject.getClass().getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object invoke(Object self, String name, Object... args) {
        return call(self.getClass(), self, name, args);
    }

    private static Object invokeStatic(Class<?> owner, String name, Object... args) {
        return call(owner, null, name, args);
    }

    /** Calls a method of the mod by name and argument count (public or not, in the class or a superclass). */
    private static Object call(Class<?> start, Object self, String name, Object[] args) {
        for (Class<?> c = start; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != args.length) continue;
                try {
                    m.setAccessible(true);
                    return m.invoke(self, args);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                } catch (InvocationTargetException e) {
                    if (e.getCause() instanceof RuntimeException r) throw r;
                    if (e.getCause() instanceof Error r) throw r;
                    throw new IllegalStateException(e.getCause());
                }
            }
        }
        throw new IllegalStateException("no method " + name + " in " + start.getName());
    }

    /** {@code Set.contains} for a set of byte arrays, by content (the luggage set compared arrays by identity). */
    public static boolean containsBytes(Set<?> set, Object value) {
        if (!(value instanceof byte[] bytes)) return set.contains(value);
        for (Object o : set) if (o instanceof byte[] b && Arrays.equals(b, bytes)) return true;
        return false;
    }
}
