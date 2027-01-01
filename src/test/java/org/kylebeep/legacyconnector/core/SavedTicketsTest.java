package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Chunk loading tickets of mods of two versions in one world, saved and read back, and worlds saved with the file both versions shared. */
class SavedTicketsTest {
    @TempDir
    Path dir;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        SavedTickets.owner("1.7.10", "ticket_old");
        SavedTickets.owner("1.12.2", "ticket_new");
        SavedTickets.owner("1.7.10", "ticket_both");
        SavedTickets.owner("1.12.2", "ticket_both");
    }

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private DimensionDataStorage storage() {
        return new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY);
    }

    private static void save(DimensionDataStorage storage) {
        storage.save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete(); // NeoForge writes the files on a thread of its own
    }

    private static ListTag tickets(String... mods) {
        ListTag out = new ListTag();
        for (String mod : mods) {
            CompoundTag t = new CompoundTag();
            t.putString("mod", mod);
            out.add(t);
        }
        return out;
    }

    private static List<String> mods(ListTag tickets) {
        return tickets.stream().map(t -> ((CompoundTag) t).getString("mod")).toList();
    }

    private void sharedFile(boolean marked, String... mods) throws Exception {
        CompoundTag data = new CompoundTag();
        data.put("tickets", tickets(mods));
        if (marked) data.putBoolean("native", true);
        CompoundTag root = new CompoundTag();
        root.put("data", data);
        root.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        NbtIo.writeCompressed(root, dir.resolve(SavedTickets.SHARED + ".dat"));
    }

    @Test
    void bothVersionsKeepTheirTicketsOverARestart() {
        var storage = storage();
        SavedTickets.open(storage, "1.7.10", () -> tickets("ticket_old")).setDirty();
        SavedTickets.open(storage, "1.12.2", () -> tickets("ticket_new")).setDirty();
        save(storage);
        var again = storage();
        var old = SavedTickets.open(again, "1.7.10", ListTag::new);
        assertFalse(old.inVanillaList());
        assertEquals(List.of("ticket_old"), mods(old.take("1.7.10")));
        assertEquals(List.of(), mods(old.take("1.7.10")), "handed back once");
        assertEquals(List.of("ticket_new"), mods(SavedTickets.open(again, "1.12.2", ListTag::new).take("1.12.2")));
    }

    @Test
    void aSharedFileOf1710GoesTo1710Only() throws Exception {
        sharedFile(true, "ticket_old", "ticket_both");
        var storage = storage();
        assertEquals(List.of(), mods(SavedTickets.open(storage, "1.12.2", ListTag::new).take("1.12.2")));
        assertEquals(List.of("ticket_old", "ticket_both"), mods(SavedTickets.open(storage, "1.7.10", ListTag::new).take("1.7.10")));
    }

    @Test
    void aSharedFileWithoutTheMarkerIsSplitByTheModsThatAreThere() throws Exception {
        sharedFile(false, "ticket_old", "ticket_new", "ticket_both", "ticket_gone");
        var storage = storage();
        var old = SavedTickets.open(storage, "1.7.10", ListTag::new);
        assertTrue(old.inVanillaList());
        assertEquals(List.of("ticket_old"), mods(old.take("1.7.10")));
        assertEquals(List.of("ticket_new", "ticket_both"), mods(SavedTickets.open(storage, "1.12.2", ListTag::new).take("1.12.2")));
    }

    @Test
    void aTicketReleasedAfterTheChangeDoesNotComeBackFromTheSharedFile() throws Exception {
        sharedFile(false, "ticket_new");
        var storage = storage();
        assertEquals(List.of("ticket_new"), mods(SavedTickets.open(storage, "1.12.2", ListTag::new).take("1.12.2")));
        save(storage);
        assertEquals(List.of(), mods(SavedTickets.open(storage(), "1.12.2", ListTag::new).take("1.12.2")));
        assertTrue(java.nio.file.Files.exists(dir.resolve(SavedTickets.SHARED + ".dat")));
    }

    @Test
    void aSaveBeforeTheTicketsAreHandedBackKeepsThem() {
        var storage = storage();
        SavedTickets.open(storage, "1.12.2", () -> tickets("ticket_new")).setDirty();
        save(storage);
        var again = storage();
        SavedTickets.open(again, "1.12.2", ListTag::new).setDirty();
        save(again);
        assertEquals(List.of("ticket_new"), mods(SavedTickets.open(storage(), "1.12.2", ListTag::new).take("1.12.2")));
    }

    @Test
    void aDamagedFileIsCopiedBeforeNewTicketsAreSaved() throws Exception {
        java.nio.file.Path file = dir.resolve(SavedTickets.file("1.12.2") + ".dat"), copy = dir.resolve(file.getFileName() + ".damaged-1");
        java.nio.file.Files.writeString(file, "cut short");
        var storage = storage();
        SavedTickets.open(storage, "1.12.2", () -> tickets("ticket_new")).setDirty();
        save(storage);
        assertEquals("cut short", java.nio.file.Files.readString(copy));
        // take() gives back what was loaded: nothing here, so the live ones are saved
        assertEquals(List.of("ticket_new"), mods(SavedTickets.open(storage(), "1.12.2", ListTag::new).take("1.12.2")));
    }

    @Test
    void soDoesOneOfASharedFile() throws Exception {
        sharedFile(true, "ticket_old");
        var storage = storage();
        SavedTickets.open(storage, "1.7.10", ListTag::new);
        SavedTickets.open(storage, "1.12.2", ListTag::new);
        save(storage);
        var again = storage();
        assertEquals(List.of("ticket_old"), mods(SavedTickets.open(again, "1.7.10", ListTag::new).take("1.7.10")));
        assertEquals(List.of(), mods(SavedTickets.open(again, "1.12.2", ListTag::new).take("1.12.2")));
    }
}
