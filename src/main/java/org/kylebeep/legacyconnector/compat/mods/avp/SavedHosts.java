package org.kylebeep.legacyconnector.compat.mods.avp;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * AliensVsPredator (1.12.2) saves in config/avp/config.json which mobs can carry which alien, once, on the first start. For the queen, the belugamorph and
 * the deacon that is every living mob, which it lists itself because EntityLiving has no registry entry. Until 2026-12-24 the layer answered that question
 * with the first mob of today that has no class of its own, so those lists held this one mob (#337). Such a list is made again by the mod's own code.
 *
 * <p>Only once: a note beside the file says the lists were looked at, and what a player makes of them afterwards stays.
 */
public final class SavedHosts {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/AVP");
    static final String NOTE = "hosts-checked-by-legacyconnector.txt";

    private SavedHosts() {}

    /** This start has looked at the lists: the file as it was if some were repaired, empty if none had to be; null otherwise. */
    private static byte[] looked;

    /** The lists as the mod has read them (null: it makes them now, and makes them right) and as its own code makes them. */
    record Lists(Collection<?> saved, Collection<?> own) {}

    interface Source {
        Lists read() throws Exception;
    }

    interface Before {
        void run() throws Exception;
    }

    /** Before the mod's postInit, which reads the entries and then writes the whole file. {@code standIn}: whether this name is a mob without a class of its own. */
    public static void repair(Path configDir, Predicate<String> standIn) {
        repair(configDir, standIn, SavedHosts::modLists);
    }

    static void repair(Path configDir, Predicate<String> standIn, Source source) {
        Path file = configDir.resolve("avp").resolve("config.json"), note = file.resolveSibling(NOTE);
        if (Files.exists(note) || !Files.isRegularFile(file)) return;
        try {
            Lists lists = source.read();
            byte[] before = Files.readAllBytes(file);
            List<String> repaired = List.of();
            if (lists.saved() != null) {
                repaired = complete(lists.saved(), lists.own(), standIn, () -> SavedEntityNames.keepOld(file));
                if (!repaired.isEmpty()) LOG.info("config/avp/config.json: the hosts of {} were cut to a single mob by an older version of the layer, now they are the mod's own list again"
                        + " (the old file is kept as config.json.before-repair)", repaired);
            }
            looked = repaired.isEmpty() ? new byte[0] : before;
        } catch (Exception | LinkageError e) {
            LOG.warn("Could not check the host lists in {}: {}", file, e.toString());
        }
    }

    /** After the mod has saved: only now the note is written, so a start that ends before the lists are on the disk repairs them again the next time. */
    public static void saved(Path configDir) {
        byte[] before = looked;
        looked = null;
        if (before == null) return;
        Path file = configDir.resolve("avp").resolve("config.json");
        try {
            if (before.length > 0 && Arrays.equals(before, Files.readAllBytes(file))) return; // the mod could not write it
            Files.writeString(file.resolveSibling(NOTE), "Legacy Connector has looked for host lists in config.json that an older version of it had cut to one mob.\n"
                    + "While this file is here it leaves the lists alone.\n");
        } catch (IOException e) {
            LOG.warn("Could not note that the host lists in {} were checked: {}", file, e.toString());
        }
    }

    private static Lists modLists() throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> config = Class.forName("org.avp.common.config.ModelConfig", true, loader);
        Object embryos = config.getMethod("getEmbryos").invoke(config.getMethod("getInstance").invoke(null));
        Collection<?> saved = (Collection<?>) Declared.publicField(embryos.getClass(), "embryoEntries").get(embryos);
        List<Object> own = new ArrayList<>();
        if (saved == null) return new Lists(null, own);
        Class<?> entry = Class.forName("org.alien.common.api.emybro.EmbryoEntry", true, loader);
        var asSaved = Class.forName("org.avp.common.config.ModelConfigEmbryoEntry", true, loader).getConstructor(entry);
        for (Field f : Class.forName("org.alien.common.api.emybro.EmbryoEntries", true, loader).getFields()) {
            if (f.getType() == entry) own.add(asSaved.newInstance(f.get(null)));
        }
        return new Lists(saved, own);
    }

    /**
     * Gives every saved entry whose only host is a mob without a class of its own the hosts of the mod's own entry for the same alien, when that list has
     * the mob among others.
     *
     * @return the aliens whose hosts were completed
     */
    static List<String> complete(Collection<?> saved, Collection<?> own, Predicate<String> standIn, Before change) throws Exception {
        List<String> done = new ArrayList<>();
        for (Object entry : saved) {
            Set<String> hosts = hosts(entry);
            if (hosts == null || hosts.size() != 1 || !standIn.test(hosts.iterator().next())) continue;
            for (Object full : own) {
                if (adult(entry) == null || !adult(entry).equals(adult(full)) || hosts(full).size() < 2 || !hosts(full).containsAll(hosts)) continue;
                if (done.isEmpty()) change.run();
                Field f = entry.getClass().getDeclaredField("hosts");
                f.setAccessible(true);
                f.set(entry, new LinkedHashSet<>(hosts(full)));
                done.add(adult(entry));
                break;
            }
        }
        return done;
    }

    private static String adult(Object entry) throws ReflectiveOperationException {
        return (String) Declared.publicMethod(entry.getClass(), "getAdult").invoke(entry);
    }

    @SuppressWarnings("unchecked")
    private static Set<String> hosts(Object entry) throws ReflectiveOperationException {
        return (Set<String>) Declared.publicMethod(entry.getClass(), "getHosts").invoke(entry);
    }
}
