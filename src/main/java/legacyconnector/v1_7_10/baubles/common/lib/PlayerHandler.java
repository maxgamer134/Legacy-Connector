package legacyconnector.v1_7_10.baubles.common.lib;

import com.google.common.collect.MapMaker;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import legacyconnector.v1_7_10.baubles.api.BaublesApi;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Baubles' store of the players' inventories: one {@link InventoryBaubles} for each player, which stands for the slots the player has here.
 * Mods keep it, read its array, and put another one in its place.
 */
public class PlayerHandler {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Baubles");
    /** By the player object itself: the client's and the server's object of one player count as equal (same entity id). */
    private static final Map<EntityPlayer, InventoryBaubles> BY_PLAYER = new MapMaker().weakKeys().makeMap();

    public static InventoryBaubles getPlayerBaubles(EntityPlayer player) {
        InventoryBaubles inventory = BY_PLAYER.get(player);
        if (inventory == null) BY_PLAYER.put(player, inventory = new InventoryBaubles(player, BaublesApi.mcc$slots(player)));
        else inventory.mcc$refresh();
        return inventory;
    }

    /** The player wears what {@code inventory} holds from now on. No bauble is called, as in Baubles. */
    public static void setPlayerBaubles(EntityPlayer player, InventoryBaubles inventory) {
        InventoryBaubles before = getPlayerBaubles(player);
        if (before == inventory) return;
        if (inventory == null) {
            clearPlayerBaubles(player);
            return;
        }
        // an inventory that was another player's (the same one before a respawn) moves
        BY_PLAYER.values().removeIf(known -> known == inventory);
        inventory.mcc$detach();
        before.mcc$detach();
        inventory.mcc$attach(player, BaublesApi.mcc$slots(player));
        BY_PLAYER.put(player, inventory);
    }

    /** The player's slots are empty after this; whoever holds the old inventory keeps it with what was in it. */
    public static void clearPlayerBaubles(EntityPlayer player) {
        InventoryBaubles before = getPlayerBaubles(player);
        BY_PLAYER.remove(player);
        before.mcc$detach();
        var slots = BaublesApi.mcc$slots(player);
        for (int i = 0; i < slots.getSizeInventory(); i++) if (slots.getStackInSlot(i) != null) slots.setInventorySlotContents(i, null);
    }

    /** What a mod wrote into the player's slot array without calling anything goes to the slots. */
    public static void mcc$writeBack(EntityPlayer player) {
        InventoryBaubles known = BY_PLAYER.get(player);
        if (known != null) known.mcc$writeBack();
    }

    /** The player's inventory when it shares its array with {@code other} (a mod's container over the player's own array), else null. */
    public static InventoryBaubles mcc$sharing(EntityPlayer player, InventoryBaubles other) {
        InventoryBaubles known = player == null ? null : BY_PLAYER.get(player);
        return known != null && known != other && known.stackList == other.stackList ? known : null;
    }

    public static void loadPlayerBaubles(EntityPlayer player, File file1, File file2) {
        if (player == null || EntityPlayer.mcc$get$worldObj(player).isRemote) return;
        NBTTagCompound data = read(file1);
        boolean save = false;
        if (data == null || data.hasNoTags()) {
            LOG.warn("Baubles data not found for {}. Trying to load backup data.", player.getCommandSenderName());
            NBTTagCompound backup = read(file2);
            if (backup != null) {
                data = backup;
                save = true;
            }
        }
        if (data == null) return;
        InventoryBaubles inventory = new InventoryBaubles(player);
        inventory.readNBT(data);
        setPlayerBaubles(player, inventory);
        if (save) savePlayerBaubles(player, file1, file2);
    }

    private static NBTTagCompound read(File file) {
        if (file == null || !file.exists()) return null;
        try (var in = new FileInputStream(file)) {
            return CompressedStreamTools.readCompressed(in);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Cannot read the baubles file {}", file.getName(), e);
            return null;
        }
    }

    public static void savePlayerBaubles(EntityPlayer player, File file1, File file2) {
        if (player == null || file1 == null || EntityPlayer.mcc$get$worldObj(player).isRemote) return;
        if (file1.exists() && file2 != null) {
            try {
                Files.copy(file1.toPath(), file2.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LOG.error("Could not back up the old baubles file of {}", player.getCommandSenderName(), e);
            }
        }
        NBTTagCompound data = new NBTTagCompound();
        getPlayerBaubles(player).saveNBT(data);
        try (var out = new FileOutputStream(file1)) {
            CompressedStreamTools.writeCompressed(data, out);
        } catch (IOException e) {
            LOG.error("Could not save the baubles file of {}", player.getCommandSenderName(), e);
        }
    }
}
