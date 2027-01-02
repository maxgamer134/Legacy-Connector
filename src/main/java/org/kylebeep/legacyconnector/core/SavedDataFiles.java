package org.kylebeep.legacyconnector.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * File names of legacy saved data ({@code WorldSavedData}, 1.7.10 and 1.12.2). Mods find their data by listing the world's data
 * folder (Mystcraft lists {@code agedata_<id>.dat} at server start to register its ages), so the file keeps the mod's own name,
 * {@code data/<name>.dat} as before 1.12. Names the modern game keeps for its own data and names with characters a file cannot
 * hold keep the {@code legacy_} prefix. Earlier builds prefixed every file; those are renamed once per data folder.
 */
public final class SavedDataFiles {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData");
    private static final Set<Path> MIGRATED = ConcurrentHashMap.newKeySet();

    private SavedDataFiles() {}

    /** The name (without {@code .dat}) the modern storage uses for the legacy saved data {@code name}. */
    public static String file(String name) {
        String clean = name.replaceAll("[^a-zA-Z0-9_.-]", "_");
        return reserved(clean) || !clean.equals(name) || sharedWithModernMod(clean) ? "legacy_" + clean : clean;
    }

    /** First parts of names a modern mod uses that are not its id ({@link #usedByModernMod}). */
    private static final Set<String> TAKEN = ConcurrentHashMap.newKeySet();

    /**
     * Files named {@code <first part>.dat}, {@code <first part>.<anything>.dat}, {@code <first part>_...} or {@code <first part>-...} are a modern mod's, though the
     * name does not say whose: legacy data of such a name is kept apart as that of a mod with the same id is. To be told before a world is opened.
     */
    public static void usedByModernMod(String firstPart) {
        TAKEN.add(firstPart);
    }

    static final java.util.Map<String, Boolean> MODERN_PREFIX = new ConcurrentHashMap<>();
    private static final java.util.function.Predicate<String> MODS = LegacyMods::sharedWithModernMod;
    /** Whether a mod id is a modern mod's (replaced by tests). */
    static java.util.function.Predicate<String> modern = MODS;

    /**
     * A legacy mod and a modern mod of the same name loaded together (TerraFirmaCraft 1.12.2 next to TerraFirmaCraft 4.x) both keep a
     * {@code tfc_calendar} saved data: the modern storage returns whichever object was cached first and the other mod's cast fails. Data
     * named after the id of a modern (non-legacy) mod keeps the {@code legacy_} prefix.
     */
    static boolean sharedWithModernMod(String clean) {
        int end = 0;
        while (end < clean.length() && clean.charAt(end) != '_' && clean.charAt(end) != '.' && clean.charAt(end) != '-') end++;
        if (end < 2) return false;
        String token = clean.substring(0, end);
        if (TAKEN.contains(token)) return true;
        Boolean known = MODERN_PREFIX.get(token);
        if (known != null) return known;
        if (modern == MODS && net.neoforged.fml.ModList.get() == null) return false;
        // mod ids are lower case, names of data are what the mod's author wrote (Blood Magic: BloodMagic-SoulNetworks, in every version)
        boolean shared = modern.test(token.toLowerCase(java.util.Locale.ROOT));
        MODERN_PREFIX.put(token, shared);
        return shared;
    }

    static boolean reserved(String name) {
        return name.isEmpty() || name.startsWith("legacy_") || name.equals("idcounts") || name.equals("scoreboard") || name.equals("chunks")
                || name.startsWith("raids") || name.equals("random_sequences") || name.startsWith("command_storage_") || name.matches("map_-?\\d+")
                || name.startsWith("minecraft") || name.startsWith("neoforge");
    }

    /** The {@code legacy_} files that stay in use beside a file of the plain name which is another mod's, by data folder. */
    private static final java.util.Map<Path, Set<String>> KEPT = new ConcurrentHashMap<>();

