package org.kylebeep.legacyconnector.core.degraded;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * A mod writes or reads data through a member of the old game that is missing here. It is said once per member and mod, as an error and in the report. A call
 * that puts something into a tag goes on: the game writes a whole chunk, a whole player and the whole list of a level's data in one go, and a failure in one
 * mod's part leaves out the rest as well. A call that is given a stream, a writer or a packet buffer, or writes a file, throws: a file that is cut off must not
 * take the place of a good one, and whoever reads a packet would take every later value for another.
 */
public final class LostData {
    private static final Pattern TYPES = Pattern.compile("Data(?:Out|In)put|(?:Out|In)putStream|ByteBuf;|PacketBuffer;|/nbt/|Ljava/io/File;|Ljava/nio/file/Path;");
    private static final Pattern WRITES = Pattern.compile("(?:write|save|store|serialize|encode|dump|flush|commit)(?![a-z]).*|(?:mark|set)Dirty");
    private static final Pattern READS = Pattern.compile("(?:read|load|deserialize|decode)(?![a-z]).*");
    private static final Pattern STREAM = Pattern.compile("Ljava/io/(?:\\w*(?:Output|Input|Writer|Reader)\\w*|RandomAccessFile);|Ljava/nio/channels/|ByteBuf;|PacketBuffer;|Lcom/google/gson/stream/");
    private static final Pattern FILE = Pattern.compile("Ljava/io/File;|Ljava/nio/file/Path;");
    private static final Pattern STREAM_OWNER = Pattern.compile("(?:ByteBuf|PacketBuffer|CompressedStreamTools|RegionFile\\w*|(?:Output|Input)Stream|Writer)$");
    /** Members with a tag, stream or buffer that do nothing in the old game either (read in its classes, 1.7.10 and 1.12.2): a stub is the whole of them. */
    private static final Set<String> EMPTY = Set.of(
            "C00PacketServerQuery.func_148837_a", "C00PacketServerQuery.func_148840_b", "C00PacketServerQuery.readPacketData",
            "C00PacketServerQuery.writePacketData", "CPacketServerQuery.func_148837_a", "CPacketServerQuery.func_148840_b",
            "CPacketServerQuery.readPacketData", "CPacketServerQuery.writePacketData", "Criterion.func_192140_a", "Criterion.serializeToNetwork",
            "EntityBoat.func_70014_b", "EntityBoat.func_70037_a", "EntityBoat.readEntityFromNBT", "EntityBoat.writeEntityToNBT",
            "EntityDragonPart.func_70014_b", "EntityDragonPart.func_70037_a", "EntityDragonPart.readEntityFromNBT", "EntityDragonPart.writeEntityToNBT",
            "EntityEnderCrystal.func_70014_b", "EntityEnderCrystal.func_70037_a", "EntityEnderCrystal.readEntityFromNBT",
            "EntityEnderCrystal.writeEntityToNBT", "EntityEnderEye.func_70014_b", "EntityEnderEye.func_70037_a", "EntityEnderEye.readEntityFromNBT",
            "EntityEnderEye.writeEntityToNBT", "EntityFX.func_70014_b", "EntityFX.func_70037_a", "EntityFX.readEntityFromNBT", "EntityFX.writeEntityToNBT",
            "EntityFishHook.func_70014_b", "EntityFishHook.func_70037_a", "EntityFishHook.readEntityFromNBT", "EntityFishHook.writeEntityToNBT",
            "EntityLeashKnot.addEntityID", "EntityLeashKnot.func_70014_b", "EntityLeashKnot.func_70037_a", "EntityLeashKnot.func_70039_c",
            "EntityLeashKnot.readEntityFromNBT", "EntityLeashKnot.writeEntityToNBT", "EntityLeashKnot.writeToNBTOptional", "EntityLightningBolt.func_70014_b",
            "EntityLightningBolt.func_70037_a", "EntityLightningBolt.readEntityFromNBT", "EntityLightningBolt.writeEntityToNBT",
            "FMLHandshakeMessage.fromBytes", "FMLHandshakeMessage.toBytes", "FMLProxyPacket.func_148837_a", "FMLProxyPacket.func_148840_b",
            "FMLProxyPacket.readPacketData", "FMLProxyPacket.writePacketData", "LootEntryEmpty.func_186362_a", "LootEntryEmpty.serialize",
            "MetadataCollection$ArtifactVersionAdapter.write", "MultiPartEntityPart.func_70014_b", "MultiPartEntityPart.func_70037_a",
            "MultiPartEntityPart.readEntityFromNBT", "MultiPartEntityPart.writeEntityToNBT", "NBTTagEnd.func_152446_a", "NBTTagEnd.func_74734_a",
            "NBTTagEnd.read", "NBTTagEnd.write", "SaveHandlerMP.func_75755_a", "SaveHandlerMP.saveWorldInfoWithPlayer", "Smelt$Serializer.func_186532_a",
            "Smelt$Serializer.serialize", "StructureMineshaftPieces$Stairs.func_143011_b", "StructureMineshaftPieces$Stairs.func_143012_a",
            "StructureMineshaftPieces$Stairs.readStructureFromNBT", "StructureMineshaftPieces$Stairs.writeStructureToNBT",
            "StructureNetherBridgePieces$Piece.func_143011_b", "StructureNetherBridgePieces$Piece.func_143012_a",
            "StructureNetherBridgePieces$Piece.readStructureFromNBT", "StructureNetherBridgePieces$Piece.writeStructureToNBT",
            "StructureOceanMonumentPieces$Piece.func_143011_b", "StructureOceanMonumentPieces$Piece.func_143012_a",
            "StructureOceanMonumentPieces$Piece.readStructureFromNBT", "StructureOceanMonumentPieces$Piece.writeStructureToNBT",
            "StructureStart.func_143017_b", "StructureStart.func_143022_a", "StructureStart.readFromNBT", "StructureStart.writeToNBT",
            "UserListEntry.func_152641_a", "UserListEntry.onSerialization");
    /** Who calls is looked up at every call up to this many of a member, then at one in {@value} calls. */
    private static final int LOOKED_UP = 256;

