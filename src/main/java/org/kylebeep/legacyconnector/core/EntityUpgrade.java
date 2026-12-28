package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.slf4j.LoggerFactory;

/**
 * The game cannot upgrade saved data that holds an entity it has no schema for, a mod's: the whole list the entity stands in stays as it was. In a chunk
 * of 1.16.5 or older every entity of the chunk is then gone; in an entity file of 1.17 to 1.20.4 the items of its item frames, armor stands and dropped
 * stacks lose their data. Here such entities are taken out, the rest is upgraded by the game, and each entity is upgraded on its own, a mod's under
 * the names of the game's entities that save the same things.
 *
 * <p>The game also drops a mod's creature out of a beehive (block or item) and leaves a spawner's old {@code SpawnData} of one as it was: those are
 * upgraded under a zombie's name and named again afterwards. A player's vehicle of a mod is upgraded like any entity of one. Item stacks in mods' block
 * entities and in mods' entities' own fields are upgraded where they have the shape of one, and keep their old entries beside the new: the game reads
 * the new ones only, a translated mod may read either.
 */
public final class EntityUpgrade {
    /** What of the game's data holds entities. */
    public enum Kind {
        CHUNK, ENTITY_CHUNK, STRUCTURE, PLAYER
    }

    /**
     * The game's upgrades and what is installed here.
     *
     * @param whole      the upgrade of the data around the entities
     * @param entity     the upgrade of one entity without passengers
     * @param stack      the upgrade of one item stack
     * @param present    whether an entity id has its type here
     */
    public record Game(UnaryOperator<CompoundTag> whole, UnaryOperator<CompoundTag> entity, UnaryOperator<CompoundTag> stack, Predicate<String> present) {}

    /** Set while the data around the entities is upgraded, which comes back here when the upgrade is hooked. */
    private static final ThreadLocal<Boolean> AROUND = new ThreadLocal<>();

    /** On a marker: an entity whose upgrade failed, as it was saved. Never read back by itself. */
    public static final String FAILED_KEY = "legacyconnector_unupgraded_entity";

    /** Where a compound keeps the real id of an entity the game upgrades as a zombie. */
    private static final String REAL_ID = "legacyconnector_id";

    /** Fields a mod's creature takes over from vanilla classes, with the vanilla entity whose upgrade knows them. */
    private static final String[][] FIELDS = {
        {"Items", "minecraft:chest_minecart"}, {"Item", "minecraft:item"}, {"SaddleItem", "minecraft:horse"}, {"ArmorItem", "minecraft:horse"},
        {"DecorItem", "minecraft:llama"}, {"Offers", "minecraft:villager"}, {"Inventory", "minecraft:villager"}, {"Trident", "minecraft:trident"},
        {"carriedBlockState", "minecraft:enderman"}, {"OwnerUUID", "minecraft:wolf"}, {"OwnerUUIDMost", "minecraft:wolf"}};
    private static final Set<String> STACK_KEYS = Set.of("id", "Count", "tag", "Slot", "ForgeCaps");

    private EntityUpgrade() {}

