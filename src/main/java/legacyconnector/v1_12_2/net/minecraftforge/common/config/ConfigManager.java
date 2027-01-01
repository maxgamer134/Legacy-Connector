package legacyconnector.v1_12_2.net.minecraftforge.common.config;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Fills the static fields of {@link Config} classes from the mod's config file (and writes the defaults back). */
public final class ConfigManager {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Config");
    /**
     * Forge's own name and type for the {@link Config} classes per mod id: libraries reach it by reflection to register a config class after
     * the scan (a config library that mods call from their config class' static initializer), with sets of their own.
     */
    private static final Map<String, java.util.Set<Class<?>>> MOD_CONFIG_CLASSES = new ConcurrentHashMap<>();
    private static final Map<String, Configuration> FILES = new ConcurrentHashMap<>();
    /** Forge's table of loaded config files by absolute path (First Aid reads it by reflection). */
    private static final Map<String, Configuration> CONFIGS = new ConcurrentHashMap<>();
    private static File configDir = new File("config");

    private ConfigManager() {}

    /** The config directory (set by the platform). */
    public static void mcc$configDir(File dir) {
        configDir = dir;
    }

    /** The mod ids the mods' {@link Config} annotations name, whether the class can be loaded or not (the keys of Forge's {@code asm_data}). */
    private static final java.util.Set<String> DECLARED = ConcurrentHashMap.newKeySet();

    /** Forge read the annotations of all mods before it made the first one: a mod asks for another's (or its own) while it is constructed. */
    public static void mcc$declare(String modid) {
        if (modid != null) DECLARED.add(modid);
    }

    /** Whether a class with {@link Config} names this mod. */
    public static boolean hasConfigForMod(String modid) {
        return modid != null && DECLARED.contains(modid);
    }

