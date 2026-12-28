package org.kylebeep.legacyconnector.core.original;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.LoggerFactory;

/**
 * What a player of an original world wore in Baubles' slots, which the layer bridges to another mod: put into those slots, or the inventory, when the
 * player logs in. 1.12.2 kept it with the player ({@link OriginalPlayers} leaves it here), 1.7.10 in {@code playerdata/<name>.baub}, which stays. What is
 * still to give and that the file was read are kept in the part of the player's data that survives death, saved in one file with what was given.
 */
public final class OriginalSlots {
    static final String PENDING = "legacyconnector_old_slots";
    private static final String READ = "legacyconnector_old_slots_read";

    private OriginalSlots() {}

    /** The bridged slots of one player. */
    public interface Worn {
        /** Puts the stack into Baubles slot {@code slot} if that is there and free. */
        boolean wear(int slot, ItemStack stack);
    }

    interface Slots {
        boolean give(int slot, CompoundTag stack);
    }

    public static void onLogin(ServerPlayer player, Worn worn) {
        OriginalIds ids = OriginalIds.current();
        if (ids == null) return;
        try {
            CompoundTag kept = player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
            if (!kept.getBooleanOr(READ, false)) {
                ListTag file = baubFile(player.getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR), player.getGameProfile().getName());
                if (!file.isEmpty()) kept.put(PENDING, file);
                kept.putBoolean(READ, true);
                player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
            }
            ListTag pending = org.kylebeep.legacyconnector.core.OldNbt.list(kept, PENDING, Tag.TAG_COMPOUND);
            if (pending.isEmpty()) return;
            ListTag left = give(pending, (slot, stack) -> {
                CompoundTag hosted = OriginalStacks.host(stack, ids, player.registryAccess());
                if (hosted == null) return false;
                ItemStack now = org.kylebeep.legacyconnector.core.OldStacks.parseOptional(player.registryAccess(), hosted);
                if (now.isEmpty()) return false;
                // without a free slot a creative player's inventory would swallow the stack
                return worn.wear(slot, now) || player.getInventory().getFreeSlot() >= 0 && player.getInventory().add(now);
            });
            // what no installed mod has, or has no room, is tried again at the next login
            if (left.isEmpty()) kept.remove(PENDING);
            else kept.put(PENDING, left);
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/OriginalWorld").error("What {} wore in the original world cannot be put back", player.getGameProfile().getName(), e);
        }
    }

    /** The stacks that could not be given; one that fails stays, the others are still given. */
    static ListTag give(ListTag stacks, Slots slots) {
        ListTag left = new ListTag();
        for (int i = 0; i < stacks.size(); i++) {
            CompoundTag stack = stacks.getCompoundOrEmpty(i);
            boolean given = false;
            try {
                given = slots.give(stack.getIntOr("Slot", 0), stack.copy());
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/OriginalWorld").warn("An item worn in the original world cannot be given: {}", stack, e);
            }
            if (!given) left.add(stack);
        }
        return left;
    }

    /** The stacks of Baubles 1.7.10's file of the player of that name; none when there is no file. */
    static ListTag baubFile(Path players, String name) throws IOException {
        Path file = players.resolve(name + ".baub");
        if (!file.normalize().startsWith(players.normalize()) || !Files.isRegularFile(file)) return new ListTag();
        return org.kylebeep.legacyconnector.core.OldNbt.list(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()), "Baubles.Inventory", Tag.TAG_COMPOUND);
    }
}
