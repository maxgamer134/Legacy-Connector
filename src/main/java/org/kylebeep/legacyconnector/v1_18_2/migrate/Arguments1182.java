package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.ArgumentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Minecraft 1.18.2's {@code ArgumentTypes.register(name, Class, ArgumentSerializer)}: a mod's command argument type. 1.19 moved them to the
 * {@code command_argument_type} registry with an {@code ArgumentTypeInfo} each; the call is queued and registered during NeoForge's
 * {@code RegisterEvent} through {@link Info}, which answers with the mod's own serializer.
 *
 * <p>1.16-1.18 mods commonly make the call in common setup, after NeoForge froze that registry. The loader lists the calls whose name and class are
 * constants ({@code META-INF/legacyconnector/argument-types-1182.tsv}, {@code ArgumentTypes1182}): each id gets an {@link Info} at the registry event,
 * and the mod's later call binds its serializer to it, so the type is in the registry under its own id. A later call the loader did not see goes
 * through {@link LateInfo}, one entry that carries the argument's id in its data.
 */
public final class Arguments1182 {
    private record Pending(ResourceLocation name, Class<?> type, ArgumentSerializer1182<?> serializer) {}

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Map<ResourceLocation, ArgumentSerializer1182<?>> LATE_BY_ID = new ConcurrentHashMap<>();
    private static final Map<Class<?>, ResourceLocation> LATE_ID_BY_CLASS = new ConcurrentHashMap<>();
    private static final LateInfo LATE_INFO = new LateInfo();
    /** The entries registered for the ids the loader found, waiting for the mod's call to give their serializer. */
    private static final Map<ResourceLocation, Info> EXPECTED = new ConcurrentHashMap<>();
    private static boolean registered;

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Arguments1182");

    private Arguments1182() {}

    // ---- 1.16 to 1.18's static ArgumentTypes.serialize / deserialize / isTypeRegistered (a mod's argument that holds another argument:
    // ---- CC: Tweaked's RepeatArgumentType). Written as 1.19+ writes an argument node: the type's id in the command_argument_type registry, then its data.

    /** Id written for an argument type no info answers: 1.18.2 wrote an empty name and no data ("will not be sent to client"). */
    static final int UNKNOWN = -1;

    /** {@code ArgumentTypes.serialize(buf, type)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void serialize(FriendlyByteBuf buf, ArgumentType<?> type) {
        ArgumentTypeInfo.Template template;
        try {
            template = ArgumentTypeInfos.unpack((ArgumentType) type);
        } catch (RuntimeException e) {
            LOG.error("Could not serialize {} ({}) - will not be sent to client!", type, type == null ? null : type.getClass());
            buf.writeVarInt(UNKNOWN);
            return;
        }
        int id = net.minecraft.core.registries.BuiltInRegistries.COMMAND_ARGUMENT_TYPE.getId(template.type());
        if (id < 0) {
            LOG.error("Could not serialize {} ({}): its argument info is not registered - will not be sent to client!", type, type.getClass());
            buf.writeVarInt(UNKNOWN);
            return;
        }
        buf.writeVarInt(id);
        ((ArgumentTypeInfo) template.type()).serializeToNetwork(template, buf);
    }

    /** {@code ArgumentTypes.deserialize(buf)}: null for a type this side does not know, as 1.18.2 answered. */
    public static ArgumentType<?> deserialize(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        if (id == UNKNOWN) return null;
        ArgumentTypeInfo<?, ?> info = net.minecraft.core.registries.BuiltInRegistries.COMMAND_ARGUMENT_TYPE.byId(id);
        if (info == null) {
            LOG.warn("Unknown command argument type id {} in a legacy argument", id);
            return null;
        }
        return info.deserializeFromNetwork(buf).instantiate(buildContext());
    }

    /** {@code ArgumentTypes.isTypeRegistered(type)}. */
    public static boolean isTypeRegistered(ArgumentType<?> type) {
        return type != null && ArgumentTypeInfos.isClassRecognized(type.getClass());
    }