    /** {@link #file(String)} in the data folder of {@code storage}, after {@link #migrate}. */
    public static String file(DimensionDataStorage storage, String name) {
        String file = file(name);
        if (KEPT.isEmpty() || storage == null) return file;
        try {
            Path folder = folder(storage);
            return folder != null && KEPT.getOrDefault(folder.toAbsolutePath().normalize(), Set.of()).contains(file) ? "legacy_" + file : file;
        } catch (IllegalAccessException e) {
            return file;
        }
    }

    /**
     * Gives the legacy mods the files under a plain name that a modern mod of the same name uses from now on ({@link #sharedWithModernMod}): the modern mod
     * (or the 1.20.1 version of the same mod) was added to the world, and whichever asked first would have taken the other's data for its own. A file is
     * the legacy mods' when this layer marked it, or when it is from before the game wrote its version into such files (1.12.2 and older). Before the
     * first level is made, in every dimension's data folder.
     */
    public static void adoptShared(Path world) {
        java.util.List<Path> folders = new java.util.ArrayList<>(java.util.List.of(world.resolve("data"), world.resolve("DIM-1/data"), world.resolve("DIM1/data")));
        dataFolders(world.resolve("dimensions"), folders);
        for (Path folder : folders) {
            if (!Files.isDirectory(folder)) continue;
            java.util.List<Path> files;
            try (var list = Files.list(folder)) {
                files = list.filter(f -> f.getFileName().toString().endsWith(".dat")).toList();
            } catch (java.io.IOException e) {
                LOG.warn("Could not look for legacy saved data in {} ({})", folder, e.toString());
                continue;
            }
            for (Path file : files) {
                String n = file.getFileName().toString(), name = n.substring(0, n.length() - 4);
                if (reserved(name) || !sharedWithModernMod(name) || !legacy(file)) continue;
                Path target = folder.resolve("legacy_" + n);
                if (Files.exists(target)) {
                    LOG.warn("Both {} and {} hold data of legacy mods in {}; the second is used, the first is left as it is", n, target.getFileName(), folder);
                    continue;
                }
                try {
                    Files.move(file, target);
                    LOG.info("Legacy saved data {} is {} now: a modern mod uses its name", n, target.getFileName());
                } catch (java.io.IOException e) {
                    LOG.error("Could not rename legacy saved data {}; a modern mod of the same name may write over it", file, e);
                }
            }
        }
    }

    private static void dataFolders(Path folder, java.util.List<Path> into) {
        if (!Files.isDirectory(folder)) return;
        try (var list = Files.list(folder)) {
            for (Path p : list.toList()) {
                String n = p.getFileName().toString();
                if (n.equals("region") || n.equals("entities") || n.equals("poi") || !Files.isDirectory(p)) continue;
                if (n.equals("data")) into.add(p);
                else dataFolders(p, into);
            }
        } catch (java.io.IOException e) {
            LOG.warn("Could not look for data folders in {} ({})", folder, e.toString());
        }
    }

