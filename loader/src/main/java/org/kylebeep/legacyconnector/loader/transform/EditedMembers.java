package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The instance members a jar mod added to its own copies of game classes ({@code Item.setItemTextureID}, {@code Block.setBlockIndex}, a field of the player), which the
 * rest of the jar uses. The layer drops the copies, so each added method the mod's classes call becomes a static method of a generated class, with the receiver as its
 * first parameter, and each added field becomes state kept per object ({@code CoremodState}). A mod class that overrides an added method is still reached. Only a
 * method that uses nothing of the game but what the game has (and other added members of its class) is taken over; the rest is named in a note.
 *
 * <p>Sprite sheets: a jar mod that numbers its sheets ({@code /gui/items1.png}) added a getter its own renderers build the file name from. Writing the field that
 * getter reads names the object's sheet ({@code setTextureFile}), and a mod class that overrides the getter gets a {@code getTextureFile} from it.</p>
 *
 * <p>Works on the jar's original names, before any renaming.</p>
 */
final class EditedMembers {
    static final String HOLDER = "EditedMembers_";
    static final String RUNTIME = "org/kylebeep/legacyconnector/v1_6_4/bridge/EditedMembers";
    static final String STATE = "org/kylebeep/legacyconnector/v1_7_10/bridge/CoremodState";
    private static final String ITEMS = "/gui/items";
    private static final String TERRAIN = "/terrain";

    private EditedMembers() {}

    /** What the release's game has. Names are the jar's own (obfuscated). */
    interface Game {
        boolean hasClass(String name);

        /** The class or a supertype of it declares the member. */
        boolean hasMember(String owner, String name, String desc);

        /** The game superclass, or null. */
        String superOf(String name);

        /** What the added fields of a class are kept under: by the game's own name where it is known, as a coremod's added fields are. */
        default String stateName(String name) {
            return "jarmod." + name;
        }
    }

    /** An edited class with what was added to it; keys are name plus descriptor, field keys name plus descriptor. */
    private static final class Edited {
        final ClassNode node;
        /** What the added fields are kept under. */
        String state;
        final Map<String, MethodNode> methods = new LinkedHashMap<>();
        final Map<String, FieldNode> fields = new LinkedHashMap<>();
        /** Added methods the mod's classes call, and what those call. */
        final Set<String> used = new LinkedHashSet<>();
        /** Sheet getter (name+desc) to the sheet's prefix. */
        final Map<String, String> getters = new HashMap<>();
        /** Added field (name+desc) to the value the edited constructors give it, where that is a number other than 0. */
        final Map<String, Number> starts = new HashMap<>();
        /** Added field (name+desc) a sheet getter reads, to the sheet's prefix. */
        final Map<String, String> sheetFields = new HashMap<>();

        Edited(ClassNode node) {
            this.node = node;
        }
    }