    /** Forge's {@code ArgumentTypes.getId(type)} (36 to 40): the id the argument's class was registered under, or null. */
    public static ResourceLocation getId(ArgumentType<?> type) {
        if (type == null) return null;
        ResourceLocation late = LATE_ID_BY_CLASS.get(type.getClass());
        if (late != null) return late;
        synchronized (Arguments1182.class) {
            for (Pending p : PENDING) if (p.type() == type.getClass()) return p.name();
        }
        return isTypeRegistered(type) ? net.minecraft.core.registries.BuiltInRegistries.COMMAND_ARGUMENT_TYPE.getKey(ArgumentTypeInfos.byClass(type)) : null;
    }

    /** The build context a read argument template is made into an argument with: the running game's registries, else the built-in ones. */
    static CommandBuildContext buildContext() {
        net.minecraft.core.HolderLookup.Provider registries = legacyconnector.v1_20_1.ForgeApi1201.registries();
        if (registries == net.minecraft.core.RegistryAccess.EMPTY) {
            registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        }
        return CommandBuildContext.simple(registries, net.minecraft.world.flag.FeatureFlags.REGISTRY.allFlags());
    }

    public static void install(IEventBus layerBus) {
        layerBus.addListener(Arguments1182::onRegister);
    }

    /** {@code ArgumentTypes.register(String, Class, ArgumentSerializer)}; 1.18.2 read the name as a resource location ("minecraft:" without a namespace). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void register(String name, Class<?> type, ArgumentSerializer1182<?> serializer) {
        ResourceLocation id = ResourceLocation.parse(name);
        // a side-by-side copy's argument types (registered later under the layer): the native build registers its own
        if (org.kylebeep.legacyconnector.v1_20_1.SideBySideRegistry1201.leaveOut(id)) return;
        if (registered) {
            // after the registry froze (common setup): the entry registered for this id, else the late dispatcher
            Info expected = EXPECTED.get(id);
            if (expected != null && expected.bind(serializer)) {
                ArgumentTypeInfos.registerByClass((Class) type, expected);
                return;
            }
            LATE_BY_ID.put(id, serializer);
            LATE_ID_BY_CLASS.put(type, id);
            ArgumentTypeInfos.registerByClass((Class) type, LATE_INFO);
            return;
        }
        PENDING.add(new Pending(id, type, serializer));
    }

    /** Minecraft 1.13.2's {@code ArgumentTypes.register(ResourceLocation, Class, IArgumentSerializer)} (1.14 made the name a string). */
    public static void func_197487_a(ResourceLocation name, Class<?> type, ArgumentSerializer1182<?> serializer) {
        register(name.toString(), type, serializer);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static synchronized void onRegister(RegisterEvent e) {
        if (!e.getRegistryKey().equals(Registries.COMMAND_ARGUMENT_TYPE)) return;
        registered = true;
        e.register(Registries.COMMAND_ARGUMENT_TYPE,
                ResourceLocation.fromNamespaceAndPath("legacyconnector", "late_argument_1182"),
                () -> LATE_INFO);
        List<Pending> registeredNow = List.copyOf(PENDING);
        for (Pending p : registeredNow) {
            Info info = new Info(p.serializer());
            e.register(Registries.COMMAND_ARGUMENT_TYPE, p.name(), () -> info);
            ArgumentTypeInfos.registerByClass((Class) p.type(), info);
        }
        PENDING.clear();
        java.util.Set<ResourceLocation> done = new java.util.HashSet<>();
        for (Pending p : registeredNow) done.add(p.name());
        for (ResourceLocation id : expectedIds()) {
            if (done.contains(id) || EXPECTED.containsKey(id) || org.kylebeep.legacyconnector.v1_20_1.SideBySideRegistry1201.leaveOut(id)) continue;
            Info info = new Info(null);
            EXPECTED.put(id, info);
            e.register(Registries.COMMAND_ARGUMENT_TYPE, id, () -> info);
        }
    }

    /** The argument type ids the loader found in the legacy jars ({@code argument-types-1182.tsv}: {@code id TAB class}). */
    private static java.util.Set<ResourceLocation> expectedIds() {
        java.util.Set<ResourceLocation> out = new java.util.LinkedHashSet<>();
        net.neoforged.fml.ModList mods = net.neoforged.fml.ModList.get();
        if (mods == null) return out;
        for (net.neoforged.neoforgespi.language.IModFileInfo file : mods.getModFiles()) {
            java.nio.file.Path p = file.getFile().findResource("META-INF", "legacyconnector", "argument-types-1182.tsv");
            if (!java.nio.file.Files.isRegularFile(p)) continue;
            try {
                for (String line : java.nio.file.Files.readAllLines(p)) {
                    int tab = line.indexOf('\t');
                    ResourceLocation id = ResourceLocation.tryParse(tab < 0 ? line.trim() : line.substring(0, tab));
                    if (id != null) out.add(id);
                }
            } catch (java.io.IOException | RuntimeException ex) {
                LOG.warn("Could not read the command argument types of {}: {}", file.getFile().getFileName(), ex.toString());
            }
        }
        return out;
    }

    /**
     * An {@code ArgumentTypeInfo} that keeps the argument itself as its template and lets the 1.18.2 serializer write and read it. An entry registered
     * for an id the loader found has no serializer until the mod's call binds it ({@link #bind}); no argument class maps to it before that.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final class Info implements ArgumentTypeInfo<ArgumentType<?>, Info.Template> {
        private volatile ArgumentSerializer1182 serializer;

        Info(ArgumentSerializer1182<?> serializer) {
            this.serializer = serializer;
        }

        /** Gives a waiting entry its serializer; false when it already has one (a second call for the id goes the late way). */
        synchronized boolean bind(ArgumentSerializer1182<?> s) {
            if (serializer != null || s == null) return false;
            serializer = s;
            return true;
        }

        private ArgumentSerializer1182 serializer() {
            ArgumentSerializer1182 s = serializer;
            if (s == null) throw new IllegalStateException("Legacy Connector: command argument type " + net.minecraft.core.registries.BuiltInRegistries.COMMAND_ARGUMENT_TYPE.getKey(this) + " was never registered by its mod");
            return s;
        }

        @Override
        public void serializeToNetwork(Template template, FriendlyByteBuf buf) {
            serializer().serializeToNetwork(template.argument, buf);
        }

        @Override
        public Template deserializeFromNetwork(FriendlyByteBuf buf) {
            return new Template((ArgumentType<?>) serializer().deserializeFromNetwork(buf));
        }

        @Override
        public void serializeToJson(Template template, JsonObject json) {
            serializer().serializeToJson(template.argument, json);
        }

        @Override
        public Template unpack(ArgumentType<?> argument) {
            return new Template(argument);
        }

        public final class Template implements ArgumentTypeInfo.Template<ArgumentType<?>> {
            final ArgumentType<?> argument;

            Template(ArgumentType<?> argument) {
                this.argument = argument;
            }

            @Override
            public ArgumentType<?> instantiate(CommandBuildContext context) {
                return argument;
            }

            @Override
            public ArgumentTypeInfo<ArgumentType<?>, ?> type() {
                return Info.this;
            }
        }
    }