    /**
     * {@code root} upgraded, or null when it holds nothing of a mod the game cannot upgrade alone. An entity whose type is missing is saved as a marker
     * that keeps it ({@link UnreadHosted}), for the game would drop it; a vehicle of a missing mod puts its riders down.
     */
    public static CompoundTag apart(Kind kind, CompoundTag root, Game plain) {
        if (AROUND.get() != null) return null;
        // looked at first: nearly all data holds nothing of this
        CompoundTag holder = holder(kind, root);
        String key = org.kylebeep.legacyconnector.core.OldNbt.contains(holder, "Entities", Tag.TAG_LIST) ? "Entities" : "entities";
        ListTag list = kind == Kind.PLAYER ? new ListTag() : org.kylebeep.legacyconnector.core.OldNbt.list(holder, key, Tag.TAG_COMPOUND);
        boolean any = false;
        for (int i = 0; i < list.size() && !any; i++) any = modded(tree(kind, list.getCompoundOrEmpty(i)));
        CompoundTag vehicle = kind == Kind.PLAYER ? root.getCompoundOrEmpty("RootVehicle").getCompoundOrEmpty("Entity") : new CompoundTag();
        boolean rides = kind == Kind.PLAYER && modded(vehicle);
        boolean tiles = !modTiles(kind, holder).isEmpty();
        if (!any && !rides && !tiles && !creatures(root, new ArrayList<>())) return null;

        Game game = new Game(tag -> named(tag, around(plain.whole())), tag -> named(tag, plain.entity()), tag -> named(tag, plain.stack()), plain.present());
        CompoundTag rest = root.copy();
        if (any) holder(kind, rest).remove(key);
        if (rides) rest.remove("RootVehicle");
        CompoundTag upgraded = game.whole().apply(rest);
        if (tiles) for (CompoundTag tile : modTiles(kind, holder(kind, upgraded))) {
            for (String field : List.copyOf(tile.keySet())) stacks(tile, field, game);
        }
        if (rides) {
            CompoundTag seat = root.getCompoundOrEmpty("RootVehicle").copy();
            // the player sits in it: no marker, a missing mod's is left to the game
            seat.put("Entity", upgrade(vehicle, game, true, new ListTag()));
            upgraded.put("RootVehicle", seat);
        }
        if (!any) return upgraded;
        ListTag out = new ListTag();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag saved = list.getCompoundOrEmpty(i);
            ListTag down = new ListTag();
            // a structure places what it holds: no markers there
            CompoundTag result = upgrade(tree(kind, saved), game, kind == Kind.STRUCTURE, down);
            if (kind == Kind.STRUCTURE) {
                CompoundTag entry = saved.copy();
                entry.put("nbt", result);
                out.add(entry);
            } else {
                if (result != null) out.add(result);
                out.addAll(down);
            }
        }
        // a chunk's entities change their place and name on the way: Level.Entities, then entities
        String after = kind == Kind.ENTITY_CHUNK ? "Entities" : kind == Kind.CHUNK && org.kylebeep.legacyconnector.core.OldNbt.contains(upgraded, "Level", Tag.TAG_COMPOUND) ? "Entities" : "entities";
        holder(kind, upgraded).put(after, out);
        return upgraded;
    }

    private static CompoundTag holder(Kind kind, CompoundTag root) {
        return kind == Kind.CHUNK && org.kylebeep.legacyconnector.core.OldNbt.contains(root, "Level", Tag.TAG_COMPOUND) ? root.getCompoundOrEmpty("Level") : root;
    }

    private static CompoundTag tree(Kind kind, CompoundTag saved) {
        return kind == Kind.STRUCTURE ? saved.getCompoundOrEmpty("nbt") : saved;
    }

    private static boolean modded(CompoundTag entity) {
        if (ofMod(entity.getStringOr("id", ""))) return true;
        ListTag passengers = org.kylebeep.legacyconnector.core.OldNbt.list(entity, "Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < passengers.size(); i++) if (modded(passengers.getCompoundOrEmpty(i))) return true;
        return false;
    }

    private static boolean ofMod(String id) {
        return id.indexOf(':') > 0 && !id.startsWith("minecraft:");
    }

    private static UnaryOperator<CompoundTag> around(UnaryOperator<CompoundTag> whole) {
        return tag -> {
            AROUND.set(true);
            try {
                return whole.apply(tag);
            } finally {
                AROUND.remove();
            }
        };
    }

    /** The mods' block entities that hold something shaped like an old stack. */
    private static List<CompoundTag> modTiles(Kind kind, CompoundTag holder) {
        List<CompoundTag> found = new ArrayList<>();
        if (kind != Kind.CHUNK && kind != Kind.STRUCTURE) return found;
        for (String list : new String[] {"TileEntities", "block_entities", "blocks"}) {
            for (Tag entry : org.kylebeep.legacyconnector.core.OldNbt.list(holder, list, Tag.TAG_COMPOUND)) {
                CompoundTag tile = list.equals("blocks") ? ((CompoundTag) entry).getCompoundOrEmpty("nbt") : (CompoundTag) entry;
                String id = tile.getStringOr("id", "");
                if (ofMod(id) && holdsStack(tile)) found.add(tile);
            }
        }
        return found;
    }

    private static boolean holdsStack(Tag tag) {
        if (tag instanceof ListTag list) {
            for (Tag entry : list) if (holdsStack(entry)) return true;
        } else if (tag instanceof CompoundTag c) {
            if (isStack(c)) return true;
            for (String key : c.keySet()) if (holdsStack(c.get(key))) return true;
        }
        return false;
    }

    /** Adds the saved mods' creatures that beehives and spawners below {@code tag} hold, blocks and items alike; true when there is one. */
    private static boolean creatures(Tag tag, List<CompoundTag> into) {
        if (tag instanceof ListTag list) {
            for (Tag entry : list) creatures(entry, into);
        } else if (tag instanceof CompoundTag c) {
            for (Tag bee : org.kylebeep.legacyconnector.core.OldNbt.list(c, "Bees", Tag.TAG_COMPOUND)) creature(((CompoundTag) bee).getCompoundOrEmpty("EntityData"), into);
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(c, "SpawnData", Tag.TAG_COMPOUND)) {
                creature(c.getCompoundOrEmpty("SpawnData"), into);
                creature(c.getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity"), into);
            }
            for (Tag potential : org.kylebeep.legacyconnector.core.OldNbt.list(c, "SpawnPotentials", Tag.TAG_COMPOUND)) {
                creature(((CompoundTag) potential).getCompoundOrEmpty("Entity"), into);
                creature(((CompoundTag) potential).getCompoundOrEmpty("data").getCompoundOrEmpty("entity"), into);
            }
            for (String key : c.keySet()) creatures(c.get(key), into);
        }
        return !into.isEmpty();
    }

    private static void creature(CompoundTag entity, List<CompoundTag> into) {
        if (ofMod(entity.getStringOr("id", ""))) into.add(entity);
    }

    /** {@code upgrade} of {@code tag} with the mods' creatures in hives and spawners named zombies for the time of it. */
    private static CompoundTag named(CompoundTag tag, UnaryOperator<CompoundTag> upgrade) {
        if (!creatures(tag, new ArrayList<>())) return upgrade.apply(tag);
        CompoundTag copy = tag.copy();
        List<CompoundTag> found = new ArrayList<>();
        creatures(copy, found);
        for (CompoundTag entity : found) {
            entity.putString(REAL_ID, entity.getStringOr("id", ""));
            entity.putString("id", "minecraft:zombie");
        }
        CompoundTag upgraded = upgrade.apply(copy);
        restore(upgraded);
        return upgraded;
    }

    private static void restore(Tag tag) {
        if (tag instanceof ListTag list) {
            for (Tag entry : list) restore(entry);
        } else if (tag instanceof CompoundTag c) {
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(c, REAL_ID, Tag.TAG_STRING)) {
                c.putString("id", c.getStringOr(REAL_ID, ""));
                c.remove(REAL_ID);
            }
            for (String key : c.keySet()) restore(c.get(key));
        }
    }

    /** The upgraded entity; null when it became a marker, which went with its riders to {@code down} (a marker carries and rides nothing). */
    private static CompoundTag upgrade(CompoundTag saved, Game game, boolean structure, ListTag down) {
        CompoundTag alone = saved.copy();
        alone.remove("Passengers");
        String id = saved.getStringOr("id", "");
        CompoundTag result;
        String kept = null;
        try {
            result = ofMod(id) ? upgradeModded(alone, game) : game.entity().apply(alone);
            if (!structure && ofMod(id) && !game.present().test(id)) kept = UnreadHosted.ENTITY_KEY;
        } catch (RuntimeException | StackOverflowError e) {
            LoggerFactory.getLogger("LegacyConnector/SavedData").warn("The entity {} at {} of an old world cannot be upgraded; it is kept as it was saved",
                    id, saved.get("Pos"), e);
            result = alone;
            if (!structure) kept = FAILED_KEY;
        }
        ListTag passengers = new ListTag();
        for (Tag passenger : org.kylebeep.legacyconnector.core.OldNbt.list(saved, "Passengers", Tag.TAG_COMPOUND)) {
            CompoundTag rider = upgrade((CompoundTag) passenger, game, structure, down);
            if (rider == null) continue;
            if (kept != null) down.add(rider);
            else passengers.add(rider);
        }
        if (kept != null) {
            down.add(marker(result, kept));
            return null;
        }
        if (!passengers.isEmpty()) result.put("Passengers", passengers);
        return result;
    }

    private static CompoundTag marker(CompoundTag entity, String key) {
        CompoundTag marker = new CompoundTag();
        marker.putString("id", "minecraft:marker");
        for (String at : new String[] {"Pos", "UUID"}) if (entity.contains(at)) marker.put(at, entity.get(at).copy());
        CompoundTag persistent = new CompoundTag();
        persistent.put(key, entity);
        if (key.equals(UnreadHosted.ENTITY_KEY)) persistent.putBoolean(UnreadHosted.MISSING_KEY, true);
        marker.put("NeoForgeData", persistent);
        return marker;
    }

    /** As a zombie, for what every entity and living creature saves; the fields of other vanilla classes each as one of theirs. */
    private static CompoundTag upgradeModded(CompoundTag saved, Game game) {
        CompoundTag zombie = saved.copy();
        zombie.putString("id", "minecraft:zombie");
        CompoundTag result = game.entity().apply(zombie);
        result.putString("id", saved.getStringOr("id", ""));
        for (String[] field : FIELDS) {
            if (!saved.contains(field[0])) continue;
            CompoundTag only = new CompoundTag();
            only.putString("id", field[1]);
            only.put(field[0], saved.get(field[0]).copy());
            // an owner saved in two halves
            String least = field[0].replace("Most", "Least");
            if (!least.equals(field[0]) && saved.contains(least)) only.put(least, saved.get(least).copy());
            CompoundTag upgraded = game.entity().apply(only);
            // what it is called now can differ (a horse's armor, an owner); the old entry stays for the mod's own reading
            for (String key : upgraded.keySet()) if (!key.equals("id")) result.put(key, upgraded.get(key));
        }
        for (String key : saved.keySet()) if (!isKnown(key)) stacks(result, key, game);
        return result;
    }

    private static boolean isKnown(String key) {
        if (key.equals("HandItems") || key.equals("ArmorItems")) return true;
        for (String[] field : FIELDS) if (field[0].equals(key)) return true;
        return false;
    }

    /** Upgrades what has the shape of a saved stack in a mod's own field. */
    private static void stacks(CompoundTag parent, String key, Game game) {
        Tag value = parent.get(key);
        if (value instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                if (!(list.get(i) instanceof CompoundTag entry)) continue;
                if (isStack(entry)) list.set(i, stack(entry, game));
                else for (String inner : List.copyOf(entry.keySet())) stacks(entry, inner, game);
            }
        } else if (value instanceof CompoundTag c) {
            if (isStack(c)) parent.put(key, stack(c, game));
            else for (String inner : List.copyOf(c.keySet())) stacks(c, inner, game);
        }
    }

    private static boolean isStack(CompoundTag c) {
        return c.getStringOr("id", "").indexOf(':') > 0 && org.kylebeep.legacyconnector.core.OldNbt.contains(c, "Count", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER) && !c.contains("components")
                && STACK_KEYS.containsAll(c.keySet());
    }

    private static CompoundTag stack(CompoundTag old, Game game) {
        CompoundTag upgraded = game.stack().apply(old.copy());
        CompoundTag both = old.copy();
        // beside Count and tag: id, count and components
        for (String key : upgraded.keySet()) if (!key.equals("Slot")) both.put(key, upgraded.get(key));
        return both;
    }
}
