package org.kylebeep.legacyconnector.core.entity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;
import org.kylebeep.legacyconnector.core.worldgen.LegacyStructureNames;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.LoggerFactory;

/**
 * Names for the villager professions old mods (up to 1.8) register as a number ({@code VillagerRegistry.registerVillagerId(2435)}): {@code <mod>:<name>}
 * as a modern mod registers one, {@code witchery:apothecary}. The only name such a villager has is the file of the skin the mod gives it, and that is said
 * on the client only, while server and client need the same id. So it is read from the mod's code, which both have: the call that sets the skin of
 * the number this one registers. Without one the name of the field holding the number is used ({@code hereticID}), else the number itself.
 */
public final class OldVillagerNames {
    private static final StackWalker STACK = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final String REGISTRY = "/VillagerRegistry";
    /** Words that say what the file or field is about, not which villager. */
    private static final Set<String> COMMON = Set.of("villager", "villagers", "skin", "texture", "id", "ent", "entity", "profession", "config", "cfg");

    private OldVillagerNames() {}

    /** The id for the profession {@code number} the running mod code registers, or null when no mod is running. */
    public static ResourceLocation id(int number) {
        StackWalker.StackFrame caller = STACK.walk(frames -> frames.filter(f -> DegradedOwners.formerRecordOf(f.getDeclaringClass()) != null).findFirst()).orElse(null);
        if (caller == null) return null;
        // the owner as earlier builds found it: saved villagers hold the name
        LegacyModRecord mod = DegradedOwners.formerRecordOf(caller.getDeclaringClass());
        if (mod == null || mod.modernId == null) return null;
        String name = null;
        try {
            name = name(new Code(mod), caller.getClassName().replace('.', '/'), caller.getMethodName(), number,
                    (type, field) -> holds(caller.getDeclaringClass().getClassLoader(), type, field, number), mod.modernId);
        } catch (IOException | RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Villagers").debug("No name for villager profession {} of {}: {}", number, mod.legacyId, e.toString());
        }
        return ResourceLocation.tryBuild(mod.modernId, name != null ? name : "villager_" + number);
    }

