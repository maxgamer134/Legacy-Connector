package org.kylebeep.legacyconnector.core;

/**
 * Legacy Forge configs (1.7.10 and 1.12.2 shims): the default each scalar value had when the mod last read it, per config file ({@code .legacyconnector/config-defaults/}, beside
 * the game directory's other layer data; the mod's own file is untouched). Forge never updates a value once written, so a default a
 * mod computes at start (integration toggles from {@code Loader.isModLoaded}: Simply Jetpacks' Thermal Expansion packs) stayed what
 * the first start saw: a pack that added the other mod later, or started once while it failed, kept the integration off for good.
 * A value equal to the default it was written with was never changed by the player and follows the mod's current default; a value
 * the player edited is never touched. Files written before this existed have no record and are left alone. Only true/false values follow
 * (the toggles this is about): numeric defaults are often picked at start from free slots (enchantment and potion ids), and following them
 * would renumber ids that saved items and worlds hold.
 *
 * <p>Each Minecraft version the mods were written for has a record of its own ({@link #reader}): the 1.7.10 and the 1.12.2 jar of a mod may read the same file
 * with different defaults, and with one record a value the player chose was taken for untouched as soon as it was the other jar's default. A value that
 * differs from what the other version's jar has as its default does not follow either: it may be the player's. The records of
 * before (without a version in their name) do not say whose defaults they hold: they are left where they are and never read, so the first start with
 * records of their own changes no value and notes the defaults anew.
 */