    /** A class annotated with {@link Config}, found while scanning the mod. */
    public static void mcc$register(Class<?> cls) {
        Config c = cls.getAnnotation(Config.class);
        if (c == null) return;
        mcc$declare(c.modid());
        MOD_CONFIG_CLASSES.computeIfAbsent(c.modid(), k -> java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>())).add(cls);
    }

    public static void sync(String modid, Config.Type type) {
        for (Class<?> cls : classesOf(modid)) {
            Config c = cls.getAnnotation(Config.class);
            if (c == null || c.type() != type) continue;
            try {
                String name = c.name().isEmpty() ? modid : c.name();
                Configuration cfg = FILES.computeIfAbsent(modid + "/" + name, k -> {
                    File file = new File(configDir, name + ".cfg");
                    Configuration created = new Configuration(file, null, false, cls);
                    CONFIGS.put(file.getAbsolutePath(), created);
                    return created;
                });
                walk(cfg, cls, modid, c.category(), false, null);
                cfg.save();
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not sync the config of {}: {}", cls.getName(), e.toString());
            }
        }
    }

    /** Reads the mod's {@link Config} classes of that type from their files (as {@link #sync}; missing values are written back). */
    public static void load(String modid, Config.Type type) {
        sync(modid, type);
    }

    /** The configuration file a mod's {@link Config} class of that name is kept in (created and synced on first use). */
    public static Configuration getConfiguration(String modid, String name) {
        String file = name == null || name.isEmpty() ? modid : name;
        Configuration cfg = FILES.get(modid + "/" + file);
        if (cfg == null) {
            sync(modid, Config.Type.INSTANCE);
            cfg = FILES.computeIfAbsent(modid + "/" + file, k -> new Configuration(new File(configDir, file + ".cfg")));
        }
        return cfg;
    }

    /** The categories of a mod's {@link Config} classes in their config files (what Forge's config GUI lists for the mod). */
    public static List<ConfigCategory> mcc$categories(String modid) {
        List<ConfigCategory> out = new ArrayList<>();
        for (Class<?> cls : classesOf(modid)) {
            Config c = cls.getAnnotation(Config.class);
            if (c == null) continue;
            String name = c.name().isEmpty() ? modid : c.name();
            Configuration cfg = FILES.get(modid + "/" + name);
            if (cfg == null) continue;
            if (c.category().isEmpty()) {
                for (String categoryName : cfg.getCategoryNames()) {
                    ConfigCategory category = cfg.getCategory(categoryName);
                    if (!category.isChild() && !out.contains(category)) out.add(category);
                }
            } else if (cfg.hasCategory(c.category())) {
                ConfigCategory category = cfg.getCategory(c.category());
                if (!out.contains(category)) out.add(category);
            }
        }
        return out;
    }

    public static Class<?>[] getModConfigClasses(String modid) {
        return classesOf(modid).toArray(new Class<?>[0]);
    }

    /** A copy of the mod's config classes (the set may be one a library put there, and may change while it is read). */
    private static List<Class<?>> classesOf(String modid) {
        java.util.Set<Class<?>> set = MOD_CONFIG_CLASSES.get(modid);
        if (set == null) return List.of();
        synchronized (set) {
            return new ArrayList<>(set);
        }
    }

    private static String nameOf(Field f) {
        Config.Name n = f.getAnnotation(Config.Name.class);
        return n != null ? n.value() : f.getName();
    }

    private static boolean isCategoryObject(Class<?> type) {
        return !type.isPrimitive() && !type.isArray() && !type.isEnum() && !Map.class.isAssignableFrom(type) && !type.getName().startsWith("java.");
    }

    /**
     * Forge 1.12's own private worker, which mods reach by reflection to sync a config class into a file of their choice (ConfigAnytime):
     * {@code instance} is the category object (null for the static fields of {@code cls}). Options are read and written through {@link FieldWrapper}, an
     * object is a category of its own with its fields in it.
     */
    private static void sync(Configuration cfg, Class<?> cls, String modid, String category, boolean loading, Object instance) {
        if (cfg == null || cls == null) return;
        try {
            walk(cfg, cls, modid, category, loading, instance);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not sync the config of {}: {}", cls.getName(), e.toString());
        }
        if (cfg.hasChanged()) cfg.save();
    }

    /** A field that cannot be synced is reported and left out; Forge ended the game there. */
    private static void walk(Configuration cfg, Class<?> cls, String modid, String category, boolean loading, Object instance) {
        String cat = category == null ? "" : category;
        if (instance != null && !cat.isEmpty()) cfg.getCategory(cat); // it exists even when it only holds sub-objects (EpicFight's custom_weaponry)
        for (Field f : Declared.fields(cls)) {
            int mod = f.getModifiers();
            // an enum's own constants are no options (a config class nests the enum its option fields take)
            if (!Modifier.isPublic(mod) || Modifier.isStatic(mod) != (instance == null) || f.isEnumConstant() || f.isSynthetic() || f.isAnnotationPresent(Config.Ignore.class)) continue;
            try {
                f.setAccessible(true);
                Config.Comment comment = f.getAnnotation(Config.Comment.class);
                String text = comment == null ? null : String.join("\n", comment.value());
                Config.LangKey named = f.getAnnotation(Config.LangKey.class);
                String langKey = named != null ? named.value() : modid + "." + (cat.isEmpty() ? "" : cat + ".") + f.getName().toLowerCase(Locale.ENGLISH);
                boolean mcRestart = f.isAnnotationPresent(Config.RequiresMcRestart.class), worldRestart = f.isAnnotationPresent(Config.RequiresWorldRestart.class);
                if (FieldWrapper.hasWrapperFor(f)) {
                    // a constant that is no map has no value to read back
                    if (Modifier.isStatic(mod) && Modifier.isFinal(mod) && !Map.class.isAssignableFrom(f.getType())) continue;
                    IFieldWrapper wrapper = option(f, instance, cat.toLowerCase(Locale.ENGLISH));
                    if (syncOption(cfg, wrapper, f, instance == null ? cls : instance) || loading) {
                        wrapper.setupConfiguration(cfg, text, langKey, mcRestart, worldRestart, f.isAnnotationPresent(Config.SlidingOption.class));
                    }
                } else if (isCategoryObject(f.getType())) {
                    Object holder = f.get(instance);
                    if (holder == null && f.getType() == cls) continue; // its static fields are the ones being read
                    String sub = (cat.isEmpty() ? "" : cat + ".") + nameOf(f).toLowerCase(Locale.ENGLISH);
                    ConfigCategory own = cfg.getCategory(sub);
                    own.setComment(text);
                    own.setLanguageKey(langKey);
                    own.setRequiresMcRestart(mcRestart);
                    own.setRequiresWorldRestart(worldRestart);
                    walk(cfg, f.getType(), modid, sub, loading, holder);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Could not sync the config field {}: {}", f, e.toString());
            }
        }
    }

    /** The accessor of an option; one that holds nothing gets the empty value of its type (Forge failed there). */
    private static IFieldWrapper option(Field f, Object instance, String category) throws IllegalAccessException {
        Class<?> t = f.getType();
        if (f.get(instance) == null) {
            if (t == String.class) f.set(instance, "");
            else if (t.isArray()) f.set(instance, java.lang.reflect.Array.newInstance(t.getComponentType(), 0));
            else if (t.isEnum()) f.set(instance, t.getEnumConstants()[0]);
        }
        return FieldWrapper.get(instance, f, category);
    }

    /**
     * What each option held after the last sync, by owner (class or instance), field and key: tells one the mod changed since. Forge 1.12 read the file
     * into the fields only the first time; a later sync wrote the fields back, so a mod that sets a field (Traveler's Backpack's "show the warning once")
     * and then syncs keeps its value. An option that did not change is read again here, so edits in the config screen reach the fields.
     */
    private static final Map<String, Object> LAST = new ConcurrentHashMap<>();

    /** Reads and writes one option (each entry of a map); true the first time. */
    private static boolean syncOption(Configuration cfg, IFieldWrapper wrapper, Field f, Object owner) {
        ITypeAdapter adapter = wrapper.getTypeAdapter();
        String category = wrapper.getCategory(), known = (owner instanceof Class<?> c ? c.getName() : String.valueOf(System.identityHashCode(owner))) + "#" + f.getName();
        boolean map = Map.class.isAssignableFrom(f.getType()), first = !LAST.containsKey(known);
        boolean toggle = !map && !adapter.isArrayAdapter() && adapter.getType() == Property.Type.BOOLEAN;
        for (String key : wrapper.getKeys()) {
            Object now = wrapper.getValue(key), before = LAST.get(known + "#" + key);
            ConfigCategory entries = cfg.getCategory(category);
            Property held = entries.get(key.substring(category.length() + 1)), property = property(entries, key.substring(category.length() + 1), adapter);
            boolean existed = held != null && held.isList() == property.isList();
            boolean changed = !first && !java.util.Objects.deepEquals(before, now);
            if (first || !existed) adapter.setDefaultValue(property, now);
            if (!existed || changed) {
                adapter.setValue(property, now);
                if (toggle && !existed) cfg.mcc$defaultWritten(category, property.getName(), String.valueOf(now));
            } else {
                if (toggle) cfg.mcc$followDefault(category, property.getName(), property, String.valueOf(now));
                read(wrapper, key, property, f);
            }
            LAST.put(known + "#" + key, copy(wrapper.getValue(key)));
        }
        if (map) {
            // entries the player added to the file
            ConfigCategory entries = cfg.getCategory(category);
            for (String name : new ArrayList<>(entries.keySet())) {
                String key = category + "." + name;
                if (wrapper.hasKey(key)) continue;
                read(wrapper, key, property(entries, name, adapter), f);
                LAST.put(known + "#" + key, copy(wrapper.getValue(key)));
            }
        }
        LAST.put(known, Boolean.TRUE);
        return first;
    }

    /** The property for an option, made or made anew when the file has a single value for a list (or the other way round). */
    private static Property property(ConfigCategory category, String name, ITypeAdapter adapter) {
        Property present = category.get(name);
        if (present != null && present.isList() == adapter.isArrayAdapter()) {
            // files of earlier builds have a long as a fraction
            if (present.isList() || adapter.getType() != Property.Type.INTEGER || present.getType() != Property.Type.DOUBLE) return present;
            Property whole = new Property(name, Long.toString((long) present.getDouble()), Property.Type.INTEGER);
            category.put(name, whole);
            return whole;
        }
        Property made = adapter.isArrayAdapter() ? new Property(name, new String[0], adapter.getType()) : new Property(name, (String) null, adapter.getType());
        category.put(name, made);
        return made;
    }

    private static void read(IFieldWrapper wrapper, String key, Property property, Field f) {
        Object value = wrapper.getTypeAdapter().getValue(property);
        if (f.getType().isEnum()) {
            String name = constant(f.getType(), String.valueOf(value));
            if (name == null) {
                LOG.warn("The config option {} has no value {}: it stays {}", key, value, wrapper.getValue(key));
                return;
            }
            value = name;
        }
        wrapper.setValue(key, value);
    }

    /** The constant a text of the file names; earlier builds wrote its {@code toString()} and read it in any case. */
    private static String constant(Class<?> type, String text) {
        for (Object c : type.getEnumConstants()) if (((Enum<?>) c).name().equals(text)) return text;
        for (Object c : type.getEnumConstants()) if (c.toString().equalsIgnoreCase(text) || ((Enum<?>) c).name().equalsIgnoreCase(text)) return ((Enum<?>) c).name();
        return null;
    }

    private static Object copy(Object v) {
        if (v == null) return "";
        if (!v.getClass().isArray()) return v;
        int n = java.lang.reflect.Array.getLength(v);
        Object out = java.lang.reflect.Array.newInstance(v.getClass().getComponentType(), n);
        System.arraycopy(v, 0, out, 0, n);
        return out;
    }
}