    /** {@code red_wizard} -> {@code Red Wizard}. */
    public static String title(String name) {
        StringBuilder sb = new StringBuilder();
        for (String word : name.split("_")) {
            if (word.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ the mod's code

    /** The classes of a mod's jar; {@link #skins} are the ones that set a villager's skin. */
    interface Classes extends Function<String, ClassNode> {
        List<ClassNode> skins() throws IOException;
    }

    private static final class Code implements Classes {
        private final net.neoforged.neoforgespi.locating.IModFile file;

        Code(LegacyModRecord mod) {
            file = mod.container.getModInfo().getOwningFile().getFile();
        }

        @Override
        public ClassNode apply(String type) {
            try {
                var path = file.findResource(type + ".class");
                return Files.isRegularFile(path) ? read(Files.readAllBytes(path)) : null;
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }

        @Override
        public List<ClassNode> skins() throws IOException {
            List<ClassNode> out = new ArrayList<>();
            byte[] call = "registerVillager".getBytes(StandardCharsets.UTF_8);
            for (var data : file.getScanResult().getClasses()) {
                var path = file.findResource(data.clazz().getInternalName() + ".class");
                if (!Files.isRegularFile(path)) continue;
                byte[] bytes = Files.readAllBytes(path);
                if (contains(bytes, call)) out.add(read(bytes));
            }
            return out;
        }
    }

    static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return node;
    }

    private static boolean contains(byte[] in, byte[] what) {
        outer:
        for (int i = 0; i <= in.length - what.length; i++) {
            for (int j = 0; j < what.length; j++) if (in[i + j] != what[j]) continue outer;
            return true;
        }
        return false;
    }

    /** Whether the static number field, of a class the caller has just used, holds the number. */
    private static boolean holds(ClassLoader loader, String type, String field, int number) {
        try {
            var f = Class.forName(type.replace('/', '.'), false, loader).getDeclaredField(field);
            f.setAccessible(true);
            return f.getType() == int.class && f.getInt(null) == number;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * The name of the profession the method registers.
     *
     * @param holds whether a static field (owner, name) holds the number
     */
    static String name(Classes code, String type, String method, int number, BiPredicate<String, String> holds, String mod) throws IOException {
        ClassNode caller = code.apply(type);
        if (caller == null) return null;
        // where the number comes from, as written in the call
        Set<String> sources = new HashSet<>();
        Set<String> sure = new HashSet<>();
        for (MethodNode m : caller.methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode insn : m.instructions) {
                if (!(insn instanceof MethodInsnNode call) || !call.owner.endsWith(REGISTRY)) continue;
                String source = null;
                AbstractInsnNode from = null;
                if (call.name.equals("registerVillagerId")) from = before(call);
                else if (call.name.equals("registerVillagerType")) from = texture(code, before(call)).before();
                if (from != null) source = source(from);
                if (source == null) continue;
                sources.add(source);
                if (source.equals("=" + number) || from.getOpcode() == Opcodes.GETSTATIC && holds.test(((FieldInsnNode) from).owner, ((FieldInsnNode) from).name)) sure.add(source);
            }
        }
        if (sources.size() > 1) sources = sure;
        if (sources.size() != 1) return null;
        String source = sources.iterator().next();
        Map<String, String> skins = new HashMap<>();
        for (ClassNode c : code.skins()) {
            for (MethodNode m : c.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (!(insn instanceof MethodInsnNode call) || !call.owner.endsWith(REGISTRY)
                            || !call.name.equals("registerVillagerSkin") && !call.name.equals("registerVillagerType")) continue;
                    Texture texture = texture(code, before(call));
                    String number1 = texture.before() == null ? null : source(texture.before());
                    if (texture.path() != null && number1 != null) skins.putIfAbsent(number1, texture.path());
                }
            }
        }
        String field = words(source.startsWith("=") ? "" : source.substring(source.lastIndexOf('.') + 1), mod);
        String skin = skins.containsKey(source) ? words(skins.get(source).replaceFirst(".*[/:]", "").replaceFirst("[.]png$", ""), mod) : "";
        // the field may tell the words of a file name apart: redsGreensVillagerId, redsgreens.png
        String name = skin.isEmpty() || skin.equals(field.replace("_", "")) ? field : skin;
        return name.isEmpty() ? null : name;
    }

    /** The words of a file or field name that name the villager, in lower case with {@code _} between. */
    static String words(String text, String mod) {
        List<String> out = new ArrayList<>();
        for (String word : LegacyStructureNames.snake(text).split("_")) {
            if (word.length() > 8 && word.startsWith("villager")) word = word.substring(8);
            else if (word.length() > 8 && word.endsWith("villager")) word = word.substring(0, word.length() - 8);
            if (!word.isEmpty() && !COMMON.contains(word) && !word.equals(mod.toLowerCase(Locale.ROOT))) out.add(word);
        }
        String name = String.join("_", out);
        return name.matches("[0-9_]*") ? "" : name;
    }

    // ------------------------------------------------------------------ reading a call backwards

    private record Texture(String path, AbstractInsnNode before) {}

    private static AbstractInsnNode before(AbstractInsnNode insn) {
        AbstractInsnNode at = insn == null ? null : insn.getPrevious();
        while (at != null && at.getOpcode() < 0) at = at.getPrevious();
        return at;
    }

    /** The texture an argument ending at {@code end} names, and the instruction before it. */
    private static Texture texture(Function<String, ClassNode> code, AbstractInsnNode end) {
        if (end instanceof LdcInsnNode ldc && ldc.cst instanceof String s) return new Texture(s, before(end));
        if (end instanceof MethodInsnNode made && made.name.equals("<init>") && made.owner.endsWith("/ResourceLocation")) {
            String path = null;
            for (AbstractInsnNode at = before(end); at != null; at = before(at)) {
                if (path == null && at instanceof LdcInsnNode ldc && ldc.cst instanceof String s) path = s;
                if (at.getOpcode() == Opcodes.NEW) return new Texture(path, before(at));
                if (at instanceof MethodInsnNode) break;
            }
        }
        if (end != null && end.getOpcode() == Opcodes.GETSTATIC && end instanceof FieldInsnNode field) {
            ClassNode owner = code.apply(field.owner);
            if (owner != null) {
                for (MethodNode m : owner.methods) {
                    if (!m.name.equals("<clinit>")) continue;
                    for (AbstractInsnNode insn : m.instructions) {
                        if (insn.getOpcode() == Opcodes.PUTSTATIC && ((FieldInsnNode) insn).name.equals(field.name)
                                && before(insn) instanceof MethodInsnNode made) return new Texture(texture(code, made).path(), before(end));
                    }
                }
            }
            return new Texture(null, before(end));
        }
        return new Texture(null, null);
    }

    /** Where a number comes from: {@code =5}, a field, or a getter of one; null for what is computed. */
    private static String source(AbstractInsnNode insn) {
        int opcode = insn.getOpcode();
        if (opcode >= Opcodes.ICONST_M1 && opcode <= Opcodes.ICONST_5) return "=" + (opcode - Opcodes.ICONST_0);
        if (insn instanceof IntInsnNode i && opcode != Opcodes.NEWARRAY) return "=" + i.operand;
        if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Integer i) return "=" + i;
        if (insn instanceof FieldInsnNode field && (opcode == Opcodes.GETSTATIC || opcode == Opcodes.GETFIELD)) return field.owner + "." + field.name;
        if (insn instanceof MethodInsnNode call && opcode != Opcodes.INVOKESTATIC && call.desc.equals("()I") && before(insn) != null) return source(before(insn));
        return null;
    }
}
