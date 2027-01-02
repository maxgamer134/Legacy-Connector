package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The forward stages' access rows of game fields that 1.21.1 no longer has, read so that a REFLECTIVE access by name answers as a direct one does.
 * A mod that reads {@code SpawnEggItem.color1} directly is sent to a helper by the row {@code $get$color1} of {@code mc-calls.tsv}; the same mod
 * looking the field up by name ({@code ObfuscationReflectionHelper.findField}, {@code getPrivateValue}) found nothing, and the lookup failed, often in a
 * class initializer. Rows taken:
 * <ul>
 *   <li>{@code mc-calls.tsv} {@code owner $get$name ()T helper method [desc]} and {@code $set$name (T)V}: a static helper that takes the object the
 *   field was read of first (an instance field) or nothing (a static field); {@code $put$name (T)V}, the row of a static field's writes, likewise;</li>
 *   <li>{@code mc-fields.tsv} {@code owner name desc - none Helper.method}: a static field whose value a helper without arguments produces.</li>
 * </ul>
 * A row names its owner as its stage's source version named the class (1.21.1 keeps most of these names); a lookup matches the class asked for or one
 * of its super classes. Only fields the game class does not have come here: a lookup that finds a real field never asks.
 */
public final class FieldAccessRows1201 {
    /** Each forward stage's table directory and helper package (the loader's {@code ForwardStage.ALL}; {@code FieldAccessRows1201Test} compares). */
    static final List<String[]> STAGES = List.of(
            new String[] {"1.13.2", "org.kylebeep.legacyconnector.v1_13_2.migrate."},
            new String[] {"1.14.4", "org.kylebeep.legacyconnector.v1_14_4.migrate."},
            new String[] {"1.15.2", "org.kylebeep.legacyconnector.v1_15_2.migrate."},
            new String[] {"fabric-1.16.5", "org.kylebeep.legacyconnector.fabric.v1_16_5."},
            new String[] {"1.16.1", "org.kylebeep.legacyconnector.v1_16_1.migrate."},
            new String[] {"1.16.5", "org.kylebeep.legacyconnector.v1_16_5.migrate."},
            new String[] {"1.17.1", "org.kylebeep.legacyconnector.v1_17_1.migrate."},
            new String[] {"1.18.1", "org.kylebeep.legacyconnector.v1_18_1.migrate."},
            new String[] {"fabric-1.18.2", "org.kylebeep.legacyconnector.fabric.v1_18_2."},
            new String[] {"1.18.2", "org.kylebeep.legacyconnector.v1_18_2.migrate."},
            new String[] {"fabric-1.19.2", "org.kylebeep.legacyconnector.fabric.v1_19_2."},
            new String[] {"1.19.2", "org.kylebeep.legacyconnector.v1_19_2.migrate."},
            new String[] {"1.19.3", "org.kylebeep.legacyconnector.v1_19_2.migrate."},
            new String[] {"1.19.4", "org.kylebeep.legacyconnector.v1_19_2.migrate."},
            new String[] {"fabric-1.20.1", "org.kylebeep.legacyconnector.fabric.v1_20_1."},
            new String[] {"1.20.1", "org.kylebeep.legacyconnector.v1_20_1.migrate."},
            new String[] {"1.20.2", "org.kylebeep.legacyconnector.v1_20_1.migrate."},
            new String[] {"1.20.3", "org.kylebeep.legacyconnector.v1_20_1.migrate."},
            new String[] {"1.20.4", "org.kylebeep.legacyconnector.v1_20_1.migrate."},
            new String[] {"1.20.5", "org.kylebeep.legacyconnector.v1_20_1.migrate."},
            new String[] {"1.20.6", "org.kylebeep.legacyconnector.v1_20_1.migrate."});

    /** The last stage whose Forge had {@code ForgeRegistryEntry}; its members are rows on {@code Object}. */
    static final int LAST_REGISTRY_ENTRIES = stageOf("1.18.2");

    /** A field's helpers: class and method names, and the method descriptor when the row gives one (null: by name and argument count). */
    record Row(String owner, String getterClass, String getter, String getterDesc, String setterClass, String setter, String setterDesc, String oldType) {
        Row(String owner, String getterClass, String getter, String getterDesc, String setterClass, String setter, String setterDesc) {
            this(owner, getterClass, getter, getterDesc, setterClass, setter, setterDesc, null);
        }

