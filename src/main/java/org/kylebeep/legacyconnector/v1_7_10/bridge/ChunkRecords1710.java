package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A mod that keeps something for every chunk in a map of its own drops the entries of the chunks that are gone: it walks the map and asks
 * {@code chunkExists} for each. 1.7.10 had the chunk in its table from the moment its terrain was made, and saved those entries with it. Here a chunk is
 * in the making for a while after that, a saved one beside new land is read and goes no further, and a dropped one is saved some ticks later. None of them is
 * there to be read: told so, the mod would drop what its generator or the chunk's save has just given it, and the next save would write none. So this one question is about the game's memory, and it is known by the method that asks: one that asks whether
 * chunks exist, asks the world nothing else, and from then on only works on collections (and logs), removing something. It cannot use a chunk it was told
 * about: that would take a call of the game or of the mod's own code after the question. Every other caller is about to use the chunk.
 */
public final class ChunkRecords1710 {
    private ChunkRecords1710() {}

    private static final String SHIM = "legacyconnector/v1_7_10/net/minecraft/";
    private static final StackWalker CALLERS = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    /** Whose methods may follow the question: collections and logs. */
    private static final java.util.List<String> AFTER = java.util.List.of("java/", "it/unimi/dsi/fastutil/", "gnu/trove/", "com/google/common/", "org/apache/logging/",
            "legacyconnector/v1_7_10/cpw/mods/fml/common/FMLLog", "legacyconnector/v1_7_10/cpw/mods/fml/relauncher/FMLRelaunchLog");
    /** What is known of a class's methods (name and descriptor), so that its code is read once. */
    private static final ClassValue<Map<String, Boolean>> KNOWN = new ClassValue<>() {
        @Override
        protected Map<String, Boolean> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };

    /** Whether the mod method that called into the layer only tidies its records. */
    public static boolean askedByTheirKeeper() {
        StackWalker.StackFrame caller = CALLERS.walk(frames -> frames.filter(f -> !ofTheLayer(f.getClassName())).findFirst()).orElse(null);
        return caller != null && keeps(caller.getDeclaringClass(), caller.getMethodName(), caller.getDescriptor());
    }

    private static boolean ofTheLayer(String className) {
        return className.startsWith("legacyconnector.") || className.startsWith("org.kylebeep.legacyconnector.");
    }

    static boolean keeps(Class<?> type, String method, String descriptor) {
        var known = KNOWN.get(type);
        String key = method + descriptor;
        Boolean answer = known.get(key);
        if (answer == null) known.put(key, answer = read(type, method, descriptor));
        return answer;
    }

    private static boolean read(Class<?> type, String method, String descriptor) {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            if (in == null) return false;
            boolean[] asked = new boolean[1], removes = new boolean[1], uses = new boolean[1];
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (!name.equals(method) || !desc.equals(descriptor)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String called, String calledDesc, boolean isInterface) {
                            if (owner.startsWith(SHIM)) {
                                if (called.equals("chunkExists")) asked[0] = true;
                                else if (!called.startsWith("mcc$get$") && !owner.endsWith("/ChunkCoordIntPair")) uses[0] = true;
                            } else if (asked[0]) {
                                if (called.startsWith("remove")) removes[0] = true;
                                if (AFTER.stream().noneMatch(owner::startsWith)) uses[0] = true;
                            }
                        }

                        @Override
                        public void visitInvokeDynamicInsn(String called, String calledDesc, org.objectweb.asm.Handle bootstrap, Object... arguments) {
                            if (asked[0] && !bootstrap.getOwner().equals("java/lang/invoke/StringConcatFactory")) uses[0] = true; // a lambda can do anything
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return removes[0] && !uses[0];
        } catch (IOException | RuntimeException e) {
            return false; // its code cannot be read: answered like everybody else
        }
    }
}
