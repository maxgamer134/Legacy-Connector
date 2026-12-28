package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mod subclasses of 1.20.1's {@code MapDecoration} (an open class then, a record now that the loader opens for them: a train station marker, a magic
 * map's landmark). 1.21.1 sends a decoration as its type holder and fields, so a subclass would reach the client as a plain record. Each subclass the
 * loader listed ({@link #RESOURCE}) gets 1.21.1 types of its own, one per legacy type ({@code legacyconnector:decoration/<class>/<type>}, registered in
 * the map decoration type registry); a subclass object stores its own type ({@code MapDecoration1201Mixin}), and the client turns a record of such a
 * type back into the subclass ({@link #clientSide}: allocated through the record's constructor, the subclass's own constructor and fields are not run).
 * A NeoForge renderer per type asks Forge's {@code render(int)} ({@code LegacyMapDecorationRenderers}).
 */
public final class MapDecorations1201 {
    /** The loader's list of subclasses, one binary class name per line. */
    public static final String RESOURCE = "META-INF/legacyconnector/map-decorations.txt";

    private MapDecorations1201() {}

    /** Own type id -> [class, legacy type]. */
    private static final Map<Identifier, Object[]> OWN = new ConcurrentHashMap<>();
    /** Class -> legacy type ordinal -> key of its own type. */
    private static final Map<Class<?>, ResourceKey<MapDecorationType>[]> KEYS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Constructor<?>> MAKERS = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ registration

    /** Extension constants (added by a mod's enum-extension mixin) to the key of the type registered for them. */
    private static final Map<LegacyMapDecorationType, ResourceKey<MapDecorationType>> EXTENSION_KEYS = new ConcurrentHashMap<>();
    private static final Map<Identifier, LegacyMapDecorationType> EXTENSIONS = new ConcurrentHashMap<>();

    /** The id of the type of an extension constant: {@code legacyconnector:extension/<constant name>}. */
    static Identifier extensionId(LegacyMapDecorationType t) {
        return Identifier.fromNamespaceAndPath("legacyconnector", "extension/" + t.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_"));
    }

    /** The registered holder of an extension constant's type, or null before the registration pass (or when the registry was already closed). */
    static Holder<MapDecorationType> extensionHolder(LegacyMapDecorationType t) {
        ResourceKey<MapDecorationType> key = EXTENSION_KEYS.get(t);
        if (key == null) return null;
        return BuiltInRegistries.MAP_DECORATION_TYPE.getHolder(key).map(h -> (Holder<MapDecorationType>) h).orElse(null);
    }

    /** The extension constant a type was registered for (the client's renderer registration), or null. */
    static LegacyMapDecorationType extensionOf(Identifier id) {
        return EXTENSIONS.get(id);
    }

    static Map<Identifier, LegacyMapDecorationType> extensions() {
        return EXTENSIONS;
    }

    @SuppressWarnings("unchecked")
    public static void register(net.neoforged.neoforge.registries.RegisterEvent e) {
        if (!e.getRegistryKey().equals(Registries.MAP_DECORATION_TYPE)) return;
        // the constants a mod added to the enum: loading the class runs the mod's mixin that grows it; each gets a type of its own
        for (LegacyMapDecorationType t : LegacyMapDecorationType.extensions()) {
            Identifier id = extensionId(t);
            e.register(Registries.MAP_DECORATION_TYPE, helper -> helper.register(id, t.extensionType(id)));
            EXTENSION_KEYS.put(t, ResourceKey.create(Registries.MAP_DECORATION_TYPE, id));
            EXTENSIONS.put(id, t);
        }
        for (String className : listed()) {
            Class<?> c = load(className);
            if (c == null || !MapDecoration.class.isAssignableFrom(c) || c == MapDecoration.class) continue;
            ResourceKey<MapDecorationType>[] keys = new ResourceKey[LegacyMapDecorationType.values().length];
            e.register(Registries.MAP_DECORATION_TYPE, helper -> {
                for (LegacyMapDecorationType t : LegacyMapDecorationType.values()) {
                    MapDecorationType vanilla;
                    try {
                        vanilla = t.holder().value();
                    } catch (IllegalStateException ex) {
                        continue;
                    }
                    Identifier id = idOf(c, t);
                    // a type of its own: the asset id differs, so it never equals the vanilla record (renderers are keyed by value); the renderer draws
                    // the vanilla icon when the mod does not draw
                    helper.register(id, new MapDecorationType(id, vanilla.showOnItemFrame(), vanilla.mapColor(), vanilla.explorationMapElement(), vanilla.trackCount()));
                    OWN.put(id, new Object[]{c, t});
                    keys[t.ordinal()] = ResourceKey.create(Registries.MAP_DECORATION_TYPE, id);
                }
            });
            KEYS.put(c, keys);
        }
    }

    private static Class<?> load(String className) {
        for (ClassLoader l : new ClassLoader[]{Thread.currentThread().getContextClassLoader(), MapDecorations1201.class.getClassLoader()}) {
            try {
                return Class.forName(className, false, l);
            } catch (ClassNotFoundException | LinkageError ex) {
                // the next loader
            }
        }
        return null;
    }

    static Identifier idOf(Class<?> c, LegacyMapDecorationType t) {
        String path = "decoration/" + c.getName().toLowerCase(Locale.ROOT).replace('$', '_').replace('.', '/') + "/" + t.name().toLowerCase(Locale.ROOT);
        return Identifier.fromNamespaceAndPath("legacyconnector", path.replaceAll("[^a-z0-9/._-]", "_"));
    }

    private static List<String> listed() {
        List<String> out = new ArrayList<>();
        for (net.neoforged.neoforgespi.language.IModFileInfo info : net.neoforged.fml.ModList.get().getModFiles()) {
            java.nio.file.Path p = info.getFile().findResource("META-INF", "legacyconnector", "map-decorations.txt");
            if (!java.nio.file.Files.isRegularFile(p)) continue;
            try {
                for (String line : java.nio.file.Files.readAllLines(p)) if (!line.isBlank() && !out.contains(line.trim())) out.add(line.trim());
            } catch (java.io.IOException | RuntimeException ex) {
                // a damaged list only loses its classes
            }
        }
        return out;
    }

    /** The registered types: id -> [class, legacy type]. */
    static Map<Identifier, Object[]> registered() {
        return OWN;
    }

    // ------------------------------------------------------------------ the record's type

    /** The type a decoration of this class stores ({@code MapDecoration}'s constructor): its own type for a listed subclass, else the one given. */
    public static Holder<MapDecorationType> ownType(Object self, Holder<MapDecorationType> type) {
        if (self == null || self.getClass() == MapDecoration.class || type == null || KEYS.isEmpty()) return type;
        ResourceKey<MapDecorationType>[] keys = KEYS.get(self.getClass());
        if (keys == null) return type;
        LegacyMapDecorationType legacy = legacyType(type);
        if (legacy == null || keys[legacy.ordinal()] == null) return type;
        Optional<Holder.Reference<MapDecorationType>> own = BuiltInRegistries.MAP_DECORATION_TYPE.getHolder(keys[legacy.ordinal()]);
        return own.isPresent() ? own.get() : type;
    }

    /** The legacy type of a holder: the one an own type was registered for, a vanilla constant's, or null. */
    public static LegacyMapDecorationType legacyType(Holder<MapDecorationType> type) {
        if (type == null) return null;
        Object[] own = type.unwrapKey().map(k -> OWN.get(k.location())).orElse(null);
        if (own != null) return (LegacyMapDecorationType) own[1];
        LegacyMapDecorationType added = type.unwrapKey().map(k -> EXTENSIONS.get(k.location())).orElse(null);
        if (added != null) return added;
        for (LegacyMapDecorationType t : LegacyMapDecorationType.values()) {
            if (t.isExtension()) continue;
            try {
                Holder<MapDecorationType> h = t.holder();
                if (h == type || h.equals(type) || h.unwrapKey().equals(type.unwrapKey())) return t;
            } catch (IllegalStateException e) {
                // a constant 1.21.1 does not have
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ client

    /** The decorations a client received ({@code MapItemSavedData.addClientSideDecorations}): records of an own type become their subclass. */
    public static List<MapDecoration> clientSide(List<MapDecoration> decorations) {
        if (decorations == null || OWN.isEmpty()) return decorations;
        List<MapDecoration> out = null;
        for (int i = 0; i < decorations.size(); i++) {
            MapDecoration d = decorations.get(i);
            MapDecoration rebuilt = rebuild(d);
            if (rebuilt != d) {
                if (out == null) out = new ArrayList<>(decorations);
                out.set(i, rebuilt);
            }
        }
        return out == null ? decorations : out;
    }

    static MapDecoration rebuild(MapDecoration d) {
        if (d == null || d.getClass() != MapDecoration.class) return d;
        Object[] own = d.type().unwrapKey().map(k -> OWN.get(k.location())).orElse(null);
        if (own == null) return d;
        try {
            Constructor<?> maker = MAKERS.computeIfAbsent((Class<?>) own[0], MapDecorations1201::maker);
            if (maker == null) return d;
            return (MapDecoration) maker.newInstance(d.type(), d.x(), d.y(), d.rot(), d.name());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return d;
        }
    }

    /** A constructor of the subclass that runs only the record's canonical constructor (as deserialization does). */
    private static Constructor<?> maker(Class<?> c) {
        try {
            Constructor<?> canonical = MapDecoration.class.getDeclaredConstructor(Holder.class, byte.class, byte.class, byte.class, Optional.class);
            Constructor<?> m = sun.reflect.ReflectionFactory.getReflectionFactory().newConstructorForSerialization(c, canonical);
            if (m != null) m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Name helper for legacy code that read the decoration's name (unused names stay empty). */
    static Optional<Component> name(Component c) {
        return Optional.ofNullable(c);
    }
}