        /** {@code type}: the descriptor of the field in the stage's version, or null when the row does not say. */
        Row withGetter(String c, String m, String d, String type) {
            return getter != null ? this : new Row(owner, c, m, d, setterClass, setter, setterDesc, type);
        }

        Row withSetter(String c, String m, String d) {
            return setter != null ? this : new Row(owner, getterClass, getter, getterDesc, c, m, d, oldType);
        }
    }

    /** How a reflective access reaches the field's helpers; {@code instance}: the helpers take the object the field belongs to first. */
    public record Accessor(String field, MethodHandle getter, MethodHandle setter, boolean instance) {
        /** The field's name in its class. */
        public String name() {
            return field.substring(field.lastIndexOf('.') + 1);
        }

        /** The type the helpers give the field. */
        public Class<?> type() {
            return getter != null ? getter.type().returnType() : setter.type().lastParameterType();
        }

        public Object get(Object target) {
            if (getter == null) throw new IllegalStateException("Legacy Connector: " + field + " cannot be read (no helper)");
            try {
                return instance ? getter.invokeWithArguments(target) : getter.invokeWithArguments();
            } catch (Throwable e) {
                throw new IllegalStateException("Legacy Connector: reading " + field, e);
            }
        }

        public void set(Object target, Object value) {
            // a field the layer only answers reads of: a 1.21.1 game has nothing a write could change (as for the stand-ins of ReflectedFields1165)
            if (setter == null) return;
            try {
                if (instance) setter.invokeWithArguments(target, value);
                else setter.invokeWithArguments(value);
            } catch (Throwable e) {
                throw new IllegalStateException("Legacy Connector: writing " + field, e);
            }
        }
    }

    /** The helper package of {@code mc-fields.tsv} rows of every stage: the last stage's ({@code Mc1201Tables.HELPER_PACKAGE}). */
    static final String FIELD_HELPERS = "org.kylebeep.legacyconnector.v1_20_1.migrate.";

    /** Fields that kept their erased type while their elements changed: the type says nothing, the caller's version decides (the loader's {@code Mixin1201.REKEYED_FIELDS}).
     * Also fields 1.21.1 kept but no longer reads ({@code DimensionSpecialEffects.EFFECTS}): what a mod puts there must reach what the game asks now. */
    static final java.util.Set<String> REKEYED = java.util.Set.of("net/minecraft/server/level/ChunkMap$TrackedEntity.seenBy",
            "net/minecraft/client/Camera.rotation", "net/minecraft/client/Camera.xRot", "net/minecraft/client/Camera.yRot", // another frame, and the view's source
            "net/minecraft/client/renderer/entity/EntityRenderDispatcher.cameraOrientation",
            "net/minecraft/client/renderer/MultiBufferSource$BufferSource.fixedBuffers",
            "net/minecraft/client/renderer/DimensionSpecialEffects.EFFECTS",
            "net/minecraft/client/color/block/BlockColors.blockColors",
            "net/minecraft/client/color/item/ItemColors.itemColors",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.recipes",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.craftable",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.fitsDimensions",
            "net/minecraft/client/gui/screens/recipebook/RecipeCollection.known",
            "net/minecraft/client/renderer/entity/EntityRenderDispatcher.renderers",
            "net/minecraft/client/renderer/entity/EntityRenderDispatcher.playerRenderers",
            "net/minecraft/client/renderer/texture/TextureAtlas.animatedTextures",
            "net/minecraft/client/gui/components/ChatComponent.trimmedMessages",
            "net/minecraft/client/resources/model/ModelManager.bakedRegistry",
            "net/minecraft/client/resources/model/ModelBakery.topLevelModels",
            "net/minecraft/world/entity/LivingEntity.activeEffects",
            "net/minecraft/world/entity/ai/attributes/AttributeSupplier.instances",
            "net/minecraft/world/level/biome/BiomeGenerationSettings.features",
            "net/minecraft/world/item/HoeItem.TILLABLES"); // block to state up to 1.16.5; its accessors go by the mc-fields and $put$ rows

    private static volatile Map<String, Row[]> rows;
    private static final Map<String, java.util.Optional<Accessor>> ACCESSORS = new java.util.concurrent.ConcurrentHashMap<>();

    private FieldAccessRows1201() {}