    /**
     * Dispatcher {@code ArgumentTypeInfo} pre-registered during {@link RegisterEvent} for 1.16.5–1.18.2 argument types registered later
     * (typically in {@code FMLCommonSetupEvent}). Prefixes the network payload with the argument's {@link ResourceLocation} id and delegates
     * to the mod's own {@link ArgumentSerializer1182}.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final class LateInfo implements ArgumentTypeInfo<ArgumentType<?>, LateInfo.Template> {
        /** The id, then the mod's data with its length: a side that lacks the type can step over it. */
        @Override
        public void serializeToNetwork(Template template, FriendlyByteBuf buf) {
            buf.writeResourceLocation(template.id);
            FriendlyByteBuf data = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                template.serializer.serializeToNetwork(template.argument, data);
                buf.writeVarInt(data.readableBytes());
                buf.writeBytes(data);
            } finally {
                data.release();
            }
        }

        /**
         * A type this side lacks (a client without the mod that registered it): its data is skipped and the node takes a single word, which the
         * server still parses with its own type. 1.18.2 dropped such a node from the client's command tree (no completion for it either).
         */
        @Override
        public Template deserializeFromNetwork(FriendlyByteBuf buf) {
            ResourceLocation id = buf.readResourceLocation();
            int length = buf.readVarInt();
            ArgumentSerializer1182 serializer = LATE_BY_ID.get(id);
            if (serializer == null) {
                LOG.warn("Command argument type {} is not known here; its node takes a plain word", id);
                buf.skipBytes(length);
                return new Template(id, null, com.mojang.brigadier.arguments.StringArgumentType.word());
            }
            FriendlyByteBuf data = new FriendlyByteBuf(buf.readSlice(length));
            return new Template(id, serializer, (ArgumentType<?>) serializer.deserializeFromNetwork(data));
        }

        @Override
        public void serializeToJson(Template template, JsonObject json) {
            if (template.serializer != null) template.serializer.serializeToJson(template.argument, json);
        }

        @Override
        public Template unpack(ArgumentType<?> argument) {
            ResourceLocation id = LATE_ID_BY_CLASS.get(argument.getClass());
            if (id == null) {
                for (Class<?> c = argument.getClass().getSuperclass(); c != null && id == null; c = c.getSuperclass()) {
                    id = LATE_ID_BY_CLASS.get(c);
                }
            }
            ArgumentSerializer1182 serializer = id != null ? LATE_BY_ID.get(id) : null;
            if (id == null || serializer == null) {
                throw new IllegalStateException("Unregistered late 1.18.2 command argument type: " + argument.getClass().getName());
            }
            return new Template(id, serializer, argument);
        }

        public final class Template implements ArgumentTypeInfo.Template<ArgumentType<?>> {
            final ResourceLocation id;
            final ArgumentSerializer1182 serializer;
            final ArgumentType<?> argument;

            Template(ResourceLocation id, ArgumentSerializer1182 serializer, ArgumentType<?> argument) {
                this.id = id;
                this.serializer = serializer;
                this.argument = argument;
            }

            @Override
            public ArgumentType<?> instantiate(CommandBuildContext context) {
                return argument;
            }

            @Override
            public ArgumentTypeInfo<ArgumentType<?>, ?> type() {
                return LateInfo.this;
            }
        }
    }

    /** 1.18.2's {@code ArgumentTypes.Entry}: an argument type's id and class (KubeJS looks argument types up by name through {@link #byClass()}). */
    public static final class Entry {
        public final Class<?> clazz;
        public final ResourceLocation name;

        Entry(Class<?> clazz, ResourceLocation name) {
            this.clazz = clazz;
            this.name = name;
        }
    }

    /** 1.21.1's class to argument type map ({@code ArgumentTypeInfos.BY_CLASS}, private), read on first use. */
    private static final class ByClassField {
        static final java.lang.reflect.Field FIELD;

        static {
            java.lang.reflect.Field f = null;
            try {
                f = ArgumentTypeInfos.class.getDeclaredField("BY_CLASS");
                f.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("ArgumentTypeInfos.BY_CLASS is not readable; ArgumentTypes.BY_CLASS answers no entries", e);
            }
            FIELD = f;
        }
    }

    /**
     * 1.18.2's {@code ArgumentTypes.BY_CLASS}: every argument class with its type's id, built from 1.21.1's argument type registry (the layer's late
     * entries carry the id the mod registered). A new map per call, read only.
     */
    @SuppressWarnings("unchecked")
    public static Map<Class<?>, Entry> byClass() {
        Map<Class<?>, Entry> out = new java.util.LinkedHashMap<>();
        if (ByClassField.FIELD == null) return out;
        Map<Class<?>, ArgumentTypeInfo<?, ?>> infos;
        try {
            infos = (Map<Class<?>, ArgumentTypeInfo<?, ?>>) ByClassField.FIELD.get(null);
        } catch (IllegalAccessException e) {
            return out;
        }
        for (var e : infos.entrySet()) {
            ResourceLocation id = e.getValue() == LATE_INFO ? LATE_ID_BY_CLASS.get(e.getKey())
                    : net.minecraft.core.registries.BuiltInRegistries.COMMAND_ARGUMENT_TYPE.getKey(e.getValue());
            if (id != null) out.put(e.getKey(), new Entry(e.getKey(), id));
        }
        return java.util.Collections.unmodifiableMap(out);
    }
}
