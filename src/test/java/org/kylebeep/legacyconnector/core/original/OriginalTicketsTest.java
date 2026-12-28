package org.kylebeep.legacyconnector.core.original;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Forge's forcedchunks.dat of 1.7.10 and 1.12.2 as this layer's saved tickets. */
class OriginalTicketsTest {
    @TempDir
    Path dir;

    private static CompoundTag ticket(int type, int depth) {
        CompoundTag t = new CompoundTag(), data = new CompoundTag();
        t.putByte("Type", (byte) type);
        t.putByte("ChunkListDepth", (byte) depth);
        data.putInt("quarryX", 1000);
        t.put("ModData", data);
        return t;
    }

    private static CompoundTag owner(String mod, CompoundTag... tickets) {
        CompoundTag holder = new CompoundTag();
        holder.putString("Owner", mod);
        ListTag list = new ListTag();
        for (CompoundTag t : tickets) list.add(t);
        holder.put("Tickets", list);
        return holder;
    }

    private Path write(boolean packed) throws Exception {
        CompoundTag players = ticket(0, 25);
        players.putString("ModId", "quarry");
        players.putString("Player", "Alex");
        CompoundTag cart = ticket(1, 9);
        cart.putInt("chunkX", -3);
        cart.putInt("chunkZ", 7);
        cart.putLong("PersistentIDMSB", 5);
        cart.putLong("PersistentIDLSB", 6);
        ListTag all = new ListTag();
        all.add(owner("quarry", ticket(0, 25), cart));
        all.add(owner("Forge", players));
        all.add(owner("gone", ticket(0, 1)));
        CompoundTag root = new CompoundTag();
        root.put("TicketList", all);
        Path file = dir.resolve(OriginalTickets.FILE);
        if (packed) NbtIo.writeCompressed(root, file);
        else NbtIo.write(root, file);
        return file;
    }

    private void readsAndTakesOnce(boolean packed) throws Exception {
        Path file = write(packed);
        byte[] before = Files.readAllBytes(file);
        ListTag got = OriginalTickets.take(dir, "quarry"::equals);
        assertEquals(3, got.size());
        CompoundTag first = got.getCompoundOrEmpty(0), cart = got.getCompoundOrEmpty(1), players = got.getCompoundOrEmpty(2);
        assertEquals("quarry", first.getStringOr("mod", ""));
        assertEquals(25, first.getIntOr("depth", 0));
        assertEquals(1000, first.getCompoundOrEmpty("data").getIntOr("quarryX", 0));
        assertFalse(first.contains("type"));
        assertEquals(1, cart.getIntOr("type", 0));
        assertEquals(new UUID(5, 6), org.kylebeep.legacyconnector.core.OldNbt.uuid(cart, "entity"));
        assertEquals(-3, cart.getIntOr("chunkX", 0));
        assertEquals("quarry", players.getStringOr("mod", ""));
        assertEquals("Alex", players.getStringOr("player", ""));
        assertArrayEquals(before, Files.readAllBytes(dir.resolve(OriginalTickets.COPY)), "the file as it was is kept");
        assertTrue(OriginalTickets.take(dir, "quarry"::equals).isEmpty(), "once only");
        ListTag later = OriginalTickets.take(dir, "gone"::equals);
        assertEquals(1, later.size(), "a mod installed later gets its own");
        assertArrayEquals(before, Files.readAllBytes(dir.resolve(OriginalTickets.COPY)));
    }

    @Test
    void uncompressedAsForgeWroteIt() throws Exception {
        readsAndTakesOnce(false);
    }

    @Test
    void compressed() throws Exception {
        readsAndTakesOnce(true);
    }

    @Test
    void aFileThatCannotBeReadIsLeftAlone() throws Exception {
        Path file = dir.resolve(OriginalTickets.FILE);
        Files.write(file, new byte[] {10, 0, 0, 9, 9, 9});
        assertTrue(OriginalTickets.take(dir, m -> true).isEmpty());
        assertEquals(6, Files.size(file));
        assertFalse(Files.exists(dir.resolve(OriginalTickets.COPY)));
    }
}
