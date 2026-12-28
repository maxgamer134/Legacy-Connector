package org.kylebeep.legacyconnector.core.original;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import org.slf4j.LoggerFactory;

/**
 * The mods' stacks players of an original world carry: wrapped when the file is read, before the game upgrades it ({@link OriginalStacks}), and hosted
 * when the player is loaded, which is when a server is there. A player saved in between still holds the originals.
 */
public final class OriginalPlayers {
    private OriginalPlayers() {}

    /** A {@code playerdata} file as read. */
    public static CompoundTag read(CompoundTag player) {
        OriginalIds ids = OriginalIds.current();
        if (ids != null && old(player)) {
            CompoundTag saved = player.copy();
            OriginalDimensions.mark(player);
            OriginalRepairs.apply(player, ids);
            OriginalStacks.wrap(player, ids);
            handOver(player, saved);
        }
        return player;
    }

    /** A {@code level.dat} as read, whose {@code Data.Player} the game upgrades next; the table is the file's own. */
    public static CompoundTag readLevel(CompoundTag root) {
        try {
            OriginalIds ids = OriginalIds.read(root);
            CompoundTag data = root.getCompoundOrEmpty("Data");
            if (ids != null && old(data) && org.kylebeep.legacyconnector.core.OldNbt.contains(data, "Player", Tag.TAG_COMPOUND)) {
                CompoundTag player = data.getCompoundOrEmpty("Player"), saved = player.copy();
                OriginalDimensions.mark(player);
                OriginalRepairs.apply(player, ids);
                OriginalStacks.wrap(player, ids);
                handOver(player, saved);
            }
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/OriginalWorld").error("The player in level.dat of the original world cannot be read", e);
        }
        return root;
    }

    /**
     * What mods saved on the player (extended properties, capabilities, keys of their own), which the game would drop: the player as it was saved goes
     * where the hosted player's data is read from, so that each mod's own reading finds it. Old {@code ForgeData} goes along as the persistent data.
     */
    private static void handOver(CompoundTag player, CompoundTag saved) {
        if (player.contains("NeoForgeData")) return;
        // the game's own lists, which the game converts and no mod reads here
        saved.remove("Inventory");
        saved.remove("EnderItems");
        CompoundTag persistent = saved.getCompoundOrEmpty("ForgeData").copy();
        ListTag worn = org.kylebeep.legacyconnector.core.OldNbt.list(saved.getCompoundOrEmpty("ForgeCaps").getCompoundOrEmpty("baubles:container"), "Items", Tag.TAG_COMPOUND);
        if (!worn.isEmpty()) {
            CompoundTag kept = persistent.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
            kept.put(OriginalSlots.PENDING, worn.copy());
            persistent.put(Player.PERSISTED_NBT_TAG, kept);
        }
        saved.remove("ForgeData");
        for (OriginalLane lane : OriginalChunks.lanes()) {
            String key = lane.playerDataKey();
            if (key != null) persistent.put(key, saved.copy());
        }
        if (!persistent.isEmpty()) player.put("NeoForgeData", persistent);
    }

    private static boolean old(CompoundTag tag) {
        return !org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "DataVersion", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) || tag.getIntOr("DataVersion", 0) <= OriginalIds.LAST_VERSION;
    }

    /**
     * An entity or a player about to be loaded, upgraded by now: its stand-ins become the hosted stacks, in place. Those of a mod that is not installed
     * stay ({@link MissingModItem}).
     */
    public static void load(CompoundTag player, HolderLookup.Provider registries) {
        OriginalIds ids = OriginalIds.current();
        if (ids != null) {
            equipment(player);
            OriginalStacks.unwrap(player, ids, stack -> OriginalStacks.host(stack, ids, registries));
        }
    }

    /**
     * The game's upgrade of what a creature of 1.8 or earlier held and wore ({@code Equipment}) writes the two lists the wrong way round: the held
     * item arrives among the armour, as boots, and the armour in the hands. The old list is still there beside them; swapped back once.
     */
    static void equipment(CompoundTag entity) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(entity, "Equipment", Tag.TAG_LIST)) return;
        ListTag hands = org.kylebeep.legacyconnector.core.OldNbt.list(entity, "ArmorItems", Tag.TAG_COMPOUND), armour = org.kylebeep.legacyconnector.core.OldNbt.list(entity, "HandItems", Tag.TAG_COMPOUND);
        if (hands.size() != 2 || !armour.isEmpty() && armour.size() != 4) return;
        entity.put("HandItems", hands);
        if (armour.isEmpty()) entity.remove("ArmorItems");
        else entity.put("ArmorItems", armour);
        entity.remove("Equipment");
    }
}
