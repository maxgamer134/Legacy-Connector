package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.dimension.end.EnderDragonFight;

/**
 * The dragon fight's saved form up to 1.19.4, a {@link CompoundTag} ({@code EndDragonFight(level, seed, tag)}, {@code saveData()}), where 1.20+ keeps a
 * record. Keys a mod adds to the tag stay with the record they were saved with, are written into {@code DragonFight} of level.dat beside the game's own
 * (where the old versions had them, so an upgraded world keeps its values) and are in the tag the fight's constructor hooks read.
 */
public final class DragonFightNbt1201 {
    private static final Set<String> GAME_KEYS =
            Set.of("NeedsStateScanning", "DragonKilled", "PreviouslyKilled", "IsRespawning", "Dragon", "ExitPortalLocation", "Gateways");
    /** The mods' keys of a record; weak keys compare by identity (two worlds may hold equal records). */
    private static final Map<EnderDragonFight.Data, CompoundTag> ADDED = new MapMaker().weakKeys().makeMap();

    private DragonFightNbt1201() {}

    /** The old tag of a record, with the mods' keys; a world that never saved a fight has an empty tag, as in the old versions. */
    public static CompoundTag toTag(EnderDragonFight.Data data) {
        CompoundTag tag = new CompoundTag();
        if (data == null || data == EnderDragonFight.Data.DEFAULT) return tag;
        tag.putBoolean("NeedsStateScanning", data.needsStateScanning());
        tag.putBoolean("DragonKilled", data.dragonKilled());
        tag.putBoolean("PreviouslyKilled", data.previouslyKilled());
        if (data.isRespawning()) tag.putBoolean("IsRespawning", true);
        data.dragonUUID().ifPresent(id -> org.kylebeep.legacyconnector.core.OldNbt.putUuid(tag, "Dragon", id));
        data.exitPortalLocation().ifPresent(pos -> {
            CompoundTag p = new CompoundTag();
            p.putInt("X", pos.getX());
            p.putInt("Y", pos.getY());
            p.putInt("Z", pos.getZ());
            tag.put("ExitPortalLocation", p);
        });
        data.gateways().ifPresent(gateways -> {
            ListTag list = new ListTag();
            for (int g : gateways) list.add(IntTag.valueOf(g));
            tag.put("Gateways", list);
        });
        CompoundTag added = ADDED.get(data);
        if (added != null) tag.merge(added);
        return tag;
    }

    /** The record of an old tag; no {@code DragonKilled} means a world from before the fight was saved, read as killed (as the old versions did). */
    public static EnderDragonFight.Data toData(CompoundTag tag) {
        boolean known = tag != null && org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "DragonKilled", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER);
        boolean scan = tag == null || !tag.contains("NeedsStateScanning") || tag.getBooleanOr("NeedsStateScanning", false);
        Optional<UUID> dragon = known && org.kylebeep.legacyconnector.core.OldNbt.hasUuid(tag, "Dragon") ? Optional.of(org.kylebeep.legacyconnector.core.OldNbt.uuid(tag, "Dragon")) : Optional.empty();
        Optional<BlockPos> portal = Optional.empty();
        if (known && org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "ExitPortalLocation", Tag.TAG_COMPOUND)) {
            CompoundTag p = tag.getCompoundOrEmpty("ExitPortalLocation");
            portal = Optional.of(new BlockPos(p.getIntOr("X", 0), p.getIntOr("Y", 0), p.getIntOr("Z", 0)));
        }
        Optional<List<Integer>> gateways = Optional.empty();
        if (tag != null && org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "Gateways", Tag.TAG_LIST)) {
            List<Integer> list = new ArrayList<>();
            for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(tag, "Gateways", Tag.TAG_INT)) list.add(((IntTag) t).getAsInt());
            gateways = Optional.of(list);
        }
        EnderDragonFight.Data data = new EnderDragonFight.Data(scan, !known || tag.getBooleanOr("DragonKilled", false), !known || tag.getBooleanOr("PreviouslyKilled", false),
                known && tag.getBooleanOr("IsRespawning", false), dragon, portal, gateways);
        keepAdded(data, tag);
        return data;
    }

    /** Remembers the keys of {@code tag} the game does not know for {@code data}. */
    public static void keepAdded(EnderDragonFight.Data data, CompoundTag tag) {
        if (data == null || data == EnderDragonFight.Data.DEFAULT || tag == null) return;
        CompoundTag added = new CompoundTag();
        for (String key : tag.keySet()) if (!GAME_KEYS.contains(key)) added.put(key, tag.get(key).copy());
        if (added.isEmpty()) ADDED.remove(data);
        else ADDED.put(data, added);
    }

    /** Writes the mods' keys of {@code data} into the tag the game wrote for it. */
    public static void writeAdded(EnderDragonFight.Data data, CompoundTag saved) {
        CompoundTag added = data == null ? null : ADDED.get(data);
        if (added != null) for (String key : added.keySet()) if (!saved.contains(key)) saved.put(key, added.get(key).copy());
    }

    /** {@code retOld} of the {@code saveData} row: the tag an old hook of {@code saveData()} gets as the return value. */
    public static Object savedTag(Object data) {
        return data instanceof EnderDragonFight.Data d ? toTag(d) : null;
    }

    /**
     * {@code retNew} of the {@code saveData} row, run after every such hook: keys the hook added to the tag stay with the record the game saves; a tag the
     * hook set as the return value becomes the record.
     */
    public static Object savedData(Object tag, Object original) {
        if (!(tag instanceof CompoundTag t)) return original;
        if (original instanceof EnderDragonFight.Data d) keepAdded(d, t);
        return toData(t);
    }

    /** 1.18.2's {@code EnderDragonFight.gateways} was a {@code List} (an {@code ObjectArrayList} since 1.19): the fight's own list. */
    public static List<Integer> gateways(EnderDragonFight fight) {
        return fight.gateways;
    }
}