    /** Whether the file holds legacy mods' data. */
    private static boolean legacy(Path file) {
        try {
            var root = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            var data = root.getCompound("data");
            return data.contains(LayerSavedData.OWNER) || data.contains(LayerSavedData.OTHERS) || !root.contains("DataVersion") && root.contains("data", net.minecraft.nbt.Tag.TAG_COMPOUND)
                    || unmarked(file.getFileName().toString(), data);
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * A file of a build up to 0.6.2, which put the legacy data under {@code data} alone and no mark beside it. Only for a name whose mod id is not in lower
     * case: those builds did not see that a modern mod has the same id and gave the legacy mod the plain name; for the others it was {@code legacy_} already.
     */
    private static boolean unmarked(String name, net.minecraft.nbt.CompoundTag data) {
        int end = 0;
        while (end < name.length() && name.charAt(end) != '_' && name.charAt(end) != '.' && name.charAt(end) != '-') end++;
        String token = name.substring(0, end);
        return !token.equals(token.toLowerCase(java.util.Locale.ROOT)) && data.size() == 1 && data.contains("data", net.minecraft.nbt.Tag.TAG_COMPOUND);
    }

    /** The folder a storage keeps its files in, or null. */
    static Path folder(DimensionDataStorage storage) throws IllegalAccessException {
        for (var f : DimensionDataStorage.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            Path folder = null;
            if (f.getType() == java.io.File.class) {
                f.setAccessible(true);
                folder = ((java.io.File) f.get(storage)).toPath();
            } else if (f.getType() == Path.class) {
                f.setAccessible(true);
                folder = (Path) f.get(storage);
            }
            if (folder != null) return folder;
        }
        return null;
    }

    /** Copies of one file of a mod's data: the first ones stay, the last is replaced. */
    static final int COPIES = 5;

    /**
     * {@link #keepCopy(Path)} for {@code <name>.dat} of a storage: the game takes a file it cannot read for a missing one. A mod that never reads its own data
     * gives another file at every start, so there are {@link #COPIES} copies at most; the oldest are kept, since the data was whole before the first failure.
     * After false the file must not be written.
     */
    public static boolean keepCopy(DimensionDataStorage storage, String name) {
        try {
            Path folder = folder(storage);
            return folder == null || keepCopy(folder.resolve(name + ".dat"), COPIES);
        } catch (Exception e) {
            LOG.error("Saved data {} could not be read, and its folder is not known: it is left as it is, and nothing new is saved there", name, e);
            return false;
        }
    }

    /** {@code task} without what it throws: the chain of saving tasks stops for good at one that does. */
    public static Runnable contained(Runnable task) {
        return () -> {
            try {
                task.run();
            } catch (Throwable t) {
                LOG.error("A task of saving the world's data failed; the ones after it go on", t);
            }
        };
    }

    /**
     * Puts a copy of a file of the layer's own, which could not be read, beside it ({@code <name>.damaged-<n>}) before something else is written there. A file
     * that fails at every start is copied once as long as it stays the same; no copy is ever replaced. True when there is no such file or a copy of it exists;
     * after false the file must not be written.
     */
    public static boolean keepCopy(Path file) {
        return keepCopy(file, Integer.MAX_VALUE);
    }

    private static boolean keepCopy(Path file, int most) {
        Path part = null;
        try {
            if (!Files.exists(file)) return true;
            String name = file.getFileName() + ".damaged-";
            int n = 1;
            while (n <= most && Files.exists(file.resolveSibling(name + n))) {
                if (Files.mismatch(file, file.resolveSibling(name + n)) == -1) return true;
                n++;
            }
            Path copy = file.resolveSibling(name + Math.min(n, most));
            part = file.resolveSibling(copy.getFileName() + ".part"); // half a copy must not stand for the file
            // the game lists this folder on another thread after each read, and fails when a file of it goes away meanwhile
            net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
            Files.copy(file, part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.move(part, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LOG.error("Saved data in {} could not be read. The old file is kept as {}", file, copy.getFileName());
            return true;
        } catch (java.io.IOException | RuntimeException e) {
            LOG.error("Saved data {} could not be read and no copy of it could be made: it is left as it is, and nothing new is saved there", file, e);
            try {
                if (part != null) Files.deleteIfExists(part);
            } catch (java.io.IOException again) {
                LOG.debug("{} stays", part, again);
            }
            return false;
        }
    }

    /** By storage: data that has no place in a file, because the one that is there could neither be read nor copied. */
    private static final java.util.Map<DimensionDataStorage, java.util.Map<String, net.minecraft.world.level.saveddata.SavedData>> UNSAVED = new java.util.WeakHashMap<>();

    /** New data where {@link DimensionDataStorage#get} found none, for a caller that holds it itself: without a copy of a file that could not be read it is not saved. */
    public static void put(DimensionDataStorage storage, String name, net.minecraft.world.level.saveddata.SavedData fresh) {
        if (keepCopy(storage, name)) storage.set(name, fresh);
    }

    /** {@link DimensionDataStorage#computeIfAbsent} for a file of the layer's own: one that cannot be read is copied before anything is saved there, or stays. */
    @SuppressWarnings("unchecked")
    public static <T extends net.minecraft.world.level.saveddata.SavedData> T open(DimensionDataStorage storage, net.minecraft.world.level.saveddata.SavedData.Factory<T> factory, String name) {
        T found = storage.get(factory, name);
        if (found != null) return found;
        synchronized (UNSAVED) {
            var unsaved = UNSAVED.get(storage);
            if (unsaved != null && unsaved.get(name) != null) return (T) unsaved.get(name);
            T fresh = factory.constructor().get();
            if (keepCopy(storage, name)) storage.set(name, fresh);
            else UNSAVED.computeIfAbsent(storage, s -> new java.util.HashMap<>()).put(name, fresh);
            return fresh;
        }
    }

    /** By storage: the names a mod asked for and did not get, each looked at once. */
    private static final java.util.Map<DimensionDataStorage, java.util.Set<String>> ASKED = new java.util.WeakHashMap<>();

    /**
     * {@link DimensionDataStorage#get} for a hosted mod, which makes new data and sets it when there is none: of a file that is there and could not be read a
     * copy is kept first.
     */
    public static <T extends net.minecraft.world.level.saveddata.SavedData> T get(DimensionDataStorage storage, net.minecraft.world.level.saveddata.SavedData.Factory<T> factory, String name) {
        T found = storage.get(factory, name);
        if (found != null) return found;
        synchronized (ASKED) {
            if (!ASKED.computeIfAbsent(storage, s -> new java.util.HashSet<>()).add(name)) return null;
        }
        keepCopy(storage, name);
        return null;
    }

    /**
     * Forge 1.12.2 kept the capabilities of a dimension in {@code data/capabilities.dat} (MapStorage.saveData: compressed, the data under {@code data},
     * nothing else), the name 1.20.1's mods use here too. A file without the game's {@code DataVersion} is taken for Forge's and copied to {@code own}, once: before
     * anything is read there, and before 1.20.1's mods write over it.
     */
    public static void adoptForgeCapabilities(DimensionDataStorage storage, String own) {
        try {
            Path folder = folder(storage);
            if (folder == null) return;
            Path file = folder.resolve("capabilities.dat"), target = folder.resolve(own + ".dat");
            if (!Files.exists(file) || Files.exists(target)) return;
            var root = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            if (root.contains("DataVersion") || !root.contains("data", net.minecraft.nbt.Tag.TAG_COMPOUND)) return;
            Path part = folder.resolve(own + ".dat.part");
            Files.copy(file, part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.move(part, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LOG.info("The world capabilities Forge 1.12.2 saved in {} are used", file);
        } catch (Exception e) {
            LOG.error("Could not look for the world capabilities of Forge 1.12.2", e);
        }
    }

    /** What {@code <name>.dat} holds under {@code data} when the original game wrote it (it has no {@code DataVersion}); else null. */
    static net.minecraft.nbt.CompoundTag originalData(DimensionDataStorage storage, String name) {
        try {
            Path folder = folder(storage);
            Path file = folder == null ? null : folder.resolve(name + ".dat");
            if (file == null || !Files.isRegularFile(file)) return null;
            var root = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            if (root.contains("DataVersion") || !root.contains("data", net.minecraft.nbt.Tag.TAG_COMPOUND)) return null;
            return root.getCompound("data");
        } catch (Exception e) {
            return null; // the storage fails on it too, and then a copy is kept
        }
    }

    /** The data of one of the game's maps as the original game wrote it, or null. */
    public static net.minecraft.nbt.CompoundTag originalMap(DimensionDataStorage storage, String name) {
        net.minecraft.nbt.CompoundTag own = originalData(storage, name);
        return own != null ? own : originalData(storage, ORIGINAL + name);
    }

    /** Before the names of files of the original game that are kept because the game writes its own under their names. */
    private static final String ORIGINAL = "legacyconnector_original_";

    /** Copies the original game's file of a map beside itself, once. */
    static void keepOriginalMap(DimensionDataStorage storage, String name) throws java.io.IOException, IllegalAccessException {
        Path folder = folder(storage), copy = folder.resolve(ORIGINAL + name + ".dat");
        if (Files.exists(copy)) return;
        Path part = folder.resolve(ORIGINAL + name + ".dat.part");
        Files.copy(folder.resolve(name + ".dat"), part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.move(part, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * The counters of the original game's {@code idcounts.dat} (not compressed, one number per key): mods number their data files with them, and counting
     * from 0 again would give a new backpack or map the file of an old one. Empty when there is no such file.
     */
    public static java.util.Map<String, Integer> originalCounts(DimensionDataStorage storage) {
        try {
            Path folder = storage == null ? null : folder(storage);
            if (folder == null) return new java.util.HashMap<>();
            var counts = originalCounts(folder.resolve("idcounts.dat"));
            return counts.isEmpty() ? originalCounts(folder.resolve(ORIGINAL_COUNTS)) : counts;
        } catch (IllegalAccessException e) {
            return new java.util.HashMap<>();
        }
    }

    /** The original game's counters, kept: the game writes its own file under that name with the next map, and knows no other counter than the maps'. */
    static final String ORIGINAL_COUNTS = ORIGINAL + "idcounts.dat";

    /** Copies the original game's {@code idcounts.dat} beside itself, once. */
    static void keepOriginalCounts(Path folder) throws java.io.IOException {
        Path file = folder.resolve("idcounts.dat"), copy = folder.resolve(ORIGINAL_COUNTS);
        if (Files.exists(copy) || originalCounts(file).isEmpty()) return;
        Path part = folder.resolve(ORIGINAL_COUNTS + ".part");
        Files.copy(file, part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.move(part, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static java.util.Map<String, Integer> originalCounts(Path file) {
        java.util.Map<String, Integer> out = new java.util.HashMap<>();
        try {
            if (!Files.isRegularFile(file)) return out;
            net.minecraft.nbt.CompoundTag root;
            try (var in = new java.io.DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(file)))) {
                root = net.minecraft.nbt.NbtIo.read(in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            }
            for (String key : root.getAllKeys()) {
                if (root.get(key) instanceof net.minecraft.nbt.NumericTag n) out.put(key, n.getAsInt());
            }
        } catch (Exception e) {
            // the game's own file is compressed: no counters of the original game then
        }
        return out;
    }

    private static final Set<Path> ADOPTED = ConcurrentHashMap.newKeySet();

    /**
     * The original game named the file after the mod's data, whatever the name was. Where {@link #file} answers another one (a space or another
     * character, a modern mod of the same name), the original's file is copied there once, so that a world from the original game keeps what the mod
     * saved. A file with the game's {@code DataVersion} is not the original's, and the game's own names are left alone.
     */
    public static void adoptOriginal(DimensionDataStorage storage, String name) {
        if (storage == null || name.isEmpty() || name.startsWith(".") || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) return;
        String own = file(name);
        if (own.equals(name) || reserved(name)) return;
        try {
            Path folder = folder(storage);
            // once per file: mods ask for data that was never saved every tick
            if (folder == null || !ADOPTED.add(folder.resolve(own))) return;
            Path source = folder.resolve(name + ".dat"), target = folder.resolve(own + ".dat");
            if (!Files.isRegularFile(source) || Files.exists(target)) return;
            var root = net.minecraft.nbt.NbtIo.readCompressed(source, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            if (root.contains("DataVersion") || !root.contains("data", net.minecraft.nbt.Tag.TAG_COMPOUND)) return;
            Path part = folder.resolve(own + ".dat.part");
            Files.copy(source, part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.move(part, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LOG.info("The saved data of the original world in {} is used as {}", source, target.getFileName());
        } catch (java.nio.file.InvalidPathException e) {
            // a name this system cannot hold as a file: there is no such file either
        } catch (Exception e) {
            LOG.error("Could not look for the original world's saved data {}", name, e);
        }
    }

    /**
     * A mod that names its data after a class of the game asked for it under the relocated name until mods were told the original ones
     * ({@code SavedNameKeys}): that file gets the name asked for now, if there is none of it yet. The original game's file of that name is no reason to stop:
     * in a world that came from it, it is from before the first start here, and the other has all that was played since. It is kept beside it
     * ({@code <name>.dat.original-<n>}). To be asked before {@link #adoptOriginal}, which puts the original's file in place where there is no other.
     */
    public static void adoptOlder(DimensionDataStorage storage, String name, String[] roots) {
        if (storage == null) return;
        for (String older : org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.older(name, roots)) {
            try {
                Path folder = folder(storage);
                if (folder == null) return;
                Path source = folder.resolve(file(storage, older) + ".dat"), target = folder.resolve(file(storage, name) + ".dat");
                if (!Files.isRegularFile(source)) continue;
                if (Files.exists(target)) {
                    if (NEWER.contains(target)) return; // mods ask for data they do not take every tick
                    if (!ofOriginal(target)) {
                        NEWER.add(target);
                        return;
                    }
                    keepOriginal(target);
                }
                // in one step: after a crash there is the one or the other under the name, never nothing
                Files.move(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                LOG.info("Legacy saved data {} is {} now", source.getFileName(), target.getFileName());
                return;
            } catch (Exception e) {
                LOG.error("Could not look for the saved data {} under its older name", name, e);
            }
        }
    }

    /** Files that are no original game's, though there is one of the older name too. */
    private static final Set<Path> NEWER = ConcurrentHashMap.newKeySet();

    /** Whether the original game wrote the file: it put no {@code DataVersion} in. */
    private static boolean ofOriginal(Path file) {
        try {
            var root = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            return !root.contains("DataVersion") && root.contains("data", net.minecraft.nbt.Tag.TAG_COMPOUND);
        } catch (java.io.IOException | RuntimeException e) {
            return false; // it cannot be told: it stays where it is
        }
    }

    /** Puts a copy of an original game's file beside it; one that is there already, from a start that was cut off, is enough. */
    private static void keepOriginal(Path file) throws java.io.IOException {
        int n = 1;
        for (Path copy; Files.exists(copy = file.resolveSibling(file.getFileName() + ".original-" + n)); n++) {
            if (Files.mismatch(file, copy) == -1) return;
        }
        Path part = file.resolveSibling(file.getFileName() + ".original.part"); // half a copy must not stand for the file
        Files.copy(file, part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.move(part, file.resolveSibling(file.getFileName() + ".original-" + n));
        LOG.info("The original game's {} is kept as {}.original-{}: a later one is used", file, file.getFileName(), n);
    }

    /**
     * Renames {@code legacy_<name>.dat} to {@code <name>.dat} in the data folder of {@code storage} (once per folder), for every
     * name {@link #file} would not prefix. A file that exists under the new name wins and the old one is left alone; a file that
     * cannot be renamed is skipped (logged once), and never fails the world load.
     */
    public static void migrate(DimensionDataStorage storage) {
        if (storage == null) return;
        try {
            Path folder = folder(storage);
            if (folder == null || !Files.isDirectory(folder) || !MIGRATED.add(folder.toAbsolutePath().normalize())) return;
            java.util.List<Path> candidates;
            try (var files = Files.list(folder)) {
                candidates = files.toList();
            }
            for (Path p : candidates) {
                String n = p.getFileName().toString();
                if (!n.startsWith("legacy_") || !n.endsWith(".dat")) continue;
                String name = n.substring("legacy_".length(), n.length() - 4);
                if (!file(name).equals(name)) continue; // would be prefixed anyway
                Path target = folder.resolve(name + ".dat");
                try {
                    if (Files.exists(target) && legacy(p) && !legacy(target)) {
                        // the modern mod that used the plain name is gone, its file is still there: no data for a legacy mod
                        KEPT.computeIfAbsent(folder.toAbsolutePath().normalize(), k -> ConcurrentHashMap.newKeySet()).add(name);
                        LOG.info("{} stays in use: {}.dat in {} is another mod's", n, name, folder);
                    } else if (Files.exists(target)) {
                        LOG.warn("Both {} and {}.dat exist in {}; the newer name is used, the old file is left as it is", n, name, folder);
                    } else {
                        Files.move(p, target);
                        LOG.info("Renamed legacy saved data {} to {}.dat", n, name);
                    }
                } catch (Exception e) {
                    LOG.warn("Could not rename legacy saved data {} to {}.dat ({}); the mod will not find it", n, name, e.toString());
                }
            }
        } catch (Exception | LinkageError e) {
            LOG.warn("Could not look for legacy saved data files to rename ({})", e.toString());
        }
    }
}