    /**
     * @param provided true when the layer's own class of that game class (jar name) already has a member of the name: it is left to it
     */
    static List<String> apply(Map<String, byte[]> classes, Game game, BiPredicate<String, String> provided) {
        Map<String, Edited> edited = new LinkedHashMap<>();
        Map<String, ClassNode> mods = new LinkedHashMap<>();
        for (var e : classes.entrySet()) {
            ClassNode node = new ClassNode();
            try {
                // the game's copies give method bodies to a class without stack map frames; the mod's classes are written back and keep theirs
                new ClassReader(e.getValue()).accept(node, game.hasClass(e.getKey()) ? ClassReader.SKIP_FRAMES : 0);
            } catch (RuntimeException ex) {
                continue; // unreadable: reported by the translation
            }
            if (!game.hasClass(e.getKey())) {
                mods.put(e.getKey(), node);
                continue;
            }
            Edited ed = new Edited(node);
            ed.state = game.stateName(node.name);
            for (MethodNode m : node.methods) {
                if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_SYNTHETIC)) == 0 && added(m.name)
                        && !game.hasMember(node.name, m.name, m.desc) && !provided.test(node.name, m.name)) {
                    ed.methods.put(m.name + m.desc, m);
                }
            }
            for (FieldNode f : node.fields) {
                if ((f.access & (Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC)) == 0 && added(f.name) && !game.hasMember(node.name, f.name, f.desc)
                        && !provided.test(node.name, f.name)) {
                    ed.fields.put(f.name + f.desc, f);
                }
            }
            starts(ed);
            if (!ed.methods.isEmpty() || !ed.fields.isEmpty()) edited.put(node.name, ed);
        }
        if (edited.isEmpty() || mods.isEmpty()) return List.of();
        sheets(classes, game, edited);
        TreeSet<String> left = new TreeSet<>();
        for (Edited ed : edited.values()) eligible(ed, game);
        // which added methods the mod uses
        for (ClassNode mod : mods.values()) {
            for (MethodNode m : mod.methods) {
                for (AbstractInsnNode i : m.instructions) {
                    if (!(i instanceof MethodInsnNode c) || c.getOpcode() == Opcodes.INVOKESTATIC) continue;
                    Edited ed = family(edited, mods, game, c.owner, null);
                    if (ed == null) continue;
                    String key = c.name + c.desc;
                    if (ed.methods.containsKey(key)) ed.used.add(key);
                    else if (added(c.name) && ed.node.methods.stream().anyMatch(x -> (x.name + x.desc).equals(key)) && !game.hasMember(ed.node.name, c.name, c.desc)
                            && !provided.test(ed.node.name, c.name)) {
                        left.add(ed.node.name + "." + c.name);
                    }
                }
            }
        }
        // a sheet getter the mod overrides is used (by the sheet), as are the writers of the sheet's field
        for (Edited ed : edited.values()) {
            for (String getter : ed.getters.keySet()) {
                if (ed.methods.containsKey(getter)) ed.used.add(getter);
            }
            for (boolean more = true; more; ) {
                more = false;
                for (String key : List.copyOf(ed.used)) {
                    for (AbstractInsnNode i : ed.methods.get(key).instructions) {
                        if (i instanceof MethodInsnNode c && c.owner.equals(ed.node.name) && ed.methods.containsKey(c.name + c.desc)) {
                            more |= ed.used.add(c.name + c.desc);
                        }
                    }
                }
            }
        }
        int taken = 0, rewritten = 0;
        for (ClassNode mod : mods.values()) {
            boolean changed = false;
            for (MethodNode m : mod.methods) {
                for (AbstractInsnNode i : m.instructions.toArray()) {
                    if (i instanceof MethodInsnNode c && c.getOpcode() != Opcodes.INVOKESTATIC) {
                        String key = c.name + c.desc;
                        boolean parent = c.getOpcode() == Opcodes.INVOKESPECIAL;
                        // a mod class between the named owner and the game class that declares it keeps the ordinary call
                        Edited ed = family(edited, mods, game, c.owner, key);
                        if (ed == null || !ed.used.contains(key)) continue;
                        String desc = "(L" + ed.node.name + ";" + c.desc.substring(1);
                        m.instructions.set(c, new MethodInsnNode(Opcodes.INVOKESTATIC, HOLDER + ed.node.name, parent ? c.name + "$own" : c.name, desc, false));
                        changed = true;
                        rewritten++;
                    } else if (i instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.PUTFIELD)) {
                        String key = f.name + f.desc;
                        Edited ed = family(edited, mods, game, f.owner, key);
                        if (ed == null || !ed.fields.containsKey(key)) continue;
                        m.instructions.insertBefore(f, access(ed, f));
                        m.instructions.remove(f);
                        changed = true;
                        rewritten++;
                    }
                }
            }
            for (Edited ed : edited.values()) {
                if (!extendsClass(mods, game, mod.name, ed.node.name)) continue;
                for (var getter : ed.getters.entrySet()) {
                    MethodNode own = declared(mod, getter.getKey());
                    if (own == null || declared(mod, "getTextureFile()Ljava/lang/String;") != null) continue;
                    mod.methods.add(textureFile(mod.name, own, getter.getValue()));
                    changed = true;
                }
            }
            if (changed) {
                ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                mod.accept(cw);
                classes.put(mod.name, cw.toByteArray());
            }
        }
        for (Edited ed : edited.values()) {
            if (ed.used.isEmpty()) continue;
            classes.put(HOLDER + ed.node.name, holder(ed, mods, game));
            taken += ed.used.size();
        }
        List<String> notes = new ArrayList<>();
        if (taken > 0 || rewritten > 0) {
            notes.add("Runs " + taken + " method(s) this jar added to its own copies of game classes (" + rewritten + " use(s) redirected)");
        }
        if (!left.isEmpty()) {
            notes.add("Added methods of modified game classes that could not be taken over (they use other edits of the game): " + String.join(", ", left));
        }
        return notes;
    }

    /** A name a modder wrote: the release's own are one to three letters. */
    private static boolean added(String name) {
        return name.length() > 3 && !name.startsWith("<") && !name.startsWith("func_") && !name.startsWith("field_");
    }

    private static MethodNode declared(ClassNode node, String key) {
        for (MethodNode m : node.methods) if ((m.name + m.desc).equals(key)) return m;
        return null;
    }

    /**
     * The edited class an {@code owner} is an instance of, walking the mod's and the game's superclasses; null when there is none, or when a mod class on the way
     * declares the member {@code key}.
     */
    private static Edited family(Map<String, Edited> edited, Map<String, ClassNode> mods, Game game, String owner, String key) {
        String c = owner;
        for (int i = 0; i < 32 && c != null; i++) {
            Edited ed = edited.get(c);
            if (ed != null && (key == null || ed.methods.containsKey(key) || ed.fields.containsKey(key))) return ed;
            ClassNode mod = mods.get(c);
            if (mod != null) {
                if (key != null && (declared(mod, key) != null || mod.fields.stream().anyMatch(f -> (f.name + f.desc).equals(key)))) return null;
                c = mod.superName;
            } else {
                c = game.superOf(c);
            }
        }
        return null;
    }

    private static boolean extendsClass(Map<String, ClassNode> mods, Game game, String name, String target) {
        String c = name;
        for (int i = 0; i < 32 && c != null; i++) {
            if (c.equals(target)) return true;
            ClassNode mod = mods.get(c);
            c = mod != null ? mod.superName : game.superOf(c);
        }
        return false;
    }

    /** The added getters a dropped class builds a sheet's file name from, and the fields they read. */
    private static void sheets(Map<String, byte[]> classes, Game game, Map<String, Edited> edited) {
        for (var e : classes.entrySet()) {
            if (!game.hasClass(e.getKey())) continue;
            ClassNode node = new ClassNode();
            try {
                new ClassReader(e.getValue()).accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
            } catch (RuntimeException ex) {
                continue;
            }
            for (MethodNode m : node.methods) {
                Set<String> prefixes = new java.util.HashSet<>();
                for (AbstractInsnNode i : m.instructions) {
                    if (i instanceof LdcInsnNode l && (ITEMS.equals(l.cst) || TERRAIN.equals(l.cst))) prefixes.add((String) l.cst);
                }
                if (prefixes.isEmpty()) continue;
                for (AbstractInsnNode i : m.instructions) {
                    if (!(i instanceof MethodInsnNode c) || !c.desc.equals("()I")) continue;
                    Edited ed = edited.get(c.owner);
                    MethodNode getter = ed == null ? null : ed.methods.get(c.name + c.desc);
                    if (getter == null) continue;
                    // one method may draw both: the getter's class says which sheet (the terrain sheet is the block's)
                    String prefix = prefixes.size() == 1 ? prefixes.iterator().next() : c.name.contains("Block") ? TERRAIN : ITEMS;
                    ed.getters.put(c.name + c.desc, prefix);
                    for (AbstractInsnNode g : getter.instructions) {
                        if (g instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETFIELD && ed.fields.containsKey(f.name + f.desc)) {
                            ed.sheetFields.put(f.name + f.desc, prefix);
                        }
                    }
                }
            }
        }
    }

    /** The numbers the constructors write into added fields, where every constructor that writes one writes the same. */
    private static void starts(Edited ed) {
        Set<String> unsure = new java.util.HashSet<>();
        for (MethodNode m : ed.node.methods) {
            if (!m.name.equals("<init>")) continue;
            for (AbstractInsnNode i : m.instructions) {
                if (!(i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTFIELD && f.owner.equals(ed.node.name) && ed.fields.containsKey(f.name + f.desc))) continue;
                String key = f.name + f.desc;
                AbstractInsnNode value = i.getPrevious(), object = value == null ? null : value.getPrevious();
                Number number = object instanceof VarInsnNode v && v.getOpcode() == Opcodes.ALOAD && v.var == 0 ? constant(value, Type.getType(f.desc)) : null;
                if (number == null || ed.starts.containsKey(key) && !ed.starts.get(key).equals(number)) unsure.add(key);
                else ed.starts.put(key, number);
            }
        }
        ed.starts.keySet().removeAll(unsure);
        ed.starts.values().removeIf(n -> n.doubleValue() == 0);
    }

    /** The constant {@code i} pushes, boxed as the field's type; null for any other instruction. */
    private static Number constant(AbstractInsnNode i, Type type) {
        int op = i.getOpcode();
        Number n = null;
        if (i instanceof IntInsnNode v && op != Opcodes.NEWARRAY) n = v.operand;
        else if (i instanceof LdcInsnNode l && l.cst instanceof Number c) n = c;
        else if (i instanceof InsnNode) {
            if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) n = op - Opcodes.ICONST_0;
            else if (op == Opcodes.LCONST_0 || op == Opcodes.LCONST_1) n = (long) (op - Opcodes.LCONST_0);
            else if (op >= Opcodes.FCONST_0 && op <= Opcodes.FCONST_2) n = (float) (op - Opcodes.FCONST_0);
            else if (op == Opcodes.DCONST_0 || op == Opcodes.DCONST_1) n = (double) (op - Opcodes.DCONST_0);
        }
        if (n == null) return null;
        return switch (type.getSort()) {
            case Type.LONG -> n.longValue();
            case Type.FLOAT -> n.floatValue();
            case Type.DOUBLE -> n.doubleValue();
            case Type.OBJECT, Type.ARRAY -> null;
            default -> n.intValue();
        };
    }

    /** Drops the added methods that cannot run outside the edited class. */
    private static void eligible(Edited ed, Game game) {
        for (boolean dropped = true; dropped; ) {
            dropped = false;
            for (var it = ed.methods.values().iterator(); it.hasNext(); ) {
                if (!runs(ed, it.next(), game)) {
                    it.remove();
                    dropped = true;
                }
            }
        }
    }

    private static boolean runs(Edited ed, MethodNode m, Game game) {
        for (AbstractInsnNode i : m.instructions) {
            if (i instanceof InvokeDynamicInsnNode) return false;
            if (i instanceof MethodInsnNode c) {
                if (c.getOpcode() == Opcodes.INVOKESPECIAL && !c.name.equals("<init>")) return false;
                if (game.hasClass(c.owner) && !game.hasMember(c.owner, c.name, c.desc) && !c.name.equals("<init>")
                        && !(c.owner.equals(ed.node.name) && ed.methods.containsKey(c.name + c.desc))) {
                    return false;
                }
            }
            if (i instanceof FieldInsnNode f && game.hasClass(f.owner) && !game.hasMember(f.owner, f.name, f.desc)) {
                if (!f.owner.equals(ed.node.name) || !ed.fields.containsKey(f.name + f.desc)) return false;
            }
        }
        return true;
    }

    /** The instructions that stand in for a read or a write of an added field: the object (and the value) are on the stack. */
    private static InsnList access(Edited ed, FieldInsnNode f) {
        Type type = Type.getType(f.desc);
        String kind = switch (type.getSort()) {
            case Type.LONG -> "Long";
            case Type.FLOAT -> "Float";
            case Type.DOUBLE -> "Double";
            case Type.OBJECT, Type.ARRAY -> "";
            default -> "Int";
        };
        String stack = kind.isEmpty() ? "Ljava/lang/Object;" : kind.equals("Int") ? "I" : f.desc;
        LdcInsnNode key = new LdcInsnNode(ed.state + "." + f.name);
        InsnList out = new InsnList();
        if (f.getOpcode() == Opcodes.GETFIELD) {
            Number start = ed.starts.get(f.name + f.desc);
            if (start != null) {
                out.add(new LdcInsnNode(start));
                out.add(key);
                out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, "get" + kind, "(Ljava/lang/Object;" + stack + "Ljava/lang/String;)" + stack, false));
                return out;
            }
            out.add(key);
            out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STATE, "get" + kind, "(Ljava/lang/Object;Ljava/lang/String;)" + stack, false));
            if (kind.isEmpty()) out.add(new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
            return out;
        }
        String sheet = ed.sheetFields.get(f.name + f.desc);
        if (sheet != null && kind.equals("Int")) {
            out.add(new InsnNode(Opcodes.DUP2));
            out.add(new LdcInsnNode(sheet));
            out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, "sheet", "(Ljava/lang/Object;ILjava/lang/String;)V", false));
        }
        out.add(key);
        out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STATE, "put" + kind, "(Ljava/lang/Object;" + stack + "Ljava/lang/String;)V", false));
        return out;
    }

    /** {@code getTextureFile() { return EditedMembers.sheetFile(prefix, getter()); }} */
    private static MethodNode textureFile(String owner, MethodNode getter, String prefix) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "getTextureFile", "()Ljava/lang/String;", null, null);
        m.instructions.add(new LdcInsnNode(prefix));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, getter.name, getter.desc, false));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RUNTIME, "sheetFile", "(Ljava/lang/String;I)Ljava/lang/String;", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        return m;
    }

    /**
     * For each used method {@code name$own} (the added body, what {@code super} reaches) and {@code name}, which asks the mod's overrides first. Class version 49: the
     * copied jumps need no stack map frames.
     */
    private static byte[] holder(Edited ed, Map<String, ClassNode> mods, Game game) {
        ClassNode out = new ClassNode();
        out.version = Opcodes.V1_5;
        out.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        out.name = HOLDER + ed.node.name;
        out.superName = "java/lang/Object";
        String self = "L" + ed.node.name + ";";
        for (String key : ed.used) {
            MethodNode m = ed.methods.get(key);
            String desc = "(" + self + m.desc.substring(1);
            MethodNode own = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, m.name + "$own", desc, null, null);
            m.accept(new org.objectweb.asm.MethodVisitor(Opcodes.ASM9, own) {
                // the copy is static and has no debug names of the instance method
                @Override
                public void visitLocalVariable(String name, String d, String s, org.objectweb.asm.Label a, org.objectweb.asm.Label b, int index) {
                }
            });
            for (AbstractInsnNode i : own.instructions.toArray()) {
                if (i instanceof MethodInsnNode c && c.owner.equals(ed.node.name) && ed.used.contains(c.name + c.desc)) {
                    own.instructions.set(c, new MethodInsnNode(Opcodes.INVOKESTATIC, out.name, c.name, "(" + self + c.desc.substring(1), false));
                } else if (i instanceof FieldInsnNode f && f.owner.equals(ed.node.name) && ed.fields.containsKey(f.name + f.desc)) {
                    own.instructions.insertBefore(f, access(ed, f));
                    own.instructions.remove(f);
                }
            }
            out.methods.add(own);

            MethodNode call = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, m.name, desc, null, null);
            InsnList body = call.instructions;
            // the deepest overrides first, so a subclass of an overriding class is asked before its parent
            List<ClassNode> overriding = new ArrayList<>();
            for (ClassNode mod : mods.values()) if (declared(mod, key) != null && extendsClass(mods, game, mod.name, ed.node.name)) overriding.add(mod);
            overriding.sort(java.util.Comparator.comparingInt((ClassNode c) -> -depth(mods, c)));
            for (ClassNode mod : overriding) {
                LabelNode next = new LabelNode();
                body.add(new VarInsnNode(Opcodes.ALOAD, 0));
                body.add(new TypeInsnNode(Opcodes.INSTANCEOF, mod.name));
                body.add(new JumpInsnNode(Opcodes.IFEQ, next));
                body.add(new VarInsnNode(Opcodes.ALOAD, 0));
                body.add(new TypeInsnNode(Opcodes.CHECKCAST, mod.name));
                load(body, m.desc);
                body.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, mod.name, m.name, m.desc, false));
                body.add(new InsnNode(Type.getReturnType(m.desc).getOpcode(Opcodes.IRETURN)));
                body.add(next);
            }
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
            load(body, m.desc);
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, out.name, own.name, desc, false));
            body.add(new InsnNode(Type.getReturnType(m.desc).getOpcode(Opcodes.IRETURN)));
            out.methods.add(call);
        }
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        out.accept(cw);
        return cw.toByteArray();
    }

    private static int depth(Map<String, ClassNode> mods, ClassNode c) {
        int d = 0;
        for (ClassNode p = c; p != null && d < 32; p = mods.get(p.superName)) d++;
        return d;
    }

    private static void load(InsnList into, String desc) {
        int slot = 1;
        for (Type a : Type.getArgumentTypes(desc)) {
            into.add(new VarInsnNode(a.getOpcode(Opcodes.ILOAD), slot));
            slot += a.getSize();
        }
    }
}