    /**
     * The accessor of {@code owner.name} (or a super class's field of that name) from the access rows, or null when no row names it. A field whose
     * old type differs between versions (1.16's {@code ItemPredicate.tag}, an {@code ITag}; 1.20.1's, a {@code TagKey}) has a row per stage: the
     * caller gets the row of the first stage from its own version on, the one its direct access of the field goes through.
     */
    public static Accessor find(Class<?> owner, String name) {
        return find(owner, name, callerStage());
    }

    /** The accessor of a public field of {@code ForgeRegistryEntry} ({@code delegate}), looked up on a class that extended it in the caller's version; else null. */
    public static Accessor ofRegistryEntry(Class<?> owner, String name) {
        int stage = callerStage();
        if (stage > LAST_REGISTRY_ENTRIES || !rows().containsKey("java/lang/Object." + name)
                || !org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryEntryClasses1182.isEntry(owner)) return null;
        String key = "java/lang/Object." + name;
        Row row = rows().get(key)[LAST_REGISTRY_ENTRIES];
        return row == null ? null : ACCESSORS.computeIfAbsent(key, k -> java.util.Optional.ofNullable(accessor(key, row))).orElse(null);
    }

    static Accessor find(Class<?> owner, String name, int fromStage) {
        if (owner == null || name == null) return null;
        for (Class<?> c : withSupers(owner)) {
            String key = c.getName().replace('.', '/') + "." + name;
            Row[] staged = rows().get(key);
            if (staged == null) continue;
            int stage = Math.max(0, Math.min(fromStage, staged.length - 1));
            while (stage < staged.length && staged[stage] == null) stage++;
            // no row from the caller's stage on: an earlier stage's is the nearest the layer has
            if (stage == staged.length) for (stage = staged.length - 1; stage > 0 && staged[stage] == null; stage--) { }
            Row row = staged[stage];
            if (row == null) continue;
            return ACCESSORS.computeIfAbsent(key + "#" + stage, k -> java.util.Optional.ofNullable(accessor(key, row))).orElse(null);
        }
        return null;
    }

    /**
     * The accessor of a field 1.21.1 still has by that name but with another type ({@code ItemOverrides.overrides}, a list in 1.16, an array now;
     * {@code ModelPart.children}, a list, a map now), when a row of the calling mod's stage or a later one answers it in the old type: the mod casts what
     * it reads to that type. Null when the field's value still fits the old type, when no translated mod asks, and for primitive fields (reflection
     * converts those, or the mod fails as it would have) unless they are {@link #REKEYED}.
     */
    public static Accessor retyped(java.lang.reflect.Field real) {
        if (!gameField(real)) return null;
        String version = callerVersion();
        return version.isEmpty() ? null : retyped(real, stageOf(version));
    }

    /** Whether a row names this very field: the cheap question every successful lookup asks first. */
    public static boolean gameField(java.lang.reflect.Field real) {
        String owner = real.getDeclaringClass().getName();
        return (owner.startsWith("net.minecraft.") || owner.startsWith("com.mojang.blaze3d.")) && rows().containsKey(owner.replace('.', '/') + "." + real.getName());
    }

    static Accessor retyped(java.lang.reflect.Field real, int fromStage) {
        String key = real.getDeclaringClass().getName().replace('.', '/') + "." + real.getName();
        Row[] staged = rows().get(key);
        if (staged == null || real.getType().isPrimitive() && !REKEYED.contains(key)) return null;
        for (int stage = fromStage; stage < staged.length; stage++) {
            Row row = staged[stage];
            if (row == null) continue;
            // a REKEYED field's type says nothing (and the row of a static field, from mc-fields.tsv, carries none)
            if (row.getter == null || !REKEYED.contains(key) && (row.oldType == null || row.oldType.length() == 1 || fits(real.getType(), row.oldType))) return null;
            // loot lists that were arrays: Early1201.fieldGet/fieldSet convert those on the real field, by what the calling mod's Forge had there
            if (row.oldType != null && row.oldType.startsWith("[") && real.getType() == List.class && row.owner.startsWith("net/minecraft/world/level/storage/loot/")) return null;
            Accessor a = ACCESSORS.computeIfAbsent(key + "#" + stage, k -> java.util.Optional.ofNullable(accessor(key, row))).orElse(null);
            return a == null || a.getter() == null ? null : a;
        }
        return null;
    }

