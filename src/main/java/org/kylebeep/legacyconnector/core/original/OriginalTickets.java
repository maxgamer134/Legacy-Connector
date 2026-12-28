package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The chunk loading tickets Forge up to 1.12.2 saved in {@code forcedchunks.dat} of each dimension's folder, as this layer's saved entries. A ticket
 * holds no chunk list: the mod's loading callback reads its data and forces the chunks again. A ticket handed out is taken out of the file, so it comes
 * back once; the tickets of mods that are not there stay in it, for a start with the mod, and the whole file as it was is kept beside it.
 */
public final class OriginalTickets {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ChunkLoading");
    static final String FILE = "forcedchunks.dat", COPY = "forcedchunks.dat.original";
    /** Forge wrote the tickets mods asked for in a player's name under its own name, with the mod's in the ticket. */
    private static final int ENTITY = 1;

    private OriginalTickets() {}

    /** The tickets of {@code level}'s folder that {@code mine} accepts by mod id; none in a world that is not an original one. */
    public static ListTag forLevel(ServerLevel level, Predicate<String> mine) {
        if (OriginalIds.current() == null) return new ListTag();
        return take(DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)), mine);
    }

    static ListTag take(Path folder, Predicate<String> mine) {
        ListTag out = new ListTag();
        Path file = folder.resolve(FILE);
        if (!Files.isRegularFile(file)) return out;
        try {
            boolean packed = packed(file);
            CompoundTag root = packed ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()) : NbtIo.read(file);
            if (root == null) return out;
            ListTag left = new ListTag();
            java.util.Set<String> absent = new java.util.TreeSet<>();
            for (Tag h : org.kylebeep.legacyconnector.core.OldNbt.list(root, "TicketList", Tag.TAG_COMPOUND)) {
                CompoundTag holder = (CompoundTag) h;
                String owner = holder.getStringOr("Owner", "");
                ListTag kept = new ListTag();
                for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(holder, "Tickets", Tag.TAG_COMPOUND)) {
                    CompoundTag ticket = (CompoundTag) t;
                    String mod = org.kylebeep.legacyconnector.core.OldNbt.contains(ticket, "ModId", Tag.TAG_STRING) ? ticket.getStringOr("ModId", "") : owner;
                    if (mine.test(mod)) out.add(entry(mod, ticket));
                    else {
                        kept.add(ticket.copy());
                        absent.add(mod);
                    }
                }
                if (!kept.isEmpty()) {
                    CompoundTag rest = holder.copy();
                    rest.put("Tickets", kept);
                    left.add(rest);
                }
            }
            if (!absent.isEmpty()) LOG.warn("The chunk loading tickets of {} in {} stay in the file: the mod takes none now", absent, file);
            if (out.isEmpty()) return out;
            Path copy = folder.resolve(COPY);
            if (!Files.exists(copy)) Files.copy(file, copy);
            CompoundTag rewritten = root.copy();
            rewritten.put("TicketList", left);
            Path part = folder.resolve(FILE + ".part");
            if (packed) NbtIo.writeCompressed(rewritten, part);
            else NbtIo.write(rewritten, part);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            LOG.info("{} chunk loading tickets of the original world taken from {}", out.size(), file);
            return out;
        } catch (IOException | RuntimeException e) {
            // handed out only once the file says so: else every start would add them again
            LOG.error("Could not take the chunk loading tickets of {}; the file is left as it is", file, e);
            return new ListTag();
        }
    }

    private static boolean packed(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return in.read() == 0x1f && in.read() == 0x8b;
        }
    }

    private static CompoundTag entry(String mod, CompoundTag ticket) {
        CompoundTag e = new CompoundTag();
        e.putString("mod", mod);
        e.putInt("depth", ticket.getByteOr("ChunkListDepth", (byte) 0) & 0xFF);
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(ticket, "Player", Tag.TAG_STRING)) e.putString("player", ticket.getStringOr("Player", ""));
        e.put("data", ticket.getCompoundOrEmpty("ModData").copy());
        e.put("chunks", new ListTag());
        if (ticket.getByteOr("Type", (byte) 0) == ENTITY) {
            e.putInt("type", ENTITY);
            org.kylebeep.legacyconnector.core.OldNbt.putUuid(e, "entity", new UUID(ticket.getLongOr("PersistentIDMSB", 0L), ticket.getLongOr("PersistentIDLSB", 0L)));
            e.putInt("chunkX", ticket.getIntOr("chunkX", 0));
            e.putInt("chunkZ", ticket.getIntOr("chunkZ", 0));
        }
        return e;
    }

}
