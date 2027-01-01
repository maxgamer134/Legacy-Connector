package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Call-site rewrites for Java 8 -> Java 21 behaviour changes that cannot be fixed by renaming a class.
 *
 * <p>Every redirect keeps the operand stack shape identical (the replacement is a static method taking the
 * receiver as first argument), so existing stack map frames stay valid and no frame recomputation - which
 * would require loading the whole class hierarchy - is necessary.</p>
 */
public final class JavaCompatRedirects {
    private static final String COMPAT = "org/kylebeep/legacyconnector/compat/jdk/";
    private static final String MIXIN_REGISTRATION = "org/kylebeep/legacyconnector/mixinplugin/LegacyMixinRegistration";

    /** Key: {@code owner.name+desc} as it appears after relocation. */
    private static final Map<String, MethodInsnNode> INVOKES = new HashMap<>();

    /** JDK constructors whose call goes to a factory in {@code ModJarFiles}: owner + descriptor -> factory name. */
    private static final Map<String, String> CONSTRUCTOR_REDIRECTS = new HashMap<>();

    static {
        // A hosted mod's file opened by path (getFilePath(), getPrimaryPath()) is the class-only translation: opened with the files its
        // original serves, as the game reads the mod (ModJarFiles; Patchouli 1.16 walking every mod's books)
        for (String desc : new String[] {"(Ljava/nio/file/Path;)", "(Ljava/nio/file/Path;Ljava/lang/ClassLoader;)", "(Ljava/nio/file/Path;Ljava/util/Map;)",
                "(Ljava/nio/file/Path;Ljava/util/Map;Ljava/lang/ClassLoader;)", "(Ljava/net/URI;Ljava/util/Map;)",
                "(Ljava/net/URI;Ljava/util/Map;Ljava/lang/ClassLoader;)"}) {
            staticToStatic("java/nio/file/FileSystems", "newFileSystem", desc + "Ljava/nio/file/FileSystem;", COMPAT + "ModJarFiles", "newFileSystem");
        }
        // the names it shipped its files under still find them there
        virtualToStatic("java/nio/file/FileSystem", "getPath", "(Ljava/lang/String;[Ljava/lang/String;)Ljava/nio/file/Path;", COMPAT + "ModJarFiles");
        virtualToStatic("java/util/zip/ZipFile", "getEntry", "(Ljava/lang/String;)Ljava/util/zip/ZipEntry;", COMPAT + "ModJarFiles");
        virtualToStatic("java/util/jar/JarFile", "getEntry", "(Ljava/lang/String;)Ljava/util/zip/ZipEntry;", COMPAT + "ModJarFiles");
        virtualToStatic("java/util/jar/JarFile", "getJarEntry", "(Ljava/lang/String;)Ljava/util/jar/JarEntry;", COMPAT + "ModJarFiles");
        for (String desc : new String[] {"(Ljava/lang/String;)V", "(Ljava/io/File;)V", "(Ljava/io/File;I)V", "(Ljava/lang/String;Ljava/nio/charset/Charset;)V",
                "(Ljava/io/File;Ljava/nio/charset/Charset;)V", "(Ljava/io/File;ILjava/nio/charset/Charset;)V"}) {
            CONSTRUCTOR_REDIRECTS.put("java/util/zip/ZipFile" + desc, "zipFile");
        }
        for (String desc : new String[] {"(Ljava/lang/String;)V", "(Ljava/lang/String;Z)V", "(Ljava/io/File;)V", "(Ljava/io/File;Z)V", "(Ljava/io/File;ZI)V",
                "(Ljava/io/File;ZILjava/lang/Runtime$Version;)V"}) {
            CONSTRUCTOR_REDIRECTS.put("java/util/jar/JarFile" + desc, "jarFile");
        }
        // The game thread was "Client thread" before 1.13 and mods tell the sides apart by that name; it is "Render thread" now.
        virtualToStatic("java/lang/Thread", "getName", "()Ljava/lang/String;", COMPAT + "ThreadCompat");
        // Java 8 accepted oversized UUID components that Java 21 rejects.
        staticToStatic("java/util/UUID", "fromString", "(Ljava/lang/String;)Ljava/util/UUID;", COMPAT + "UuidCompat", "fromString");
        // Java 15 removed the JDK Nashorn provider; use the host engine when the requested provider is absent.
        virtualToStatic("javax/script/ScriptEngineManager", "getEngineByName", "(Ljava/lang/String;)Ljavax/script/ScriptEngine;", COMPAT + "ScriptEngineCompat");
        virtualToStatic("javax/script/ScriptEngineManager", "getEngineByExtension", "(Ljava/lang/String;)Ljavax/script/ScriptEngine;", COMPAT + "ScriptEngineCompat");
        virtualToStatic("javax/script/ScriptEngineManager", "getEngineByMimeType", "(Ljava/lang/String;)Ljavax/script/ScriptEngine;", COMPAT + "ScriptEngineCompat");
        virtualToStatic("javax/script/ScriptEngineManager", "getEngineFactories", "()Ljava/util/List;", COMPAT + "ScriptEngineCompat");
        // a script names the game's members by the SRG ids the running game had; the engine is held as any of these types
        for (String engine : new String[] {"javax/script/ScriptEngine", "javax/script/AbstractScriptEngine"}) {
            for (String text : new String[] {"Ljava/lang/String;", "Ljava/io/Reader;"}) {
                for (String with : new String[] {"", "Ljavax/script/ScriptContext;", "Ljavax/script/Bindings;"}) script(engine, "eval", "(" + text + with + ")Ljava/lang/Object;", "javax/script/ScriptEngine");
            }
        }
        for (String text : new String[] {"Ljava/lang/String;", "Ljava/io/Reader;"}) script("javax/script/Compilable", "compile", "(" + text + ")Ljavax/script/CompiledScript;", "javax/script/Compilable");
        // Java 12+: Field.modifiers is filtered from reflection, breaking the classic "remove final" hack.
        // Java 18+: static final fields can no longer be written through reflection at all.
        virtualToStatic("java/lang/Class", "getDeclaredField", "(Ljava/lang/String;)Ljava/lang/reflect/Field;", COMPAT + "ReflectionCompat");
        // LaunchWrapper's private runTransformers, looked up on whatever loader loaded the mod (AE2's generated part classes).
        virtualToStatic("java/lang/Class", "getDeclaredMethod", "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;", COMPAT + "ReflectionCompat");
        // SRG names built at run time (production mods reflect with them) resolve to the shim's MCP names (SrgNames).
        virtualToStatic("java/lang/Class", "getField", "(Ljava/lang/String;)Ljava/lang/reflect/Field;", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/Class", "getFields", "()[Ljava/lang/reflect/Field;", COMPAT + "ReflectionCompat");
        // shim classes of game classes list their fields in the legacy (Forge-patched) class's order (mods take fields by position); the forward
        // pipeline reaches the same method through Early1201.classGetDeclaredFields (forge-call-rewrites.tsv)
        virtualToStatic("java/lang/Class", "getDeclaredFields", "()[Ljava/lang/reflect/Field;", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/Class", "getMethod", "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;", COMPAT + "ReflectionCompat");
        // Class names put together at run time are still the legacy ones (literals were relocated): looked up in the legacy API when absent.
        // an agent transformer a coremod registers is scoped to legacy class loaders (InstrumentationCompat: it would otherwise hook the whole JVM)
        virtualToStatic("java/lang/instrument/Instrumentation", "addTransformer", "(Ljava/lang/instrument/ClassFileTransformer;Z)V", COMPAT + "InstrumentationCompat");
        virtualToStatic("java/lang/instrument/Instrumentation", "addTransformer", "(Ljava/lang/instrument/ClassFileTransformer;)V", COMPAT + "InstrumentationCompat");
        virtualToStatic("java/lang/instrument/Instrumentation", "removeTransformer", "(Ljava/lang/instrument/ClassFileTransformer;)Z", COMPAT + "InstrumentationCompat");
        staticToStatic("java/lang/Class", "forName", "(Ljava/lang/String;)Ljava/lang/Class;", COMPAT + "ReflectionCompat", "forName");
        staticToStatic("java/lang/Class", "forName", "(Ljava/lang/String;ZLjava/lang/ClassLoader;)Ljava/lang/Class;", COMPAT + "ReflectionCompat", "forName");
        virtualToStatic("java/lang/invoke/MethodHandles$Lookup", "unreflectSetter", "(Ljava/lang/reflect/Field;)Ljava/lang/invoke/MethodHandle;", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/invoke/MethodHandles$Lookup", "unreflectGetter", "(Ljava/lang/reflect/Field;)Ljava/lang/invoke/MethodHandle;", COMPAT + "ReflectionCompat");
        // Beta 1.7.3 mods look for a game class's field by its obfuscated name among the declared ones
        virtualToStatic("java/lang/reflect/Field", "getName", "()Ljava/lang/String;", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "getType", "()Ljava/lang/Class;", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "getModifiers", "()I", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "setInt", "(Ljava/lang/Object;I)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "set", "(Ljava/lang/Object;Ljava/lang/Object;)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "setBoolean", "(Ljava/lang/Object;Z)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "setLong", "(Ljava/lang/Object;J)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "setFloat", "(Ljava/lang/Object;F)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "setDouble", "(Ljava/lang/Object;D)V", COMPAT + "ReflectionCompat");
        // Reads of (and access to) private fields of JDK classes, which the module system refuses since Java 16.
        virtualToStatic("java/lang/reflect/Field", "setAccessible", "(Z)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/AccessibleObject", "setAccessible", "(Z)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Method", "setAccessible", "(Z)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Constructor", "setAccessible", "(Z)V", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "getInt", "(Ljava/lang/Object;)I", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "getLong", "(Ljava/lang/Object;)J", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "getBoolean", "(Ljava/lang/Object;)Z", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "getFloat", "(Ljava/lang/Object;)F", COMPAT + "ReflectionCompat");
        virtualToStatic("java/lang/reflect/Field", "getDouble", "(Ljava/lang/Object;)D", COMPAT + "ReflectionCompat");
        // Libraries that invoke handlers reflectively often log only the InvocationTargetException; note the cause.
        virtualToStatic("java/lang/reflect/Method", "invoke", "(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;", COMPAT + "ReflectionCompat");
        // Mod jars are served from union: URLs; mods listing their own files expect jar:/file: (ResourceCompat).
        virtualToStatic("java/lang/Class", "getResource", "(Ljava/lang/String;)Ljava/net/URL;", COMPAT + "ResourceCompat");
        virtualToStatic("java/lang/ClassLoader", "getResource", "(Ljava/lang/String;)Ljava/net/URL;", COMPAT + "ResourceCompat");
        virtualToStatic("java/lang/Class", "getResourceAsStream", "(Ljava/lang/String;)Ljava/io/InputStream;", COMPAT + "ResourceCompat");
        virtualToStatic("java/lang/ClassLoader", "getResourceAsStream", "(Ljava/lang/String;)Ljava/io/InputStream;", COMPAT + "ResourceCompat");
        virtualToStatic("java/lang/ClassLoader", "getResources", "(Ljava/lang/String;)Ljava/util/Enumeration;", COMPAT + "ResourceCompat");
        virtualToStatic("java/security/CodeSource", "getLocation", "()Ljava/net/URL;", COMPAT + "ResourceCompat");
        virtualToStatic("java/net/JarURLConnection", "getJarFile", "()Ljava/util/jar/JarFile;", COMPAT + "ModJarFiles");
        // Network calls without timeouts stall the loading thread as long as a dead host takes to give up (NetCompat).
        // Real and canonical paths take a file system lookup per folder on Windows; mods resolve the same folders per chunk (FileCompat).
        virtualToStatic("java/nio/file/Path", "toRealPath", "([Ljava/nio/file/LinkOption;)Ljava/nio/file/Path;", COMPAT + "FileCompat");
        virtualToStatic("java/io/File", "getCanonicalPath", "()Ljava/lang/String;", COMPAT + "FileCompat");
        virtualToStatic("java/io/File", "getCanonicalFile", "()Ljava/io/File;", COMPAT + "FileCompat");
        // A mod that deletes a dimension's saved chunks: all of them or none, and never under an open level (DimensionFolders).
        for (String name : new String[] {"cleanDirectory", "deleteDirectory", "forceDelete"}) {
            staticToStatic("org/apache/commons/io/FileUtils", name, "(Ljava/io/File;)V", "org/kylebeep/legacyconnector/core/DimensionFolders", name);
        }
        staticToStatic("org/apache/commons/io/FileUtils", "deleteQuietly", "(Ljava/io/File;)Z", "org/kylebeep/legacyconnector/core/DimensionFolders", "deleteQuietly");
        virtualToStatic("java/net/URL", "openConnection", "()Ljava/net/URLConnection;", COMPAT + "NetCompat");
        virtualToStatic("java/net/URL", "openStream", "()Ljava/io/InputStream;", COMPAT + "NetCompat");
        // Forge started the old games with IPv4 only: this computer was 127.0.0.1, not ::1 (NetCompat).
        for (String[] m : new String[][] {{"getLoopbackAddress", "()Ljava/net/InetAddress;"}, {"getLocalHost", "()Ljava/net/InetAddress;"},
                {"getByName", "(Ljava/lang/String;)Ljava/net/InetAddress;"}}) {
            staticToStatic("java/net/InetAddress", m[0], m[1], COMPAT + "NetCompat", m[0]);
        }
        // Java 11 removed Unsafe.fieldOffset(Field) (deprecated since 1.7): the object or static field offset it gave (LibrarianLib's field access)
        virtualToStatic("sun/misc/Unsafe", "fieldOffset", "(Ljava/lang/reflect/Field;)I", COMPAT + "UnsafeCompat");
        // Java 11 removed Unsafe.defineClass and Java 17 defineAnonymousClass (Objenesis, cglib: a mod's bundled class generators)
        virtualToStatic("sun/misc/Unsafe", "defineClass",
                "(Ljava/lang/String;[BIILjava/lang/ClassLoader;Ljava/security/ProtectionDomain;)Ljava/lang/Class;", COMPAT + "UnsafeCompat");
        virtualToStatic("sun/misc/Unsafe", "defineAnonymousClass", "(Ljava/lang/Class;[B[Ljava/lang/Object;)Ljava/lang/Class;", COMPAT + "UnsafeCompat");
        // Java 20+: Thread.stop/suspend/resume throw UnsupportedOperationException.
        virtualToStatic("java/lang/Thread", "stop", "()V", COMPAT + "JdkCompat");
        // Java 9+: Arrays.asList(array).toArray() is an Object[] (it was the array's own type on Java 8).
        staticToStatic("java/util/Arrays", "asList", "([Ljava/lang/Object;)Ljava/util/List;", COMPAT + "JdkCompat", "asList");
        // Java 11: Thread.stop(Throwable) was removed.
        virtualToStatic("java/lang/Thread", "stop", "(Ljava/lang/Throwable;)V", COMPAT + "JdkCompat");
        virtualToStatic("java/lang/Thread", "suspend", "()V", COMPAT + "JdkCompat");
        virtualToStatic("java/lang/Thread", "resume", "()V", COMPAT + "JdkCompat");
        // Java 18+: installing a SecurityManager throws by default.
        // Swing dialogs (fatal-error popups, update notices) cannot show in the headless game: log them instead.
        for (String desc : new String[] {"(Ljava/awt/Component;Ljava/lang/Object;)V", "(Ljava/awt/Component;Ljava/lang/Object;Ljava/lang/String;I)V",
                "(Ljava/awt/Component;Ljava/lang/Object;Ljava/lang/String;ILjavax/swing/Icon;)V"}) {
            staticToStatic("javax/swing/JOptionPane", "showMessageDialog", desc, COMPAT + "DialogCompat", "showMessageDialog");
        }
        for (String desc : new String[] {"(Ljava/awt/Component;Ljava/lang/Object;)I", "(Ljava/awt/Component;Ljava/lang/Object;Ljava/lang/String;I)I",
                "(Ljava/awt/Component;Ljava/lang/Object;Ljava/lang/String;II)I"}) {
            staticToStatic("javax/swing/JOptionPane", "showConfirmDialog", desc, COMPAT + "DialogCompat", "showConfirmDialog");
        }
        // log4j's resource loader found a mod's files through the shared 1.7.10 class loader (CoFH copies its world generation
        // files with it); today the context loader does not see the mod jars.
        for (String owner : new String[] {"org/apache/logging/log4j/core/helpers/Loader", "org/apache/logging/log4j/core/util/Loader"}) {
            staticToStatic(owner, "getResource", "(Ljava/lang/String;Ljava/lang/ClassLoader;)Ljava/net/URL;", COMPAT + "Log4jCompat", "getResource");
        }
        staticToStatic("javax/swing/JOptionPane", "showOptionDialog",
                "(Ljava/awt/Component;Ljava/lang/Object;Ljava/lang/String;IILjavax/swing/Icon;[Ljava/lang/Object;Ljava/lang/Object;)I",
                COMPAT + "DialogCompat", "showOptionDialog");
        // A mod giving up must not end the game: System.exit fails that mod instead.
        staticToStatic("java/lang/System", "exit", "(I)V", COMPAT + "JdkCompat", "exit");
        // Tamper checks (Forestry compares its jar's signature and halts the JVM) would end the game on a translated, unsigned jar.
        virtualToStatic("java/lang/Runtime", "halt", "(I)V", COMPAT + "JdkCompat");
        virtualToStatic("java/lang/Runtime", "exit", "(I)V", COMPAT + "JdkCompat");
        // log4j 2.0-beta9 factories, replaced by builders (JourneyMap's own log file)
        staticToStatic("org/apache/logging/log4j/core/layout/PatternLayout", "createLayout",
                "(Ljava/lang/String;Lorg/apache/logging/log4j/core/config/Configuration;Lorg/apache/logging/log4j/core/pattern/RegexReplacement;"
                        + "Ljava/lang/String;Ljava/lang/String;)Lorg/apache/logging/log4j/core/layout/PatternLayout;", COMPAT + "Log4jCompat", "createLayout");
        staticToStatic("org/apache/logging/log4j/core/appender/RandomAccessFileAppender", "createAppender",
                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lorg/apache/logging/log4j/core/Layout;"
                        + "Lorg/apache/logging/log4j/core/Filter;Ljava/lang/String;Ljava/lang/String;Lorg/apache/logging/log4j/core/config/Configuration;)"
                        + "Lorg/apache/logging/log4j/core/appender/RandomAccessFileAppender;", COMPAT + "Log4jCompat", "createAppender");
        // the same for a log file that starts anew with each game (GregTech's logs)
        staticToStatic("org/apache/logging/log4j/core/appender/rolling/OnStartupTriggeringPolicy", "createPolicy",
                "()Lorg/apache/logging/log4j/core/appender/rolling/OnStartupTriggeringPolicy;", COMPAT + "Log4jCompat", "onStartupPolicy");
        staticToStatic("org/apache/logging/log4j/core/appender/rolling/DefaultRolloverStrategy", "createStrategy",
                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lorg/apache/logging/log4j/core/config/Configuration;)"
                        + "Lorg/apache/logging/log4j/core/appender/rolling/DefaultRolloverStrategy;", COMPAT + "Log4jCompat", "createStrategy");
        staticToStatic("org/apache/logging/log4j/core/appender/RollingRandomAccessFileAppender", "createAppender",
                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;"
                        + "Lorg/apache/logging/log4j/core/appender/rolling/TriggeringPolicy;Lorg/apache/logging/log4j/core/appender/rolling/RolloverStrategy;"
                        + "Lorg/apache/logging/log4j/core/Layout;Lorg/apache/logging/log4j/core/Filter;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;"
                        + "Lorg/apache/logging/log4j/core/config/Configuration;)Lorg/apache/logging/log4j/core/appender/RollingRandomAccessFileAppender;",
                COMPAT + "Log4jCompat", "createRollingAppender");
        // authlib 6: MinecraftTexturesPayload became a record (getTimestamp/getProfileId/getProfileName/isPublic/getTextures -> component names)
        for (String[] m : new String[][] {{"getTimestamp", "timestamp", "()J"}, {"getProfileId", "profileId", "()Ljava/util/UUID;"},
                {"getProfileName", "profileName", "()Ljava/lang/String;"}, {"getTextures", "textures", "()Ljava/util/Map;"}}) {
            String payload = "com/mojang/authlib/yggdrasil/response/MinecraftTexturesPayload";
            INVOKES.put(payload + "." + m[0] + m[2], new MethodInsnNode(Opcodes.INVOKEVIRTUAL, payload, m[1], m[2], false));
        }
        INVOKES.put("org/lwjgl/PointerBuffer.getBuffer()Ljava/nio/ByteBuffer;", new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "LibraryCompat",
                "pointerBufferGetBuffer", "(Lorg/lwjgl/PointerBuffer;)Ljava/nio/ByteBuffer;", false));
        // log4j 2.0-beta9 Logger.log(Marker, fqcn, Level, Message, Throwable) became logMessage(fqcn, Level, Marker, Message, Throwable) (EnderCore's logger)
        virtualToStatic("org/apache/logging/log4j/core/Logger", "log",
                "(Lorg/apache/logging/log4j/Marker;Ljava/lang/String;Lorg/apache/logging/log4j/Level;Lorg/apache/logging/log4j/message/Message;Ljava/lang/Throwable;)V",
                COMPAT + "Log4jCompat");
        staticToStatic("java/lang/System", "setSecurityManager", "(Ljava/lang/SecurityManager;)V", COMPAT + "JdkCompat", "setSecurityManager");
        // ASM 5 -> 9: descriptor parsing became strict.
        staticToStatic("org/objectweb/asm/Type", "getType", "(Ljava/lang/String;)Lorg/objectweb/asm/Type;", COMPAT + "LibraryCompat", "asmGetType");
        staticToStatic("org/objectweb/asm/Type", "getReturnType", "(Ljava/lang/String;)Lorg/objectweb/asm/Type;", COMPAT + "LibraryCompat", "asmGetReturnType");
        staticToStatic("org/objectweb/asm/Type", "getArgumentTypes", "(Ljava/lang/String;)[Lorg/objectweb/asm/Type;", COMPAT + "LibraryCompat", "asmGetArgumentTypes");
        // Guava 17 -> 32 removals.
        staticToStatic("com/google/common/base/Objects", "toStringHelper", "(Ljava/lang/Object;)Lcom/google/common/base/MoreObjects$ToStringHelper;", "com/google/common/base/MoreObjects", "toStringHelper");
        staticToStatic("com/google/common/base/Objects", "toStringHelper", "(Ljava/lang/Class;)Lcom/google/common/base/MoreObjects$ToStringHelper;", "com/google/common/base/MoreObjects", "toStringHelper");
        staticToStatic("com/google/common/base/Objects", "toStringHelper", "(Ljava/lang/String;)Lcom/google/common/base/MoreObjects$ToStringHelper;", "com/google/common/base/MoreObjects", "toStringHelper");
        staticToStatic("com/google/common/base/Objects", "firstNonNull", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", "com/google/common/base/MoreObjects", "firstNonNull");
        staticToStatic("com/google/common/collect/Iterators", "emptyIterator", "()Lcom/google/common/collect/UnmodifiableIterator;", COMPAT + "GuavaCompat", "emptyIterator");
        virtualToStatic("com/google/common/hash/HashFunction", "hashString", "(Ljava/lang/CharSequence;)Lcom/google/common/hash/HashCode;", COMPAT + "GuavaCompat");
        virtualToStatic("com/google/common/base/Stopwatch", "elapsedMillis", "()J", COMPAT + "GuavaCompat");
        // Guava 21 (1.12.2): ValueGraph.edgeValue returned the value (absent: an exception); Guava 23 made it return an Optional.
        virtualToStatic("com/google/common/graph/ValueGraph", "edgeValue", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", COMPAT + "GuavaCompat");
        virtualToStatic("com/google/common/base/Stopwatch", "elapsedTime", "(Ljava/util/concurrent/TimeUnit;)J", COMPAT + "GuavaCompat");
        // Guava scans only URLClassLoaders; mods run in module class loaders (Logistics Pipes finds its packets this way).
        staticToStatic("com/google/common/reflect/ClassPath", "from", "(Ljava/lang/ClassLoader;)Lcom/google/common/reflect/ClassPath;", COMPAT + "GuavaCompat", "classPathFrom");
        // Guava 26 turned the CharMatcher constants (WHITESPACE, DIGIT, ...) into factory methods (see CHAR_MATCHER_CONSTANTS).
        // authlib 6 has no com.mojang.util.UUIDTypeAdapter: its string conversions live in LibraryCompat.
        staticToStatic("com/mojang/util/UUIDTypeAdapter", "fromString", "(Ljava/lang/String;)Ljava/util/UUID;", COMPAT + "LibraryCompat", "uuidFromString");
        staticToStatic("com/mojang/util/UUIDTypeAdapter", "fromUUID", "(Ljava/util/UUID;)Ljava/lang/String;", COMPAT + "LibraryCompat", "uuidToString");
        // Guava 26 removed CheckedFuture: the result becomes a ListenableFuture (its supertype, which is how callers use it).
        INVOKES.put("com/google/common/util/concurrent/Futures.immediateCheckedFuture(Ljava/lang/Object;)Lcom/google/common/util/concurrent/CheckedFuture;",
                new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "GuavaCompat", "immediateCheckedFuture",
                        "(Ljava/lang/Object;)Lcom/google/common/util/concurrent/ListenableFuture;", false));
        // Guava 33 dropped Files.fileTreeTraverser (and TreeTraverser, which the shim carries per version): the same traversal from GuavaCompat.
        for (String[] v : new String[][] {{"v1_12_2", "1122"}, {"v1_7_10", "1710"}}) {
            INVOKES.put("com/google/common/io/Files.fileTreeTraverser()Llegacyconnector/" + v[0] + "/com/google/common/collect/TreeTraverser;",
                    new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "GuavaCompat", "fileTreeTraverser" + v[1],
                            "()Llegacyconnector/" + v[0] + "/com/google/common/collect/TreeTraverser;", false));
        }
        // Guava 26 removed immediateFailedCheckedFuture too (GTNHLib's future helpers): a failed ListenableFuture.
        INVOKES.put("com/google/common/util/concurrent/Futures.immediateFailedCheckedFuture(Ljava/lang/Exception;)Lcom/google/common/util/concurrent/CheckedFuture;",
                new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "GuavaCompat", "immediateFailedCheckedFuture",
                        "(Ljava/lang/Exception;)Lcom/google/common/util/concurrent/ListenableFuture;", false));
        // log4j 2.0-beta9 -> 2.x: ThreadContext.clear() is clearAll(), LogEvent.getMillis() is getTimeMillis()
        staticToStatic("org/apache/logging/log4j/ThreadContext", "clear", "()V", "org/apache/logging/log4j/ThreadContext", "clearAll");
        INVOKES.put("org/apache/logging/log4j/core/LogEvent.getMillis()J",
                new MethodInsnNode(Opcodes.INVOKEINTERFACE, "org/apache/logging/log4j/core/LogEvent", "getTimeMillis", "()J", true));
        // Guava 26: Futures.transform needs an executor; sameThreadExecutor became newDirectExecutorService.
        staticToStatic("com/google/common/util/concurrent/Futures", "transform",
                "(Lcom/google/common/util/concurrent/ListenableFuture;Lcom/google/common/base/Function;)Lcom/google/common/util/concurrent/ListenableFuture;", COMPAT + "GuavaCompat", "transform");
        staticToStatic("com/google/common/util/concurrent/Futures", "transform",
                "(Lcom/google/common/util/concurrent/ListenableFuture;Lcom/google/common/util/concurrent/AsyncFunction;)Lcom/google/common/util/concurrent/ListenableFuture;", COMPAT + "GuavaCompat", "transformAsync");
        staticToStatic("com/google/common/util/concurrent/MoreExecutors", "sameThreadExecutor",
                "()Lcom/google/common/util/concurrent/ListeningExecutorService;", "com/google/common/util/concurrent/MoreExecutors", "newDirectExecutorService");
        // Guava 26: Futures.addCallback needs an executor.
        staticToStatic("com/google/common/util/concurrent/Futures", "addCallback",
                "(Lcom/google/common/util/concurrent/ListenableFuture;Lcom/google/common/util/concurrent/FutureCallback;)V", COMPAT + "GuavaCompat", "addCallback");
        // Guava 26: Futures.whenAllComplete(...).call and callAsync need an executor.
        virtualToStatic("com/google/common/util/concurrent/Futures$FutureCombiner", "call",
                "(Ljava/util/concurrent/Callable;)Lcom/google/common/util/concurrent/ListenableFuture;", COMPAT + "GuavaCompat");
        virtualToStatic("com/google/common/util/concurrent/Futures$FutureCombiner", "callAsync",
                "(Lcom/google/common/util/concurrent/AsyncCallable;)Lcom/google/common/util/concurrent/ListenableFuture;", COMPAT + "GuavaCompat");
        // fastutil 8: no boxed get(Integer) on int-keyed maps.
        virtualToStatic("it/unimi/dsi/fastutil/ints/Int2ObjectOpenHashMap", "get", "(Ljava/lang/Integer;)Ljava/lang/Object;", COMPAT + "LibraryCompat");
        virtualToStatic("it/unimi/dsi/fastutil/bytes/ByteArrayList", "rem", "(Ljava/lang/Object;)Z", COMPAT + "LibraryCompat");
        // authlib 6: getTextures(profile) returns a record; the old (profile, requireSecure) form returned a map by type.
        virtualToStatic("com/mojang/authlib/minecraft/MinecraftSessionService", "getTextures",
                "(Lcom/mojang/authlib/GameProfile;Z)Ljava/util/Map;", COMPAT + "LibraryCompat");
        // jopt-simple 5: acceptsAll takes a List.
        virtualToStatic("org/joml/Vector3d", "set", "(Lorg/joml/Vector4dc;)Lorg/joml/Vector3d;", COMPAT + "LibraryCompat");
        virtualToStatic("joptsimple/OptionParser", "acceptsAll", "(Ljava/util/Collection;Ljava/lang/String;)Ljoptsimple/OptionSpecBuilder;", COMPAT + "LibraryCompat");
        // jopt-simple 5: internal.Strings.join takes an Iterable (4: a List).
        staticToStatic("joptsimple/internal/Strings", "join", "(Ljava/util/List;Ljava/lang/String;)Ljava/lang/String;", COMPAT + "LibraryCompat", "joinStrings");
        // Netty 4.1: ChannelPromiseAggregator.add(ChannelPromise...) is inherited from PromiseAggregator.add(Promise...) and returns that type.
        virtualToStatic("io/netty/channel/ChannelPromiseAggregator", "add", "([Lio/netty/channel/ChannelPromise;)Lio/netty/channel/ChannelPromiseAggregator;", COMPAT + "LibraryCompat");
        // Netty 4.1: ByteBuf.forEachByte/forEachByteDesc take the ByteProcessor that 4.0's ByteBufProcessor now extends (Minecraft 1.7.10 to 1.11 shipped 4.0).
        for (String name : new String[] {"forEachByte", "forEachByteDesc"}) {
            virtualToStatic("io/netty/buffer/ByteBuf", name, "(Lio/netty/buffer/ByteBufProcessor;)I", COMPAT + "LibraryCompat");
            virtualToStatic("io/netty/buffer/ByteBuf", name, "(IILio/netty/buffer/ByteBufProcessor;)I", COMPAT + "LibraryCompat");
        }
        // LWJGL 2 -> 3: typed-buffer overloads got explicit suffixes (glUniform1(int, FloatBuffer) -> glUniform1fv).
        String gl20 = "org/lwjgl/opengl/GL20";
        staticToStatic(gl20, "glGetShader", "(IILjava/nio/IntBuffer;)V", COMPAT + "GlCompat", "glGetShaderiv");
        staticToStatic(gl20, "glGetProgram", "(IILjava/nio/IntBuffer;)V", COMPAT + "GlCompat", "glGetProgramiv");
        staticToStatic(gl20, "glGetShaderi", "(II)I", COMPAT + "GlCompat", "glGetShaderi");
        staticToStatic(gl20, "glGetProgrami", "(II)I", COMPAT + "GlCompat", "glGetProgrami");
        staticToStatic(gl20, "glGetShaderiv", "(IILjava/nio/IntBuffer;)V", COMPAT + "GlCompat", "glGetShaderiv");
        staticToStatic(gl20, "glGetProgramiv", "(IILjava/nio/IntBuffer;)V", COMPAT + "GlCompat", "glGetProgramiv");
        // Shader set-up runs on loading threads that have no GL context (the driver call would abort the JVM).
        String gl = COMPAT + "GlCompat";
        staticToStatic(gl20, "glShaderSource", "(ILjava/nio/ByteBuffer;)V", gl, "glShaderSource");
        staticToStatic(gl20, "glShaderSource", "(ILjava/lang/CharSequence;)V", gl, "glShaderSource");
        staticToStatic(gl20, "glCreateShader", "(I)I", gl, "glCreateShader");
        // LWJGL 3 dropped org.lwjgl.opengl.Util (mods name GL errors with it when they report them)
        staticToStatic("org/lwjgl/opengl/Util", "translateGLErrorString", "(I)Ljava/lang/String;", gl, "translateGLErrorString");
        staticToStatic("org/lwjgl/opengl/Util", "checkGLError", "()V", gl, "checkGLError");
        staticToStatic(gl20, "glCompileShader", "(I)V", gl, "glCompileShader");
        staticToStatic(gl20, "glGetShader", "(II)I", gl, "glGetShader");
        staticToStatic(gl20, "glGetShaderInfoLog", "(II)Ljava/lang/String;", gl, "glGetShaderInfoLog");
        staticToStatic(gl20, "glGetActiveUniform", "(III)Ljava/lang/String;", gl, "glGetActiveUniform");
        staticToStatic(gl20, "glGetActiveUniform", "(IIILjava/nio/IntBuffer;)Ljava/lang/String;", gl, "glGetActiveUniform");
        staticToStatic(gl20, "glCreateProgram", "()I", gl, "glCreateProgram");
        staticToStatic(gl20, "glAttachShader", "(II)V", gl, "glAttachShader");
        staticToStatic(gl20, "glLinkProgram", "(I)V", gl, "glLinkProgram");
        staticToStatic(gl20, "glValidateProgram", "(I)V", gl, "glValidateProgram");
        staticToStatic(gl20, "glGetProgram", "(II)I", gl, "glGetProgram");
        staticToStatic(gl20, "glGetProgramInfoLog", "(II)Ljava/lang/String;", gl, "glGetProgramInfoLog");
        staticToStatic(gl20, "glUseProgram", "(I)V", gl, "glUseProgram");
        staticToStatic(gl20, "glDeleteShader", "(I)V", gl, "glDeleteShader");
        staticToStatic(gl20, "glDeleteProgram", "(I)V", gl, "glDeleteProgram");
        staticToStatic(gl20, "glGetUniformLocation", "(ILjava/lang/CharSequence;)I", gl, "glGetUniformLocation");
        staticToStatic(gl20, "glBindAttribLocation", "(IILjava/lang/CharSequence;)V", gl, "glBindAttribLocation");
        staticToStatic("org/lwjgl/opengl/ARBVertexShader", "glBindAttribLocationARB", "(IILjava/lang/CharSequence;)V", gl, "glBindAttribLocationARB");
        // the ByteBuffer spellings of the name parameters (LWJGL 2 had both)
        staticToStatic(gl20, "glGetUniformLocation", "(ILjava/nio/ByteBuffer;)I", gl, "glGetUniformLocation");
        staticToStatic(gl20, "glBindAttribLocation", "(IILjava/nio/ByteBuffer;)V", gl, "glBindAttribLocation");
        staticToStatic(gl20, "glGetAttribLocation", "(ILjava/nio/ByteBuffer;)I", gl, "glGetAttribLocation");
        String arb = "org/lwjgl/opengl/ARBShaderObjects";
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform1fARB", "(IF)V", gl, "glUniform1fARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform1f", "(IF)V", gl, "glUniform1f");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform1iARB", "(II)V", gl, "glUniform1iARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform1i", "(II)V", gl, "glUniform1i");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform1ARB", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform1ARBvf");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform1", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform1vf");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform1ARB", "(ILjava/nio/IntBuffer;)V", gl, "glUniform1ARBvi");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform1", "(ILjava/nio/IntBuffer;)V", gl, "glUniform1vi");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform2fARB", "(IFF)V", gl, "glUniform2fARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform2f", "(IFF)V", gl, "glUniform2f");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform2iARB", "(III)V", gl, "glUniform2iARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform2i", "(III)V", gl, "glUniform2i");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform2ARB", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform2ARBvf");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform2", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform2vf");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform2ARB", "(ILjava/nio/IntBuffer;)V", gl, "glUniform2ARBvi");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform2", "(ILjava/nio/IntBuffer;)V", gl, "glUniform2vi");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform3fARB", "(IFFF)V", gl, "glUniform3fARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform3f", "(IFFF)V", gl, "glUniform3f");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform3iARB", "(IIII)V", gl, "glUniform3iARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform3i", "(IIII)V", gl, "glUniform3i");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform3ARB", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform3ARBvf");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform3", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform3vf");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform3ARB", "(ILjava/nio/IntBuffer;)V", gl, "glUniform3ARBvi");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform3", "(ILjava/nio/IntBuffer;)V", gl, "glUniform3vi");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform4fARB", "(IFFFF)V", gl, "glUniform4fARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform4f", "(IFFFF)V", gl, "glUniform4f");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform4iARB", "(IIIII)V", gl, "glUniform4iARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform4i", "(IIIII)V", gl, "glUniform4i");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform4ARB", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform4ARBvf");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform4", "(ILjava/nio/FloatBuffer;)V", gl, "glUniform4vf");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniform4ARB", "(ILjava/nio/IntBuffer;)V", gl, "glUniform4ARBvi");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniform4", "(ILjava/nio/IntBuffer;)V", gl, "glUniform4vi");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniformMatrix2ARB", "(IZLjava/nio/FloatBuffer;)V", gl, "glUniformMatrix2ARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniformMatrix2", "(IZLjava/nio/FloatBuffer;)V", gl, "glUniformMatrix2");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniformMatrix3ARB", "(IZLjava/nio/FloatBuffer;)V", gl, "glUniformMatrix3ARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniformMatrix3", "(IZLjava/nio/FloatBuffer;)V", gl, "glUniformMatrix3");
        staticToStatic("org/lwjgl/opengl/ARBShaderObjects", "glUniformMatrix4ARB", "(IZLjava/nio/FloatBuffer;)V", gl, "glUniformMatrix4ARB");
        staticToStatic("org/lwjgl/opengl/GL20", "glUniformMatrix4", "(IZLjava/nio/FloatBuffer;)V", gl, "glUniformMatrix4");
        staticToStatic(arb, "glCreateShaderObjectARB", "(I)I", gl, "glCreateShaderObjectARB");
        staticToStatic(arb, "glShaderSourceARB", "(ILjava/nio/ByteBuffer;)V", gl, "glShaderSourceARB");
        staticToStatic(arb, "glShaderSourceARB", "(ILjava/lang/CharSequence;)V", gl, "glShaderSourceARB");
        staticToStatic(arb, "glCompileShaderARB", "(I)V", gl, "glCompileShaderARB");
        staticToStatic(arb, "glGetObjectParameteriARB", "(II)I", gl, "glGetObjectParameteriARB");
        staticToStatic(arb, "glGetInfoLogARB", "(II)Ljava/lang/String;", gl, "glGetInfoLogARB");
        staticToStatic(arb, "glCreateProgramObjectARB", "()I", gl, "glCreateProgramObjectARB");
        staticToStatic(arb, "glAttachObjectARB", "(II)V", gl, "glAttachObjectARB");
        staticToStatic(arb, "glLinkProgramARB", "(I)V", gl, "glLinkProgramARB");
        staticToStatic(arb, "glValidateProgramARB", "(I)V", gl, "glValidateProgramARB");
        staticToStatic(arb, "glUseProgramObjectARB", "(I)V", gl, "glUseProgramObjectARB");
        staticToStatic(arb, "glDeleteObjectARB", "(I)V", gl, "glDeleteObjectARB");
        staticToStatic(arb, "glGetUniformLocationARB", "(ILjava/lang/CharSequence;)I", gl, "glGetUniformLocationARB");
        String vsh = "org/lwjgl/opengl/ARBVertexShader";
        staticToStatic(gl20, "glDetachShader", "(II)V", gl, "glDetachShader");
        staticToStatic(arb, "glDetachObjectARB", "(II)V", gl, "glDetachObjectARB");
        staticToStatic(gl20, "glEnableVertexAttribArray", "(I)V", gl, "glEnableVertexAttribArray");
        staticToStatic(gl20, "glDisableVertexAttribArray", "(I)V", gl, "glDisableVertexAttribArray");
        staticToStatic(vsh, "glEnableVertexAttribArrayARB", "(I)V", gl, "glEnableVertexAttribArrayARB");
        staticToStatic(vsh, "glDisableVertexAttribArrayARB", "(I)V", gl, "glDisableVertexAttribArrayARB");
        staticToStatic(gl20, "glGetAttribLocation", "(ILjava/lang/CharSequence;)I", gl, "glGetAttribLocation");
        staticToStatic(vsh, "glGetAttribLocationARB", "(ILjava/lang/CharSequence;)I", gl, "glGetAttribLocationARB");
        staticToStatic(gl20, "glVertexAttribPointer", "(IIIZIJ)V", gl, "glVertexAttribPointer");
        staticToStatic(vsh, "glVertexAttribPointerARB", "(IIIZIJ)V", gl, "glVertexAttribPointerARB");
        staticToStatic(vsh, "glVertexAttrib4fARB", "(IFFFF)V", gl, "glVertexAttrib4fARB");
        staticToStatic("org/lwjgl/opengl/GL33", "glVertexAttribDivisor", "(II)V", gl, "glVertexAttribDivisor");
        staticToStatic("org/lwjgl/opengl/ARBInstancedArrays", "glVertexAttribDivisorARB", "(II)V", gl, "glVertexAttribDivisor");
        staticToStatic("org/lwjgl/opengl/GL31", "glDrawArraysInstanced", "(IIII)V", gl, "glDrawArraysInstanced");
        staticToStatic("org/lwjgl/opengl/GL31", "glDrawElementsInstanced", "(IIIJI)V", gl, "glDrawElementsInstanced");
        staticToStatic("org/lwjgl/opengl/ARBDrawInstanced", "glDrawElementsInstancedARB", "(IIIJI)V", gl, "glDrawElementsInstanced");
        staticToStatic(gl20, "glVertexAttrib4f", "(IFFFF)V", gl, "glVertexAttrib4f");
        staticToStatic(gl20, "glVertexAttrib3f", "(IFFF)V", gl, "glVertexAttrib3f");
        staticToStatic(gl20, "glVertexAttrib2f", "(IFF)V", gl, "glVertexAttrib2f");
        staticToStatic(gl20, "glVertexAttrib1f", "(IF)V", gl, "glVertexAttrib1f");
        staticToStatic("org/lwjgl/opengl/ARBDrawInstanced", "glDrawArraysInstancedARB", "(IIII)V", gl, "glDrawArraysInstanced");
        staticToStatic("org/lwjgl/opengl/EXTFramebufferObject", "glCheckFramebufferStatusEXT", "(I)I", gl, "glCheckFramebufferStatusEXT");
        staticToStatic("org/lwjgl/opengl/ARBVertexArrayObject", "glGenVertexArrays", "()I", gl, "glGenVertexArraysARB");
        staticToStatic("org/lwjgl/opengl/ARBVertexArrayObject", "glBindVertexArray", "(I)V", gl, "glBindVertexArrayARB");
        // the names above are the emulation's (0x50000000 and up): real GL does not know them, so a delete did nothing and glIsVertexArray said no
        staticToStatic("org/lwjgl/opengl/ARBVertexArrayObject", "glGenVertexArrays", "(Ljava/nio/IntBuffer;)V", gl, "glGenVertexArraysARB");
        staticToStatic("org/lwjgl/opengl/ARBVertexArrayObject", "glDeleteVertexArrays", "(I)V", gl, "glDeleteVertexArraysARB");
        staticToStatic("org/lwjgl/opengl/ARBVertexArrayObject", "glDeleteVertexArrays", "(Ljava/nio/IntBuffer;)V", gl, "glDeleteVertexArraysARB");
        staticToStatic("org/lwjgl/opengl/ARBVertexArrayObject", "glIsVertexArray", "(I)Z", gl, "glIsVertexArrayARB");
        // GL30's own names, which 1.12.2 has no shim class for: a real array bound by the mod held none of the attributes above (they are
        // recorded), and the game, which does not bind its array again for the same buffer, drew on the mod's afterwards (1.7.10's GL30 is the shim's)
        String gl30 = "org/lwjgl/opengl/GL30";
        staticToStatic(gl30, "glGenVertexArrays", "()I", gl, "glGenVertexArraysARB");
        staticToStatic(gl30, "glGenVertexArrays", "(Ljava/nio/IntBuffer;)V", gl, "glGenVertexArraysARB");
        staticToStatic(gl30, "glBindVertexArray", "(I)V", gl, "glBindVertexArrayARB");
        staticToStatic(gl30, "glDeleteVertexArrays", "(I)V", gl, "glDeleteVertexArraysARB");
        staticToStatic(gl30, "glDeleteVertexArrays", "(Ljava/nio/IntBuffer;)V", gl, "glDeleteVertexArraysARB");
        staticToStatic(gl30, "glIsVertexArray", "(I)Z", gl, "glIsVertexArrayARB");
        // a blit reads what was drawn: the batched geometry first, as the shim's GL30 does for 1.7.10 (these classes have no shim, GL30 none for 1.12.2)
        String blit = "(IIIIIIIIII)V";
        staticToStatic(gl30, "glBlitFramebuffer", blit, gl, "glBlitFramebuffer");
        staticToStatic("org/lwjgl/opengl/ARBFramebufferObject", "glBlitFramebuffer", blit, gl, "glBlitFramebuffer");
        staticToStatic("org/lwjgl/opengl/EXTFramebufferBlit", "glBlitFramebufferEXT", blit, gl, "glBlitFramebuffer");
        // glPopAttrib(GL_COLOR_BUFFER_BIT) brings the choice back; LWJGL 3 also lacks the extension's form with one buffer and ATI's class
        for (String d : new String[] {"(Ljava/nio/IntBuffer;)V", "(I)V"}) {
            staticToStatic(gl20, "glDrawBuffers", d, gl, "glDrawBuffers");
            staticToStatic("org/lwjgl/opengl/ARBDrawBuffers", "glDrawBuffersARB", d, gl, "glDrawBuffers");
            staticToStatic("org/lwjgl/opengl/ATIDrawBuffers", "glDrawBuffersATI", d, gl, "glDrawBuffers");
        }
        // the game's depth buffer by its number, a texture today (SharedDepth)
        for (String[] fbo : new String[][] {{gl30, ""}, {"org/lwjgl/opengl/ARBFramebufferObject", ""}, {"org/lwjgl/opengl/EXTFramebufferObject", "EXT"}}) {
            staticToStatic(fbo[0], "glBindRenderbuffer" + fbo[1], "(II)V", gl, "glBindRenderbuffer");
            staticToStatic(fbo[0], "glFramebufferRenderbuffer" + fbo[1], "(IIII)V", gl, "glFramebufferRenderbuffer");
        }
        // Apple's extension of the same functions: LWJGL 3 has no class for it
        String apple = "org/lwjgl/opengl/APPLEVertexArrayObject";
        staticToStatic(apple, "glBindVertexArrayAPPLE", "(I)V", gl, "glBindVertexArrayARB");
        staticToStatic(apple, "glGenVertexArraysAPPLE", "()I", gl, "glGenVertexArraysARB");
        staticToStatic(apple, "glGenVertexArraysAPPLE", "(Ljava/nio/IntBuffer;)V", gl, "glGenVertexArraysARB");
        staticToStatic(apple, "glDeleteVertexArraysAPPLE", "(I)V", gl, "glDeleteVertexArraysARB");
        staticToStatic(apple, "glDeleteVertexArraysAPPLE", "(Ljava/nio/IntBuffer;)V", gl, "glDeleteVertexArraysARB");
        staticToStatic(apple, "glIsVertexArrayAPPLE", "(I)Z", gl, "glIsVertexArrayARB");
        INVOKES.put("org/lwjgl/opengl/EXTGpuShader4.glVertexAttribIPointerEXT(IIIIJ)V",
                new MethodInsnNode(Opcodes.INVOKESTATIC, "org/lwjgl/opengl/GL30", "glVertexAttribIPointer", "(IIIIJ)V", false));
        staticToStatic("org/lwjgl/LWJGLUtil", "getPlatform", "()I", COMPAT + "LibraryCompat", "lwjglPlatform");
        staticToStatic("org/lwjgl/LWJGLUtil", "getPlatformName", "()Ljava/lang/String;", COMPAT + "LibraryCompat", "lwjglPlatformName");
        // LWJGL 2's org.lwjgl.MemoryUtil and BufferChecks (LWJGL 3: org.lwjgl.system.MemoryUtil and Checks, under other names)
        String mem = "org/lwjgl/system/MemoryUtil";
        for (String b : new String[] {"Ljava/nio/ByteBuffer;", "Ljava/nio/ShortBuffer;", "Ljava/nio/CharBuffer;", "Ljava/nio/IntBuffer;", "Ljava/nio/LongBuffer;",
                "Ljava/nio/FloatBuffer;", "Ljava/nio/DoubleBuffer;"}) {
            staticToStatic("org/lwjgl/MemoryUtil", "getAddress", "(" + b + ")J", mem, "memAddress");
            staticToStatic("org/lwjgl/MemoryUtil", "getAddress", "(" + b + "I)J", mem, "memAddress");
            staticToStatic("org/lwjgl/MemoryUtil", "getAddressSafe", "(" + b + ")J", mem, "memAddressSafe");
            staticToStatic("org/lwjgl/BufferChecks", "checkDirect", "(" + b + ")V", COMPAT + "LibraryCompat", "checkDirect");
        }
        INVOKES.put("org/lwjgl/MemoryUtil.getAddress(Lorg/lwjgl/PointerBuffer;)J",
                new MethodInsnNode(Opcodes.INVOKESTATIC, mem, "memAddress", "(Lorg/lwjgl/system/CustomBuffer;)J", false));
        staticToStatic("org/lwjgl/MemoryUtil", "getAddress0", "(Ljava/nio/Buffer;)J", mem, "memAddress0");
        staticToStatic("org/lwjgl/BufferChecks", "checkFunctionAddress", "(J)V", COMPAT + "LibraryCompat", "checkFunctionAddress");
        staticToStatic("org/lwjgl/opengl/ARBOcclusionQuery", "glGenQueriesARB", "(Ljava/nio/IntBuffer;)V", gl, "glGenQueriesARB");
        staticToStatic("org/lwjgl/opengl/ARBOcclusionQuery", "glDeleteQueriesARB", "(Ljava/nio/IntBuffer;)V", gl, "glDeleteQueriesARB");
        // LWJGL 2 reads of shader state and the float-buffer attribute pointer (virtual shaders: see GlCompat); glClearBuffer is the real glClearBufferfv
        staticToStatic(gl20, "glGetActiveUniformSize", "(II)I", gl, "glGetActiveUniformSize");
        staticToStatic(gl20, "glGetActiveUniformType", "(II)I", gl, "glGetActiveUniformType");
        staticToStatic(gl20, "glGetUniform", "(IILjava/nio/FloatBuffer;)V", gl, "glGetUniformf");
        staticToStatic(gl20, "glGetUniform", "(IILjava/nio/IntBuffer;)V", gl, "glGetUniformi");
        staticToStatic(gl20, "glGetVertexAttrib", "(IILjava/nio/FloatBuffer;)V", gl, "glGetVertexAttribf");
        staticToStatic(gl20, "glGetVertexAttrib", "(IILjava/nio/IntBuffer;)V", gl, "glGetVertexAttribi");
        staticToStatic(gl20, "glVertexAttribPointer", "(IIZILjava/nio/FloatBuffer;)V", gl, "glVertexAttribPointerBuffer");
        // LWJGL 2's other client-memory forms: the type comes from the buffer (and an "unsigned" argument), or is named beside a ByteBuffer
        staticToStatic(gl20, "glVertexAttribPointer", "(IIZILjava/nio/DoubleBuffer;)V", gl, "glVertexAttribPointerBuffer");
        for (String b : new String[] {"ByteBuffer", "ShortBuffer", "IntBuffer"})
            staticToStatic(gl20, "glVertexAttribPointer", "(IIZZILjava/nio/" + b + ";)V", gl, "glVertexAttribPointerBuffer");
        staticToStatic(gl20, "glVertexAttribPointer", "(IIIZILjava/nio/ByteBuffer;)V", gl, "glVertexAttribPointerBuffer");
        INVOKES.put("org/lwjgl/opengl/GL30.glClearBuffer(IILjava/nio/FloatBuffer;)V",
                new MethodInsnNode(Opcodes.INVOKESTATIC, "org/lwjgl/opengl/GL30", "glClearBufferfv", "(IILjava/nio/FloatBuffer;)V", false));
        // OpenAL: LWJGL 2's typed-buffer overloads got explicit suffixes in LWJGL 3 (alListener(int, FloatBuffer) -> alListenerfv)
        String al = "org/lwjgl/openal/AL10";
        staticToStatic(al, "alGetListener", "(ILjava/nio/FloatBuffer;)V", al, "alGetListenerfv");
        staticToStatic(al, "alListener", "(ILjava/nio/FloatBuffer;)V", al, "alListenerfv");
        staticToStatic(al, "alSource", "(IILjava/nio/FloatBuffer;)V", al, "alSourcefv");
        staticToStatic(al, "alSource", "(IILjava/nio/IntBuffer;)V", al, "alSourceiv");
        staticToStatic(al, "alGetSource", "(IILjava/nio/FloatBuffer;)V", al, "alGetSourcefv");
        staticToStatic(al, "alSourcePlay", "(Ljava/nio/IntBuffer;)V", al, "alSourcePlayv");
        staticToStatic(al, "alSourceStop", "(Ljava/nio/IntBuffer;)V", al, "alSourceStopv");
        staticToStatic(al, "alSourcePause", "(Ljava/nio/IntBuffer;)V", al, "alSourcePausev");
        staticToStatic(al, "alSourceRewind", "(Ljava/nio/IntBuffer;)V", al, "alSourceRewindv");
        INVOKES.put(al + ".alIsExtensionPresent(Ljava/lang/String;)Z",
                new MethodInsnNode(Opcodes.INVOKESTATIC, al, "alIsExtensionPresent", "(Ljava/lang/CharSequence;)Z", false));
        // javac widens a byte or short argument to int; Kotlin and some bytecode generators name the narrow overload, which does not exist
        INVOKES.put("java/lang/StringBuilder.append(B)Ljava/lang/StringBuilder;",
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(I)Ljava/lang/StringBuilder;", false));
        INVOKES.put("java/lang/StringBuilder.append(S)Ljava/lang/StringBuilder;",
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(I)Ljava/lang/StringBuilder;", false));
        // LWJGL 3.3.4+ declares memFree per buffer type; the game's 3.3.3 has the one for every Buffer
        for (String buffer : new String[] {"Byte", "Short", "Char", "Int", "Long", "Float", "Double"}) {
            INVOKES.put("org/lwjgl/system/MemoryUtil.memFree(Ljava/nio/" + buffer + "Buffer;)V",
                    new MethodInsnNode(Opcodes.INVOKESTATIC, "org/lwjgl/system/MemoryUtil", "memFree", "(Ljava/nio/Buffer;)V", false));
        }
        // Guava: HostAndPort.getHostText() is getHost() since 20, closeQuietly(Closeable) lost its overload for output streams in 16
        rename("com/google/common/net/HostAndPort", "getHostText", "()Ljava/lang/String;", "getHost");
        staticToStatic("com/google/common/io/Closeables", "closeQuietly", "(Ljava/io/Closeable;)V", COMPAT + "GuavaCompat", "closeQuietly");
        // JNA 3 (Minecraft up to 1.12) passed the hook's lParam as a Pointer, JNA 4+ as LPARAM
        virtualToStatic("com/sun/jna/platform/win32/User32", "CallNextHookEx", "(Lcom/sun/jna/platform/win32/WinUser$HHOOK;I"
                + "Lcom/sun/jna/platform/win32/WinDef$WPARAM;Lcom/sun/jna/Pointer;)Lcom/sun/jna/platform/win32/WinDef$LRESULT;", COMPAT + "JnaCompat");
        // Mixin 0.7: properties were read by name, and a tweaker handed its own jar to the platform by URI
        staticToStatic("org/spongepowered/asm/launch/GlobalProperties", "get", "(Ljava/lang/String;)Ljava/lang/Object;", MIXIN_REGISTRATION, "getProperty");
        virtualToStatic("org/spongepowered/asm/launch/platform/MixinPlatformManager", "addContainer",
                "(Ljava/net/URI;)Lorg/spongepowered/asm/launch/platform/MixinContainer;", MIXIN_REGISTRATION);
        // fastutil 8: ObjectCollection.rem(Object) is gone (remove(Object) has the same meaning on an object list)
        rename("it/unimi/dsi/fastutil/objects/ObjectArrayList", "rem", "(Ljava/lang/Object;)Z", "remove");
        // authlib 6: joinServer takes the profile id, hasJoinedServer the profile name (both threw the same AuthenticationException)
        virtualToStatic("com/mojang/authlib/minecraft/MinecraftSessionService", "joinServer",
                "(Lcom/mojang/authlib/GameProfile;Ljava/lang/String;Ljava/lang/String;)V", COMPAT + "LibraryCompat");
        INVOKES.put("com/mojang/authlib/yggdrasil/YggdrasilMinecraftSessionService.joinServer(Lcom/mojang/authlib/GameProfile;Ljava/lang/String;Ljava/lang/String;)V",
                new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "LibraryCompat", "joinServer",
                        "(Lcom/mojang/authlib/minecraft/MinecraftSessionService;Lcom/mojang/authlib/GameProfile;Ljava/lang/String;Ljava/lang/String;)V", false));
        INVOKES.put("com/mojang/authlib/yggdrasil/YggdrasilMinecraftSessionService.hasJoinedServer(Lcom/mojang/authlib/GameProfile;Ljava/lang/String;Ljava/net/InetAddress;)Lcom/mojang/authlib/GameProfile;",
                new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "LibraryCompat", "hasJoinedServer",
                        "(Lcom/mojang/authlib/minecraft/MinecraftSessionService;Lcom/mojang/authlib/GameProfile;Ljava/lang/String;Ljava/net/InetAddress;)Lcom/mojang/authlib/GameProfile;", false));
        // Guava 17 -> 32: TypeToken.isAssignableFrom was renamed isSupertypeOf.
        rename("com/google/common/reflect/TypeToken", "isAssignableFrom", "(Lcom/google/common/reflect/TypeToken;)Z", "isSupertypeOf");
        rename("com/google/common/reflect/TypeToken", "isAssignableFrom", "(Ljava/lang/reflect/Type;)Z", "isSupertypeOf");
        // authlib 1.5 -> 6: profile completeness and property filling moved.
        virtualToStatic("com/mojang/authlib/GameProfile", "isComplete", "()Z", COMPAT + "LibraryCompat");
        // ... and a profile could be without an id
        virtualToStatic("com/mojang/authlib/GameProfile", "getId", "()Ljava/util/UUID;", COMPAT + "GameProfileCompat");
        // authlib 6: Property is a record.
        virtualToStatic("com/mojang/authlib/properties/Property", "getName", "()Ljava/lang/String;", COMPAT + "LibraryCompat");
        virtualToStatic("com/mojang/authlib/properties/Property", "getValue", "()Ljava/lang/String;", COMPAT + "LibraryCompat");
        virtualToStatic("com/mojang/authlib/properties/Property", "getSignature", "()Ljava/lang/String;", COMPAT + "LibraryCompat");
        // text2speech: say(String) became say(String, boolean).
        virtualToStatic("com/mojang/text2speech/Narrator", "say", "(Ljava/lang/String;)V", COMPAT + "LibraryCompat");
        // authlib 6 dropped Agent (the "minecraft" agent argument), the (Proxy, clientToken) service constructor and the old
        // lookup callback's onProfileLookupFailed(GameProfile, Exception); iChunUtil's profile lookups (Morph, ...) use all three.
        INVOKES.put("com/mojang/authlib/GameProfileRepository.findProfilesByNames([Ljava/lang/String;Lcom/mojang/authlib/Agent;Lcom/mojang/authlib/ProfileLookupCallback;)V",
                new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "LibraryCompat", "findProfilesByNames",
                        "(Lcom/mojang/authlib/GameProfileRepository;[Ljava/lang/String;Ljava/lang/Object;Lcom/mojang/authlib/ProfileLookupCallback;)V", false));
        virtualToStatic("com/mojang/authlib/minecraft/MinecraftSessionService", "fillProfileProperties",
                "(Lcom/mojang/authlib/GameProfile;Z)Lcom/mojang/authlib/GameProfile;", COMPAT + "LibraryCompat");
    }

    private JavaCompatRedirects() {}

    /**
     * Classes a library copies out of its own jar to run them where Legacy Connector's classes are not visible: Byte Buddy's agent
     * {@code Installer} (shaded or not) is written into an agent jar the JVM loads on the system class loader, so a redirect to
     * {@code ReflectionCompat} in it failed with NoClassDefFoundError (Solaris's runtime agent). It only reads its own public static
     * field, which plain reflection allows on every Java version.
     */
    static boolean runsOutsideTheGame(String internalName) {
        return internalName != null && (internalName.equals("net/bytebuddy/agent/Installer") || internalName.endsWith("/net/bytebuddy/agent/Installer"));
    }

    private static final String MIXIN_LAUNCHWRAPPER_SERVICE = "org/spongepowered/asm/service/mojang/MixinServiceLaunchWrapper";
    private static final String MIXIN_GLOBAL_KEYS = "org/spongepowered/asm/launch/GlobalProperties$Keys";
    /** The blackboard keys of Mixin's LaunchWrapper service, by field name (Mixin 0.7/0.8: {@code Keys.of("TweakClasses")}...). */
    private static final Map<String, String> MIXIN_LAUNCHWRAPPER_KEYS = Map.of("BLACKBOARD_KEY_TWEAKCLASSES", "TweakClasses",
            "BLACKBOARD_KEY_TWEAKS", "Tweaks");

    /** Guava 17's {@code CharMatcher} constants and the factory methods that replaced them. */
    private static final Map<String, String> CHAR_MATCHER_CONSTANTS = Map.ofEntries(
            Map.entry("WHITESPACE", "whitespace"), Map.entry("BREAKING_WHITESPACE", "breakingWhitespace"), Map.entry("ASCII", "ascii"),
            Map.entry("DIGIT", "digit"), Map.entry("JAVA_DIGIT", "javaDigit"), Map.entry("JAVA_LETTER", "javaLetter"),
            Map.entry("JAVA_LETTER_OR_DIGIT", "javaLetterOrDigit"), Map.entry("JAVA_UPPER_CASE", "javaUpperCase"),
            Map.entry("JAVA_LOWER_CASE", "javaLowerCase"), Map.entry("JAVA_ISO_CONTROL", "javaIsoControl"), Map.entry("INVISIBLE", "invisible"),
            Map.entry("SINGLE_WIDTH", "singleWidth"), Map.entry("ANY", "any"), Map.entry("NONE", "none"));

    private static void virtualToStatic(String owner, String name, String desc, String target) {
        String staticDesc = "(L" + owner + ";" + desc.substring(1);
        INVOKES.put(owner + "." + name + desc, new MethodInsnNode(Opcodes.INVOKESTATIC, target, name, staticDesc, false));
    }

    /** A call on a script engine: {@code type} is the interface the static replacement takes, whatever type the caller holds. */
    private static void script(String owner, String name, String desc, String type) {
        INVOKES.put(owner + "." + name + desc, new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "ScriptEngineCompat", name, "(L" + type + ";" + desc.substring(1), false));
    }

    /** Same call shape, new name (virtual stays virtual). */
    private static void rename(String owner, String name, String desc, String newName) {
        INVOKES.put(owner + "." + name + desc, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, newName, desc, false));
    }

    /** Library classes whose public constructor became a factory method: owner -> factory name. */
    private static final Map<String, String> CONSTRUCTOR_FACTORIES = Map.of(
            "com/google/common/base/Stopwatch", "createUnstarted",
            // Netty 4.0 -> 4.1: new AttributeKey(name) -> AttributeKey.valueOf(name)
            "io/netty/util/AttributeKey", "valueOf",
            // LWJGL 2 -> 3: new PointerBuffer(ByteBuffer) -> PointerBuffer.create(ByteBuffer) (GTNH Lib's MemoryStack)
            "org/lwjgl/PointerBuffer", "create");

    /** Library constructors with other parameters today: owner + descriptor -> factory in LibraryCompat. */
    private static final Map<String, String> LIBRARY_CONSTRUCTORS = Map.of(
            // Gson before 2.10: LinkedTreeMap(comparator), now with a flag for null values
            "com/google/gson/internal/LinkedTreeMap(Ljava/util/Comparator;)V", "linkedTreeMap");

    private static void staticToStatic(String owner, String name, String desc, String target, String targetName) {
        INVOKES.put(owner + "." + name + desc, new MethodInsnNode(Opcodes.INVOKESTATIC, target, targetName, desc, false));
    }

    /** A JDK throwable, or a class named like one (a mod's own exception type): the static helper takes a Throwable. */
    /** OpenAL classes whose calls need a context ({@code AL10}, {@code AL11}, the {@code AL_} extensions, effects), not {@code ALC10} and the like, which make one. */
    private static boolean needsOpenAlContext(String owner) {
        if (owner.startsWith("legacyconnector/")) return owner.contains("/org/lwjgl/openal/EFX");
        if (!owner.startsWith("org/lwjgl/openal/")) return false;
        String name = owner.substring("org/lwjgl/openal/".length());
        return !name.startsWith("ALC") && !name.equals("AL");
    }

    private static boolean openAlReady(AbstractInsnNode before) {
        return before instanceof MethodInsnNode m && m.name.equals("ready") && m.owner.equals(COMPAT + "OpenAlCompat");
    }

    private static boolean isThrowableType(String owner) {
        if (owner.equals("java/lang/Thread")) return false;
        return owner.startsWith("java/") && (owner.endsWith("Exception") || owner.endsWith("Error") || owner.endsWith("Throwable"))
                || !owner.startsWith("java/") && (owner.endsWith("Exception") || owner.endsWith("Error"));
    }

    private static final String MOVED = "Llegacyconnector_extra/";

    /**
     * The redirect of a library's method, null for none. A jar that brings the library has the classes the game's release lacks in a package of its own, and
     * the call then names those ({@code Futures.immediateCheckedFuture} and its {@code CheckedFuture}): it is still that method.
     */
    private static MethodInsnNode redirect(String owner, String name, String desc) {
        MethodInsnNode target = INVOKES.get(owner + "." + name + desc);
        if (target != null || !desc.contains(MOVED)) return target;
        StringBuilder original = new StringBuilder();
        int from = 0;
        for (int at; (at = desc.indexOf(MOVED, from)) >= 0; ) {
            original.append(desc, from, at + 1);
            from = desc.indexOf('/', at + MOVED.length()) + 1; // behind the jar's own folder
        }
        return INVOKES.get(owner + "." + name + original.append(desc, from, desc.length()));
    }

    /**
     * Method references to a redirected library method ({@code Property::getValue} in a lambda's bootstrap arguments) take the redirect the call
     * would: a virtual method turned static becomes a static handle whose first parameter is the receiver (LambdaMetafactory accepts it, the
     * lambda's own type is unchanged), a renamed method a handle of the new name. Super calls ({@code invokespecial}) stay, as for calls.
     *
     * @return the number of handles rewritten
     */
    static int redirectHandles(InvokeDynamicInsnNode indy) {
        int count = 0;
        for (int i = 0; i < indy.bsmArgs.length; i++) {
            if (!(indy.bsmArgs[i] instanceof Handle h)) continue;
            int tag = h.getTag();
            if (tag != Opcodes.H_INVOKEVIRTUAL && tag != Opcodes.H_INVOKEINTERFACE && tag != Opcodes.H_INVOKESTATIC) continue;
            MethodInsnNode target = redirect(h.getOwner(), h.getName(), h.getDesc());
            if (target == null) continue;
            int newTag = switch (target.getOpcode()) {
                case Opcodes.INVOKESTATIC -> Opcodes.H_INVOKESTATIC;
                case Opcodes.INVOKEVIRTUAL -> tag == Opcodes.H_INVOKESTATIC ? -1 : Opcodes.H_INVOKEVIRTUAL;
                case Opcodes.INVOKEINTERFACE -> tag == Opcodes.H_INVOKESTATIC ? -1 : Opcodes.H_INVOKEINTERFACE;
                default -> -1;
            };
            if (newTag < 0) continue;
            indy.bsmArgs[i] = new Handle(newTag, target.owner, target.name, target.desc, target.itf);
            count++;
        }
        return count;
    }

    /** @return number of rewritten call sites */
    public static int apply(ClassNode node) {
        if (runsOutsideTheGame(node.name)) return 0;
        int count = guardDeserialization(node);
        for (MethodNode method : node.methods) {
            InsnList insns = method.instructions;
            count += dialogOwners(insns);
            for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof InvokeDynamicInsnNode indy) {
                    count += redirectHandles(indy);
                    continue;
                }
                if (insn instanceof MethodInsnNode call && typedToArray(method, call)) {
                    count++;
                    continue;
                }
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals("printStackTrace")
                        && call.desc.equals("()V") && isThrowableType(call.owner)) {
                    // a legacy mod printing the same stack trace every tick (a tile entity's caught error) floods the log: the trace prints a few
                    // times, then once per power of ten with the count (ThrowableCompat)
                    MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "ThrowableCompat", "printStackTrace", "(Ljava/lang/Throwable;)V", false);
                    insns.set(call, replacement);
                    insn = replacement;
                    count++;
                    continue;
                }
                if (insn instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && needsOpenAlContext(call.owner) && !openAlReady(call.getPrevious())) {
                    insns.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "OpenAlCompat", "ready", "()V", false));
                    count++;
                }
                if (insn instanceof MethodInsnNode call) {
                    AbstractInsnNode scan = classScan(insns, call, node.name);
                    if (scan != null) {
                        insn = scan;
                        count++;
                        continue;
                    }
                    MethodInsnNode target = redirect(call.owner, call.name, call.desc);
                    // Only virtual call sites are rewritten for virtual methods; super calls stay intact.
                    if (target != null && (call.getOpcode() != Opcodes.INVOKESPECIAL || call.owner.equals("org/apache/logging/log4j/core/Logger"))) {
                        MethodInsnNode replacement = (MethodInsnNode) target.clone(null);
                        insns.set(call, replacement);
                        insn = replacement;
                        count++;
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                            && call.owner.equals("com/mojang/authlib/GameProfile") && call.desc.equals("(Ljava/util/UUID;Ljava/lang/String;)V")) {
                        // Old authlib allowed a null id (or name), e.g. mods' fake players "[Railcraft]"; today it throws.
                        // The arguments are fixed in place (NEW/DUP stay, so stack map frames are unaffected):
                        // [id, name] -> DUP2, fixId -> [id, name, id'] -> DUP_X2, POP, SWAP, POP -> [id', name] -> fixName.
                        InsnList fix = new InsnList();
                        fix.add(new InsnNode(Opcodes.DUP2));
                        fix.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "GameProfileCompat", "id", "(Ljava/util/UUID;Ljava/lang/String;)Ljava/util/UUID;", false));
                        fix.add(new InsnNode(Opcodes.DUP_X2));
                        fix.add(new InsnNode(Opcodes.POP));
                        fix.add(new InsnNode(Opcodes.SWAP));
                        fix.add(new InsnNode(Opcodes.POP));
                        fix.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "GameProfileCompat", "name", "(Ljava/lang/String;)Ljava/lang/String;", false));
                        insns.insertBefore(call, fix);
                        method.maxStack += 2;
                        count++;
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                            && call.owner.equals("com/mojang/authlib/yggdrasil/YggdrasilAuthenticationService")
                            && call.desc.equals("(Ljava/net/Proxy;Ljava/lang/String;)V")) {
                        // new YggdrasilAuthenticationService(proxy, clientToken) -> new YggdrasilAuthenticationService(proxy)
                        AbstractInsnNode replaced = rewriteConstructor(insns, call, "yggdrasilService", COMPAT + "LibraryCompat");
                        if (replaced != null) {
                            insn = replaced;
                            count++;
                        }
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>") && method.name.equals("<init>")
                            && call.owner.equals("org/objectweb/asm/commons/MethodRemapper") && call.owner.equals(node.superName)
                            && (call.desc.equals("(ILjava/lang/String;Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V")
                            || call.desc.equals("(IILjava/lang/String;Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V"))) {
                        // subclass of ASM 5's RemappingMethodAdapter: super(access, desc, mv, remapper) -> super(mv, remapper), dropping the leading arguments
                        int tmp = method.maxLocals;
                        method.maxLocals += 2;
                        boolean api = call.desc.startsWith("(II");
                        InsnList fix = new InsnList();
                        fix.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ASTORE, tmp));
                        fix.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ASTORE, tmp + 1));
                        fix.add(new InsnNode(Opcodes.POP));
                        fix.add(new InsnNode(Opcodes.POP));
                        if (api) fix.add(new InsnNode(Opcodes.POP));
                        fix.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, tmp + 1));
                        fix.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, tmp));
                        insns.insertBefore(call, fix);
                        call.desc = "(Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V";
                        count++;
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                            && call.owner.equals("org/objectweb/asm/commons/MethodRemapper") && !node.name.equals(call.owner)
                            && (call.desc.equals("(ILjava/lang/String;Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V")
                            || call.desc.equals("(IILjava/lang/String;Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V"))) {
                        // ASM 5's RemappingMethodAdapter(access, desc, mv, remapper) became MethodRemapper(mv, remapper)
                        AbstractInsnNode replaced = rewriteConstructor(insns, call, "methodRemapper", COMPAT + "LibraryCompat");
                        if (replaced != null) {
                            insn = replaced;
                            count++;
                        }
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>") && call.desc.equals("()V")
                            && (call.owner.equals("org/yaml/snakeyaml/constructor/SafeConstructor") || call.owner.equals("org/yaml/snakeyaml/representer/Representer"))
                            && !node.name.equals(call.owner)) {
                        // SnakeYAML 1.x no-argument constructors (also as a subclass's super()) need LoaderOptions / DumperOptions since 2.0
                        boolean loader = call.owner.endsWith("SafeConstructor");
                        String opts = loader ? "org/yaml/snakeyaml/LoaderOptions" : "org/yaml/snakeyaml/DumperOptions";
                        InsnList fix = new InsnList();
                        fix.add(new TypeInsnNode(Opcodes.NEW, opts));
                        fix.add(new InsnNode(Opcodes.DUP));
                        fix.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, opts, "<init>", "()V", false));
                        insns.insertBefore(call, fix);
                        call.desc = "(L" + opts + ";)V";
                        method.maxStack += 3;
                        count++;
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("calculateScalarStyle")
                            && call.owner.equals("org/yaml/snakeyaml/DumperOptions")) {
                        // DumperOptions.calculateScalarStyle (an override hook of SnakeYAML 1.x) is gone: the requested style stays, [this, analysis, style] -> [style]
                        InsnList fix = new InsnList();
                        fix.add(new InsnNode(Opcodes.SWAP));
                        fix.add(new InsnNode(Opcodes.POP));
                        fix.add(new InsnNode(Opcodes.SWAP));
                        fix.add(new InsnNode(Opcodes.POP));
                        AbstractInsnNode prev = call.getPrevious();
                        insns.insertBefore(call, fix);
                        insns.remove(call);
                        insn = prev == null ? insns.getFirst() : prev;
                        count++;
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                            && CONSTRUCTOR_REDIRECTS.containsKey(call.owner + call.desc)) {
                        // new ZipFile(file) / new JarFile(file) -> ModJarFiles (a subclass's super(..) call has no NEW and stays)
                        AbstractInsnNode replaced = rewriteConstructor(insns, call, CONSTRUCTOR_REDIRECTS.get(call.owner + call.desc), COMPAT + "ModJarFiles");
                        if (replaced != null) {
                            insn = replaced;
                            count++;
                        }
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                            && call.owner.equals("java/io/File") && !call.desc.equals("(Ljava/net/URI;)V") && straight(call)) {
                        // a settings file the mod refused is its own copy (OwnConfigFiles); a subclass's super(..) call has no NEW and stays
                        AbstractInsnNode replaced = rewriteConstructor(insns, call, "file", COMPAT + "FileCompat");
                        if (replaced != null) {
                            insn = replaced;
                            count++;
                        }
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                            && LIBRARY_CONSTRUCTORS.containsKey(call.owner + call.desc)) {
                        AbstractInsnNode replaced = rewriteConstructor(insns, call, LIBRARY_CONSTRUCTORS.get(call.owner + call.desc), COMPAT + "LibraryCompat");
                        if (replaced != null) {
                            insn = replaced;
                            count++;
                        }
                    } else if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                            && CONSTRUCTOR_FACTORIES.containsKey(call.owner) && !node.name.equals(call.owner)) {
                        // new Stopwatch(...) -> Stopwatch.createUnstarted(...), new AttributeKey(n) -> AttributeKey.valueOf(n)
                        AbstractInsnNode replaced = rewriteConstructor(insns, call, CONSTRUCTOR_FACTORIES.get(call.owner));
                        if (replaced != null) {
                            insn = replaced;
                            count++;
                        }
                    }
                } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
                        && field.owner.equals("com/sun/jna/Pointer") && field.name.equals("SIZE") && field.desc.equals("I")) {
                    // JNA 5 keeps the pointer size on Native only
                    field.owner = "com/sun/jna/Native";
                    field.name = "POINTER_SIZE";
                    count++;
                } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
                        && field.owner.equals("com/mojang/authlib/Agent")) {
                    // authlib 6 has no Agent; the value is only passed to the (redirected) lookup calls, which ignore it.
                    InsnNode replacement = new InsnNode(Opcodes.ACONST_NULL);
                    insns.set(field, replacement);
                    insn = replacement;
                    count++;
                } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
                        && field.owner.equals(MIXIN_LAUNCHWRAPPER_SERVICE) && MIXIN_LAUNCHWRAPPER_KEYS.containsKey(field.name)
                        && field.desc.equals("L" + MIXIN_GLOBAL_KEYS + ";")) {
                    // MixinServiceLaunchWrapper.BLACKBOARD_KEY_TWEAKCLASSES -> GlobalProperties.Keys.of("TweakClasses"): reading the key
                    // initialises the LaunchWrapper service of the host's Mixin, which links against LaunchClassLoader (absent here), so
                    // GTNHLib's coremod failed with NoClassDefFoundError. The key itself is just its name.
                    MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, MIXIN_GLOBAL_KEYS, "of",
                            "(Ljava/lang/String;)L" + MIXIN_GLOBAL_KEYS + ";", false);
                    insns.insertBefore(field, new org.objectweb.asm.tree.LdcInsnNode(MIXIN_LAUNCHWRAPPER_KEYS.get(field.name)));
                    insns.set(field, replacement);
                    insn = replacement;
                    count++;
                } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
                        && field.owner.equals("com/google/common/base/CharMatcher") && CHAR_MATCHER_CONSTANTS.containsKey(field.name)) {
                    // CharMatcher.WHITESPACE -> CharMatcher.whitespace()
                    MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, field.owner, CHAR_MATCHER_CONSTANTS.get(field.name),
                            "()Lcom/google/common/base/CharMatcher;", false);
                    insns.set(field, replacement);
                    insn = replacement;
                    count++;
                } else if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.CHECKCAST
                        && type.desc.endsWith("/net/minecraft/launchwrapper/LaunchClassLoader") && type.desc.startsWith("legacyconnector/")) {
                    // (LaunchClassLoader) getClass().getClassLoader(): modlauncher's loader is no LaunchClassLoader.
                    MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, type.desc, "mcc$cast",
                            "(Ljava/lang/Object;)L" + type.desc + ";", false);
                    insns.set(type, replacement);
                    insn = replacement;
                    count++;
                } else if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.INSTANCEOF
                        && type.desc.equals("legacyconnector/v1_12_2/net/minecraft/launchwrapper/LaunchClassLoader")) {
                    // 1.12 code detects the game by its class loader (Cyclops Core: any other loader means "no game", and then every side
                    // counts as the client, so Integrated Dynamics failed on a dedicated server)
                    MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, type.desc, "mcc$isInstance", "(Ljava/lang/Object;)Z", false);
                    insns.set(type, replacement);
                    insn = replacement;
                    count++;
                } else if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.INSTANCEOF
                        && type.desc.startsWith("legacyconnector") && type.desc.endsWith("/net/minecraft/server/ThreadMinecraftServer")) {
                    // Thread.currentThread() instanceof ThreadMinecraftServer: how 1.3 to 1.6.4 code asks for the server's side
                    MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_6_4/bridge/ServerThreads", "isServerThread",
                            "(Ljava/lang/Object;)Z", false);
                    insns.set(type, replacement);
                    insn = replacement;
                    count++;
                } else if (insn instanceof TypeInsnNode type && type.getOpcode() == Opcodes.CHECKCAST
                        && type.desc.equals("java/net/URLClassLoader")) {
                    // Java 9+: the app/system class loader is no longer a URLClassLoader.
                    MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "JdkCompat", "asURLClassLoader",
                            "(Ljava/lang/Object;)Ljava/net/URLClassLoader;", false);
                    insns.set(type, replacement);
                    insn = replacement;
                    count++;
                }
            }
        }
        count += addFilterLifeCycle(node);
        return count;
    }

    /**
     * Up to Java 8, {@code Arrays.asList(...).toArray()} returned the backing array with its own type, and code cast it straight to
     * that type ({@code (Integer[]) list.toArray()}: RedPower's power search). Since Java 9 it is always an {@code Object[]} and the cast
     * fails. A {@code java.util} collection's {@code toArray()} followed by a cast to a typed array becomes {@code toArray(new T[0])},
     * which gives that type for every collection. The added array argument needs one more operand stack slot (the classes are written
     * without recomputing maxs: a getter {@code return (T[]) list.toArray();} with max stack 1 failed verification, #244).
     */
    /**
     * A bundled ClassGraph's {@code scan()} and the {@code close()} of its result go through compat/jdk/ClassScans, which hands the result of the same scan
     * out again. The library's own classes stay as they are. Returns the last instruction written, or null for another call.
     */
    static AbstractInsnNode classScan(InsnList insns, MethodInsnNode call, String in) {
        if (call.getOpcode() != Opcodes.INVOKEVIRTUAL || in.contains("classgraph/")) return null;
        if (call.name.equals("scan") && call.owner.endsWith("classgraph/ClassGraph") && call.desc.startsWith("()L")) {
            MethodInsnNode scan = new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "ClassScans", "scan", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
            TypeInsnNode cast = new TypeInsnNode(Opcodes.CHECKCAST, call.desc.substring(3, call.desc.length() - 1));
            insns.set(call, scan);
            insns.insert(scan, cast);
            return cast;
        }
        if (call.name.equals("close") && call.owner.endsWith("classgraph/ScanResult") && call.desc.equals("()V")) {
            MethodInsnNode close = new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "ClassScans", "close", "(Ljava/lang/Object;)V", false);
            insns.set(call, close);
            return close;
        }
        return null;
    }

    private static boolean typedToArray(MethodNode method, MethodInsnNode call) {
        InsnList insns = method.instructions;
        // collections only: a stream's toArray() gave an Object[] on Java 8 too, and Stream has no toArray(Object[]) (Embers' CraftTweaker getters)
        if (!call.name.equals("toArray") || !call.desc.equals("()[Ljava/lang/Object;") || !call.owner.startsWith("java/util/")
                || call.owner.startsWith("java/util/stream/")) return false;
        AbstractInsnNode next = call.getNext();
        while (next != null && next.getOpcode() < 0) next = next.getNext();
        if (!(next instanceof org.objectweb.asm.tree.TypeInsnNode cast) || cast.getOpcode() != Opcodes.CHECKCAST) return false;
        if (!cast.desc.startsWith("[") || cast.desc.equals("[Ljava/lang/Object;") || cast.desc.length() < 3) return false;
        String element = cast.desc.substring(1);
        if (element.startsWith("L")) element = element.substring(1, element.length() - 1);
        else if (!element.startsWith("[")) return false; // primitive arrays are not what toArray returns
        InsnList fix = new InsnList();
        fix.add(new InsnNode(Opcodes.ICONST_0));
        fix.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.ANEWARRAY, element));
        insns.insertBefore(call, fix);
        call.desc = "([Ljava/lang/Object;)[Ljava/lang/Object;";
        method.maxStack += 1;
        return true;
    }

    private static final String LOG4J_FILTER = "org/apache/logging/log4j/core/Filter";

    /**
     * log4j 2.0-beta9's {@code Filter} had no life cycle; later versions extend {@code LifeCycle}, and log4j calls {@code stop()} on every
     * filter when the game shuts down (DragonAPI's ItemBlockMismatchFilter: an AbstractMethodError in the shutdown hook, printed by every
     * server stop). A class that implements Filter itself gets the five methods, as an always-started filter.
     */
    private static int addFilterLifeCycle(ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 || node.interfaces == null || !node.interfaces.contains(LOG4J_FILTER)) return 0;
        int added = addFilterArities(node);
        for (MethodNode m : node.methods) if (m.name.equals("stop") && m.desc.equals("()V")) return added;
        return added + addLifeCycleMethods(node);
    }

    private static final String FILTER_HEAD = "(Lorg/apache/logging/log4j/core/Logger;Lorg/apache/logging/log4j/Level;Lorg/apache/logging/log4j/Marker;"
            + "Ljava/lang/String;";
    private static final String FILTER_RESULT = ")Lorg/apache/logging/log4j/core/Filter$Result;";

    /**
     * log4j 2.6 added {@code filter(logger, level, marker, message, p0 .. p9)} overloads with one to ten parameters, which a logger calls for a
     * parameterized message instead of the varargs one; a beta9 filter has only {@code filter(..., String, Object...)} (DragonAPI's log
     * filters: an AbstractMethodError on the first such log call). A class that implements Filter itself and has the varargs method gets each
     * missing overload, packing its parameters into an array for the varargs method.
     */
    static int addFilterArities(ClassNode node) {
        String varargs = FILTER_HEAD + "[Ljava/lang/Object;" + FILTER_RESULT;
        java.util.Set<String> have = new java.util.HashSet<>();
        for (MethodNode m : node.methods) if (m.name.equals("filter")) have.add(m.desc);
        if (!have.contains(varargs)) return 0;
        int added = 0;
        for (int n = 1; n <= 10; n++) {
            String desc = FILTER_HEAD + "Ljava/lang/Object;".repeat(n) + FILTER_RESULT;
            if (have.contains(desc)) continue;
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "filter", desc, null, null);
            InsnList insns = m.instructions;
            insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
            for (int slot = 1; slot <= 4; slot++) insns.add(new VarInsnNode(Opcodes.ALOAD, slot));
            insns.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, n));
            insns.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
            for (int i = 0; i < n; i++) {
                insns.add(new InsnNode(Opcodes.DUP));
                insns.add(new org.objectweb.asm.tree.IntInsnNode(Opcodes.BIPUSH, i));
                insns.add(new VarInsnNode(Opcodes.ALOAD, 5 + i));
                insns.add(new InsnNode(Opcodes.AASTORE));
            }
            insns.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "filter", varargs, false));
            insns.add(new InsnNode(Opcodes.ARETURN));
            m.maxStack = 9;
            m.maxLocals = 5 + n;
            node.methods.add(m);
            added++;
        }
        return added;
    }

    private static int addLifeCycleMethods(ClassNode node) {
        for (String[] def : new String[][] {{"initialize", "()V"}, {"start", "()V"}, {"stop", "()V"}}) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, def[0], def[1], null, null);
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            m.maxStack = 0;
            m.maxLocals = 1;
            node.methods.add(m);
        }
        for (Object[] def : new Object[][] {{"isStarted", Opcodes.ICONST_1}, {"isStopped", Opcodes.ICONST_0}}) {
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, (String) def[0], "()Z", null, null);
            m.instructions.add(new InsnNode((Integer) def[1]));
            m.instructions.add(new InsnNode(Opcodes.IRETURN));
            m.maxStack = 1;
            m.maxLocals = 1;
            node.methods.add(m);
        }
        MethodNode state = new MethodNode(Opcodes.ACC_PUBLIC, "getState", "()Lorg/apache/logging/log4j/core/LifeCycle$State;", null, null);
        state.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETSTATIC, "org/apache/logging/log4j/core/LifeCycle$State", "STARTED",
                "Lorg/apache/logging/log4j/core/LifeCycle$State;"));
        state.instructions.add(new InsnNode(Opcodes.ARETURN));
        state.maxStack = 1;
        state.maxLocals = 1;
        node.methods.add(state);
        return 6;
    }

    /**
     * Stack map frames inside the arguments of a {@code new T(...)} (a conditional argument) hold the uninitialized object as a verification
     * type naming the NEW instruction; once the NEW is replaced by a factory call that entry is gone (the JVM rejects the class with "bad offset
     * for Uninitialized"), so the entries are taken out of the frames. Both slots (NEW and DUP) go.
     */
    private static final String DESERIALIZATION = COMPAT + "LegacyDeserialization";
    private static final String OIS = "java/io/ObjectInputStream";

    /**
     * Puts hosted code's Java deserialization behind the layer's filter ({@code compat/jdk/LegacyDeserialization}, deny by default):
     * {@code new ObjectInputStream(in)} becomes its factory, the super call of the mod's own {@code ObjectInputStream} subclass is followed by
     * the guard, {@code setObjectInputFilter} keeps the guard and adds the mod's filter, and commons-lang3's
     * {@code SerializationUtils.deserialize} (commons-lang 2 is relocated to it before this runs) reads through a guarded stream. Every
     * rewrite keeps the operand stack shape, so no frame needs recomputing; the caller is found on the stack at run time. Runs for every
     * legacy version (both pipelines).
     */
    public static int guardDeserialization(ClassNode node) {
        if (runsOutsideTheGame(node.name) || node.name.startsWith(COMPAT)) return 0;
        int count = 0;
        boolean subclass = OIS.equals(node.superName);
        for (MethodNode method : node.methods) {
            InsnList insns = method.instructions;
            for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>") && call.owner.equals(OIS)
                        && call.desc.equals("(Ljava/io/InputStream;)V")) {
                    AbstractInsnNode replaced = rewriteConstructor(insns, call, "objectInputStream", DESERIALIZATION);
                    if (replaced != null) {
                        insn = replaced;
                        count++;
                    } else if (subclass && method.name.equals("<init>")) {
                        // super(in) of the mod's own subclass: the stream is built; guard it before the constructor goes on
                        InsnList guard = new InsnList();
                        guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, DESERIALIZATION, "guard", "(L" + OIS + ";)V", false));
                        AbstractInsnNode last = guard.getLast();
                        insns.insert(call, guard);
                        insn = last;
                        count++;
                    }
                } else if ((call.getOpcode() == Opcodes.INVOKEVIRTUAL) && call.name.equals("setObjectInputFilter")
                        && call.desc.equals("(Ljava/io/ObjectInputFilter;)V")) {
                    insns.set(call, insn = new MethodInsnNode(Opcodes.INVOKESTATIC, DESERIALIZATION, "setObjectInputFilter",
                            "(L" + OIS + ";Ljava/io/ObjectInputFilter;)V", false));
                    count++;
                } else if (call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals("org/apache/commons/lang3/SerializationUtils")
                        && call.name.equals("deserialize")
                        && (call.desc.equals("(Ljava/io/InputStream;)Ljava/lang/Object;") || call.desc.equals("([B)Ljava/lang/Object;"))) {
                    insns.set(call, insn = new MethodInsnNode(Opcodes.INVOKESTATIC, DESERIALIZATION, "deserialize", call.desc, false));
                    count++;
                }
            }
        }
        return count;
    }

    private static void dropUninitializedFrames(InsnList insns, TypeInsnNode newInsn) {
        java.util.Set<Object> labels = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (AbstractInsnNode p = newInsn.getPrevious(); p != null && p.getOpcode() == -1; p = p.getPrevious()) {
            if (p instanceof org.objectweb.asm.tree.LabelNode l) labels.add(l);
        }
        if (labels.isEmpty()) return;
        for (AbstractInsnNode n = insns.getFirst(); n != null; n = n.getNext()) {
            if (!(n instanceof org.objectweb.asm.tree.FrameNode f)) continue;
            if (f.stack != null) f.stack.removeIf(labels::contains);
            if (f.local != null && f.type == Opcodes.F_FULL) f.local.removeIf(labels::contains);
            if (f.type == Opcodes.F_SAME1 && f.stack != null && f.stack.isEmpty()) f.type = Opcodes.F_SAME;
        }
    }

    private static final String FRAME = "javax/swing/JFrame";
    /** What a method does to the window it makes only to put a message in front of: nothing of it is left without a window. */
    private static final java.util.Set<String> OWNER_CALLS = java.util.Set.of("setVisible(Z)V", "setUndecorated(Z)V", "setLocationRelativeTo(Ljava/awt/Component;)V",
            "setAlwaysOnTop(Z)V", "setFocusable(Z)V", "setResizable(Z)V", "setSize(II)V", "setLocation(II)V", "setTitle(Ljava/lang/String;)V", "toFront()V", "toBack()V",
            "requestFocus()V", "dispose()V");

    /**
     * A window made only as the owner of a message box: the game runs headless, where the window's constructor throws before the message is asked for, and the
     * mod's text was lost (IndustrialCraft 2's error window). The message box goes to {@code DialogCompat}, which takes no owner for one.
     */
    private static int dialogOwners(InsnList insns) {
        boolean message = false;
        List<MethodInsnNode> frame = new ArrayList<>();
        for (AbstractInsnNode p = insns.getFirst(); p != null; p = p.getNext()) {
            if (!(p instanceof MethodInsnNode call)) continue;
            if (call.owner.equals("javax/swing/JOptionPane") && call.name.startsWith("show") && redirect(call.owner, call.name, call.desc) != null) message = true;
            if (!call.owner.equals(FRAME)) continue;
            boolean made = call.name.equals("<init>") && (call.desc.equals("()V") || call.desc.equals("(Ljava/lang/String;)V")) && straight(call);
            if (!made && !OWNER_CALLS.contains(call.name + call.desc)) return 0;
            frame.add(call);
        }
        if (!message) return 0;
        int count = 0;
        for (MethodInsnNode call : frame) {
            if (call.name.equals("<init>")) {
                if (rewriteConstructor(insns, call, "owner", COMPAT + "DialogCompat") == null) return count;
            } else {
                insns.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, COMPAT + "DialogCompat", call.name, "(L" + FRAME + ";" + call.desc.substring(1), false));
            }
            count++;
        }
        return count;
    }

    /** Whether the arguments of a constructor call are made without a branch between its NEW and the call. */
    private static boolean straight(MethodInsnNode init) {
        int depth = 0;
        for (AbstractInsnNode p = init.getPrevious(); p != null; p = p.getPrevious()) {
            if (p instanceof org.objectweb.asm.tree.JumpInsnNode || p instanceof org.objectweb.asm.tree.FrameNode || p.getOpcode() == Opcodes.TABLESWITCH
                    || p.getOpcode() == Opcodes.LOOKUPSWITCH) return false;
            if (p instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKESPECIAL && m.name.equals("<init>")) depth++;
            if (p instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && depth-- == 0) return true;
        }
        return false;
    }

    /**
     * Rewrites {@code NEW T; DUP; <args>; INVOKESPECIAL T.<init>(args)V} into {@code <args>; INVOKESTATIC T.factory(args)T}
     * when NEW/DUP directly precede the argument code, which is what javac emits.
     */
    private static AbstractInsnNode rewriteConstructor(InsnList insns, MethodInsnNode init, String factory) {
        return rewriteConstructor(insns, init, factory, init.owner);
    }

    /** As above, with the factory method on another class (its static descriptor is the constructor's, returning the constructed type). */
    private static AbstractInsnNode rewriteConstructor(InsnList insns, MethodInsnNode init, String factory, String factoryOwner) {
        AbstractInsnNode cursor = init.getPrevious();
        int depth = 0;
        // Walk back to the matching NEW; skip nested NEW/<init> pairs within the arguments.
        while (cursor != null) {
            if (cursor instanceof MethodInsnNode m && m.getOpcode() == Opcodes.INVOKESPECIAL && m.name.equals("<init>")) depth++;
            if (cursor instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) {
                if (depth == 0) break;
                depth--;
            }
            cursor = cursor.getPrevious();
        }
        if (!(cursor instanceof TypeInsnNode newInsn) || !newInsn.desc.equals(init.owner)) return null;
        AbstractInsnNode dup = newInsn.getNext();
        if (dup == null || dup.getOpcode() != Opcodes.DUP) return null;
        dropUninitializedFrames(insns, newInsn);
        insns.remove(newInsn);
        insns.remove(dup);
        String desc = init.desc.substring(0, init.desc.length() - 1) + "L" + init.owner + ";";
        MethodInsnNode replacement = new MethodInsnNode(Opcodes.INVOKESTATIC, factoryOwner, factory, desc, false);
        insns.set(init, replacement);
        return replacement;
    }
}