public final class ConfigDefaults {
    private static final java.util.Map<String, ConfigDefaults> BY_FILE = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        // a mod saves its file only when a value changed: the defaults read from an unchanged file are recorded when the mods have loaded, those read later at exit
        Runtime.getRuntime().addShutdownHook(new Thread(() -> BY_FILE.values().forEach(ConfigDefaults::save), "LegacyConnector config defaults"));
    }
    private final java.nio.file.Path store;
    private final java.util.Properties values = new java.util.Properties();
    private volatile boolean dirty;
    /** What changed since the last {@link #save}. */
    private final java.util.Properties changed = new java.util.Properties();
    /** Whether this run has written the whole file; from then on only what changed is put at its end. */
    private boolean whole;
    private final java.util.Set<String> seen = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ConfigDefaults(java.nio.file.Path store) {
        this.store = store;
        if (java.nio.file.Files.isRegularFile(store)) {
            try (var in = java.nio.file.Files.newBufferedReader(store, java.nio.charset.StandardCharsets.UTF_8)) {
                values.load(in);
            } catch (java.io.IOException | IllegalArgumentException e) {
                values.clear();
            }
        }
    }

    /**
     * The Minecraft version the code that opens a config file now was written for (1.10.2 for a jar the 1.12.2 shim hosts): that of the nearest translated jar
     * on the stack, else of the mod whose lifecycle step runs, else {@code host}, the shim's own.
     */
    public static String reader(String host) {
        String caller = org.kylebeep.legacyconnector.util.LegacyCallers.callerWrittenFor();
        if (!caller.isEmpty()) return caller;
        LegacyModRecord running = LegacyLifecycle.running();
        return running != null ? running.minecraftVersion() : host;
    }

    private static ConfigDefaults of(java.io.File file, String version) {
        String path = file.getAbsoluteFile().toPath().normalize().toString();
        return BY_FILE.computeIfAbsent(version + " " + path, k -> {
            String name = file.getName().replaceAll("[^A-Za-z0-9._-]", "_") + "-" + Integer.toHexString(path.hashCode()) + "-" + version.replaceAll("[^A-Za-z0-9._-]", "_")
                    + ".properties";
            return new ConfigDefaults(java.nio.file.Path.of(System.getProperty("user.dir"), ".legacyconnector", "config-defaults", name));
        });
    }

    /**
     * Whether the jar of another Minecraft version has read this value of the file with a default that differs from it: then the player (or that jar)
     * may have chosen it, though it is the default of this version's jar.
     */
    private boolean otherDefault(java.io.File file, String category, String key, String current) {
        String own = store.getFileName().toString(), name = own.substring(0, own.lastIndexOf('-') + 1), end = ".properties";
        java.io.File[] records = store.getParent().toFile().listFiles((dir, n) -> n.startsWith(name) && n.endsWith(end) && !n.equals(own));
        if (records == null) return false;
        for (java.io.File r : records) {
            String other = of(file, r.getName().substring(name.length(), r.getName().length() - end.length())).get(category, key);
            if (other != null && !other.equals(current)) return true;
        }
        return false;
    }

    private synchronized String get(String category, String key) {
        return values.getProperty(category.toLowerCase(java.util.Locale.ROOT) + "/" + key);
    }

    private synchronized void put(String category, String key, String value) {
        String name = category.toLowerCase(java.util.Locale.ROOT) + "/" + key;
        if (value.equals(values.setProperty(name, value))) return;
        changed.setProperty(name, value);
        dirty = true;
    }

    /**
     * Written with the config file: the record says which default the values on disk were written with. A mod may save its file after every single value
     * (one with thousands of them was seen): writing the whole record each time grows with the square of their number. Of a name that stands in a file twice the last one counts.
     */
    private synchronized void save() {
        if (!dirty) return;
        try {
            java.nio.file.Files.createDirectories(store.getParent());
            if (whole && java.nio.file.Files.isRegularFile(store)) {
                try (var out = java.nio.file.Files.newBufferedWriter(store, java.nio.charset.StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND)) {
                    changed.store(out, null);
                }
            } else {
                try (var out = java.nio.file.Files.newBufferedWriter(store, java.nio.charset.StandardCharsets.UTF_8)) {
                    values.store(out, "Legacy Connector: defaults the config values were written with");
                }
                whole = true;
            }
            changed.clear();
            dirty = false;
        } catch (java.io.IOException e) {
            whole = false; // a line may have been cut off: the next one writes them all
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Config").debug("Could not record config defaults in {}", store, e);
        }
    }

    /**
     * Called when a mod reads {@code category.key} with {@code defaultValue} from a loaded file holding {@code current}: returns the value the
     * property should take instead (the current default, for a value never changed from the default it was written with), or null to keep it.
     * {@code version} is the {@link #reader} of the file.
     */
    public static String follow(java.io.File file, String version, String category, String key, String current, String defaultValue) {
        if (file == null || defaultValue == null) return null;
        ConfigDefaults d = of(file, version);
        // only the first read of a key in a run counts: a mod that reads it again with another default (two config classes for one key)
        // keeps what the first read made, as Forge's value did
        if (!d.seen.add(category.toLowerCase(java.util.Locale.ROOT) + "/" + key)) return null;
        String written = d.get(category, key);
        d.put(category, key, defaultValue);
        if (written == null || !written.equals(current) || written.equals(defaultValue) || d.otherDefault(file, category, key, current)) return null;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Config").info("{}: {}.{} was never changed from its old default {}: now the mod's current default {}",
                file.getName(), category, key, written, defaultValue);
        return defaultValue;
    }

    /** A key the file did not have, written with its default. */
    public static void created(java.io.File file, String version, String category, String key, String defaultValue) {
        if (file == null || defaultValue == null) return;
        ConfigDefaults d = of(file, version);
        if (d.seen.add(category.toLowerCase(java.util.Locale.ROOT) + "/" + key)) d.put(category, key, defaultValue);
    }

    /** All mods have loaded: what they read is on the disk from now on, whatever becomes of the game. */
    public static void loaded() {
        BY_FILE.values().forEach(ConfigDefaults::save);
    }

    /** The config file was saved: the defaults recorded so far are the ones its values were written with. */
    public static void saved(java.io.File file, String version) {
        if (file != null) of(file, version).save();
    }
}