    private record Member(boolean data, boolean whole, AtomicInteger calls) {}

    private static final Map<String, Member> MEMBERS = new ConcurrentHashMap<>();

    private LostData() {}

    /** A stub of the old API ran, {@code package.Class.name(arguments)result}: noted when it was to write or to read data, and thrown when that is a whole file or packet. */
    public static void stub(String api) {
        Member m = MEMBERS.get(api);
        if (m == null) m = MEMBERS.computeIfAbsent(api, k -> new Member(isData(k), isWhole(k), new AtomicInteger()));
        if (!m.data) return;
        int n = m.calls.getAndIncrement();
        if (n < LOOKED_UP || n % LOOKED_UP == 0) note(Ledgers.ownerFromStack(), api);
        if (m.whole) throw new UnsupportedOperationException(api + " is missing here: what was to be written or read would have a hole in it");
    }

    /** Says that what {@code mod} writes or reads through {@code member} is not kept. */
    public static void note(String mod, String member) {
        Degraded.note(Degraded.Category.DATA_LOST, mod, member, () -> "this data isn't kept");
    }

    /** Whether the member writes or reads data, by its name and what it is given. */
    static boolean isData(String api) {
        int args = api.indexOf('('), end = api.lastIndexOf(')');
        if (args < 0 || end < args) return false;
        String name = api.substring(api.lastIndexOf('.', args) + 1, args);
        if (api.startsWith("<init>", args - 6)) return false;   // made, not yet given anything to write
        if (EMPTY.contains(api.substring(api.lastIndexOf('.', api.lastIndexOf('.', args) - 1) + 1, args))) return false;
        boolean nothing = api.endsWith(")V");
        if (TYPES.matcher(api.substring(args, end)).find()) return nothing || WRITES.matcher(name).matches() || READS.matcher(name).matches();
        return WRITES.matcher(name).matches() && (nothing || TYPES.matcher(api.substring(end)).find());
    }

    /** Whether what the member writes or reads is a whole file, stream or packet, in which nothing may be left out. */
    static boolean isWhole(String api) {
        if (!isData(api)) return false;
        int args = api.indexOf('('), name = api.lastIndexOf('.', args);
        String given = api.substring(args, api.lastIndexOf(')')), called = api.substring(name + 1, args);
        if (STREAM.matcher(given).find()) return true;
        return (WRITES.matcher(called).matches() || READS.matcher(called).matches())
                && (FILE.matcher(given).find() || STREAM_OWNER.matcher(api.substring(0, name)).find());
    }

    /** Forgets the members (tests). */
    static void reset() {
        MEMBERS.clear();
    }
}