    /** Whether a value of {@code type} is one of the class {@code desc} names; by name, so no game class loads here. */
    static boolean fits(Class<?> type, String desc) {
        if (desc.startsWith("[")) return type.isArray() && (type.descriptorString().equals(desc) || !type.getComponentType().isPrimitive() && desc.length() > 2
                && fits(type.getComponentType(), desc.substring(1)));
        String name = desc.substring(1, desc.length() - 1).replace('/', '.');
        if (name.equals("java.lang.Object")) return true;
        for (Class<?> c : withSupers(type)) if (c.getName().equals(name)) return true;
        return false;
    }

    /** The class, its super classes, then the interfaces of all of them (a 1.16 class that became an interface plus an implementation keeps its row on the interface). */
    static List<Class<?>> withSupers(Class<?> owner) {
        List<Class<?>> out = new java.util.ArrayList<>();
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) out.add(c);
        for (int i = 0; i < out.size(); i++) {
            for (Class<?> itf : out.get(i).getInterfaces()) if (!out.contains(itf)) out.add(itf);
        }
        return out;
    }

    /** The stage index of the nearest translated mod on the stack (its source version's stage), or 0 (the first) when there is none. */
    static int callerStage() {
        return stageOf(callerVersion());
    }

    /** The source version of the calling mod's stage ({@code 1.16.5} for any 1.16), or an empty string when no translated mod asks. */
    static String callerSource() {
        String version = callerVersion();
        return version.isEmpty() ? "" : STAGES.get(stageOf(version))[0];
    }

    /** The version the nearest translated mod on the stack was written for, or an empty string. */
    private static String callerVersion() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .map(StackWalker.StackFrame::getDeclaringClass)
                .filter(org.kylebeep.legacyconnector.util.LegacyCallers::fromTranslatedJar)
                .map(org.kylebeep.legacyconnector.util.LegacyCallers::writtenFor)
                .findFirst().orElse(""));
    }

    /** The stage whose source version {@code version} is (by minor version: 1.16.x is the first stage); 0 when it is none of them. */
    static int stageOf(String version) {
        for (int i = 0; i < STAGES.size(); i++) if (version.equals(STAGES.get(i)[0])) return i;
        for (int i = 0; i < STAGES.size(); i++) {
            String dir = STAGES.get(i)[0];
            if (dir.equals("1.16.1")) continue; // its own version only: another 1.16 release is 1.16.5's
            String minor = dir.substring(0, dir.lastIndexOf('.'));
            if (version.equals(minor) || version.startsWith(minor + ".")) return i;
        }
        return 0;
    }

    private static Accessor accessor(String field, Row row) {
        MethodHandle getter = row.getter == null ? null : helper(row.owner, row.getterClass, row.getter, row.getterDesc, 0);
        MethodHandle setter = row.setter == null ? null : helper(row.owner, row.setterClass, row.setter, row.setterDesc, 1);
        if (getter == null && setter == null) return null;
        // the getter of an instance field takes the object; a static one nothing (the setter: one more, the value)
        boolean instance = getter != null ? getter.type().parameterCount() == 1 : setter.type().parameterCount() == 2;
        return new Accessor(field, getter, setter, instance);
    }

    /**
     * The static helper {@code cls.name}: by its descriptor when known, else the one taking {@code values} values, with or without the object first;
     * of overloads, the one taking the field's {@code owner} first (a helper's typed overload beside its {@code Object} one).
     */
    static MethodHandle helper(String owner, String cls, String name, String desc, int values) {
        Class<?> type;
        try {
            type = Class.forName(cls, false, FieldAccessRows1201.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
        String found = null;
        boolean ambiguous = false;
        for (String d : staticMethods(type, name)) {
            if (desc != null) {
                if (d.equals(desc)) return handle(type, name, d);
                continue;
            }
            org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(d);
            if (args.length != values && args.length != values + 1) continue;
            if (args.length == values + 1 && args[0].getDescriptor().equals("L" + owner + ";")) return handle(type, name, d);
            if (found != null) ambiguous = true;
            found = d;
        }
        // ambiguous without a descriptor or the owner's own overload: answer nothing rather than a wrong helper
        return ambiguous || found == null ? null : handle(type, name, found);
    }

    private static MethodHandle handle(Class<?> type, String name, String desc) {
        try {
            return MethodHandles.lookup().findStatic(type, name, MethodType.fromMethodDescriptorString(desc, type.getClassLoader())).asFixedArity();
        } catch (ReflectiveOperationException | TypeNotPresentException | LinkageError e) {
            return null;
        }
    }

    /**
     * The descriptors of the public static methods {@code name} of a helper class, read from its class file. {@code getMethods()} loads every type any
     * method of the class names, also those of the client, which a dedicated server refuses ("Attempted to load class ... for invalid dist").
     */
    private static List<String> staticMethods(Class<?> type, String name) {
        List<String> out = new java.util.ArrayList<>();
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            if (in == null) return out;
            new org.objectweb.asm.ClassReader(in).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
                    int wanted = org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC;
                    if (method.equals(name) && (access & wanted) == wanted) out.add(desc);
                    return null;
                }
            }, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
        } catch (IOException e) {
            // unreadable: no helper
        }
        return out;
    }

    /** The access rows by {@code owner.field}: one per stage (null where that stage's tables have none). */
    static Map<String, Row[]> rows() {
        Map<String, Row[]> r = rows;
        if (r != null) return r;
        int unread = unread();
        Map<String, Row[]> map = new HashMap<>();
        for (int i = 0; i < STAGES.size(); i++) {
            String[] stage = STAGES.get(i);
            for (String[] p : table(stage[0], "mc-calls.tsv")) {
                if (p.length < 5) continue;
                boolean get = p[1].startsWith("$get$"), set = p[1].startsWith("$set$") || p[1].startsWith("$put$");
                if (!get && !set) continue;
                String key = p[0] + "." + p[1].substring(5);
                String cls = helperClass(p[3], stage[1]);
                String desc = p.length > 5 && !p[5].equals("-") && p[5].startsWith("(") ? p[5] : null;
                Row[] staged = map.computeIfAbsent(key, k -> new Row[STAGES.size()]);
                Row row = staged[i] != null ? staged[i] : new Row(p[0], null, null, null, null, null, null);
                staged[i] = get ? row.withGetter(cls, p[4], desc, p[2].startsWith("()") ? p[2].substring(2) : null) : row.withSetter(cls, p[4], desc);
            }
            for (String[] p : table(stage[0], "mc-fields.tsv")) {
                if (p.length < 6 || !p[4].equals("none") || p[5].indexOf('.') < 0) continue;
                int dot = p[5].lastIndexOf('.');
                String key = p[0] + "." + p[1];
                Row[] staged = map.computeIfAbsent(key, k -> new Row[STAGES.size()]);
                Row row = staged[i] != null ? staged[i] : new Row(p[0], null, null, null, null, null, null);
                // the loader calls these as {@code ()old type} in the last stage's helper package, whichever stage's table has the row (Mc1201ApiMappings)
                staged[i] = row.withGetter(helperClass(p[5].substring(0, dot), FIELD_HELPERS), p[5].substring(dot + 1), "()" + p[2],
                        REKEYED.contains(key) ? p[2] : null);
            }
        }
        if (unread == unread()) rows = map;
        return map;
    }

    /** A row's helper class: an internal name with a package as given, a bare class name in the stage's helper package. */
    static String helperClass(String name, String stagePackage) {
        return name.contains("/") ? name.replace('/', '.') : stagePackage + name;
    }

    /** How many reads of a table have failed so far: rows gathered while this grew are not whole and are not kept. */
    private static final java.util.concurrent.atomic.AtomicInteger UNREAD = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.Set<String> TOLD = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static int unread() {
        return UNREAD.get();
    }

    static List<String[]> table(String dir, String file) {
        return table(FieldAccessRows1201.class.getClassLoader(), dir, file);
    }

    /** The rows of a table; none when the stage has no such table. One that is there and cannot be read is reported and counted in {@link #unread}. */
    static List<String[]> table(ClassLoader loader, String dir, String file) {
        // the runtime's own copy first (the shipped runtime cannot see the loader's tables), the loader's tables on a development classpath
        for (String folder : new String[] {"legacyconnector/access-rows/", "legacyconnector/forward/"}) {
            String path = folder + dir + "/" + file;
            try (InputStream in = loader.getResourceAsStream(path)) {
                if (in == null) {
                    if (loader.getResource(path) == null) continue;
                    throw new IOException("the file is there but cannot be opened");
                }
                List<String[]> out = new java.util.ArrayList<>();
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.isBlank() || l.startsWith("#")) continue;
                    out.add(l.split("\t"));
                }
                return out;
            } catch (IOException e) {
                UNREAD.incrementAndGet();
                if (TOLD.add(path)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/AccessRows")
                        .error("The table {} could not be read; old names it lists are not found until it can be", path, e);
                return List.of();
            }
        }
        return List.of();
    }
}
