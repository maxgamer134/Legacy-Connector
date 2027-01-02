package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

/** A jar mod's copy of the game's Item ({@code yr}) with a sheet number it added: the mod's calls run, and the sheet is named from it. */
class EditedMembersTest {
    /** Stands for the run time's per-object state and its sheet hook. */
    public static final class State {
        static final Map<Object, Map<String, Integer>> VALUES = new java.util.IdentityHashMap<>();
        static final Map<Object, String> SHEETS = new java.util.IdentityHashMap<>();

        public static int getInt(Object o, int start, String field) {
            return VALUES.getOrDefault(o, Map.of()).getOrDefault(field, start);
        }

        public static int getInt(Object o, String field) {
            return VALUES.getOrDefault(o, Map.of()).getOrDefault(field, 0);
        }

        public static void putInt(Object o, int v, String field) {
            VALUES.computeIfAbsent(o, k -> new HashMap<>()).put(field, v);
        }

        public static void sheet(Object o, int number, String prefix) {
            SHEETS.put(o, sheetFile(prefix, number));
        }

        public static String sheetFile(String prefix, int number) {
            return prefix + number + ".png";
        }
    }

    private static ClassWriter begin(String name, String of) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, of, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, of, "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        return w;
    }

    private static MethodVisitor code(ClassWriter w, int access, String name, String desc) {
        MethodVisitor m = w.visitMethod(access, name, desc, null, null);
        m.visitCode();
        return m;
    }

    private static byte[] end(ClassWriter w) {
        w.visitEnd();
        return w.toByteArray();
    }

    private static Map<String, byte[]> jar() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        ClassWriter item = begin("yr", "java/lang/Object");
        item.visitField(Opcodes.ACC_PROTECTED, "itemTextureID", "I", null, null);
        MethodVisitor m = code(item, Opcodes.ACC_PUBLIC, "getItemTextureID", "()I");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, "yr", "itemTextureID", "I");
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m = code(item, Opcodes.ACC_PUBLIC, "setItemTextureID", "(I)Lyr;");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ILOAD, 1);
        m.visitFieldInsn(Opcodes.PUTFIELD, "yr", "itemTextureID", "I");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        classes.put("yr", end(item));

        ClassWriter renderer = begin("mn", "java/lang/Object");
        m = code(renderer, Opcodes.ACC_PUBLIC, "a", "(Lyr;)V");
        m.visitLdcInsn("/gui/items");
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yr", "getItemTextureID", "()I", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        classes.put("mn", end(renderer));

        ClassWriter sub = begin("ItemOwn", "yr");
        m = code(sub, Opcodes.ACC_PUBLIC, "getItemTextureID", "()I");
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        classes.put("ItemOwn", end(sub));

        ClassWriter mod = begin("mod_Items", "java/lang/Object");
        m = code(mod, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "make", "()Lyr;");
        m.visitTypeInsn(Opcodes.NEW, "yr");
        m.visitInsn(Opcodes.DUP);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "yr", "<init>", "()V", false);
        m.visitInsn(Opcodes.ICONST_2);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yr", "setItemTextureID", "(I)Lyr;", false);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m = code(mod, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "sheet", "(Lyr;)I");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yr", "getItemTextureID", "()I", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        classes.put("mod_Items", end(mod));
        return classes;
    }

    private static final EditedMembers.Game GAME = new EditedMembers.Game() {
        @Override
        public boolean hasClass(String name) {
            return name.equals("yr") || name.equals("mn");
        }

        @Override
        public boolean hasMember(String owner, String name, String desc) {
            return false;
        }

        @Override
        public String superOf(String name) {
            return null;
        }
    };

    private static final class Loader extends ClassLoader {
        private final Map<String, byte[]> classes;

        Loader(Map<String, byte[]> classes) {
            super(EditedMembersTest.class.getClassLoader());
            this.classes = classes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] b = classes.get(name);
            if (b == null) throw new ClassNotFoundException(name);
            String state = State.class.getName().replace('.', '/');
            ClassWriter w = new ClassWriter(0);
            new ClassReader(b).accept(new ClassRemapper(w, new SimpleRemapper(Map.of(EditedMembers.STATE, state, EditedMembers.RUNTIME, state))), 0);
            byte[] out = w.toByteArray();
            return defineClass(name, out, 0, out.length);
        }
    }

    @Test
    void theAddedMembersRunAndOverridesAreReached() throws Exception {
        Map<String, byte[]> classes = jar();
        List<String> notes = EditedMembers.apply(classes, GAME, (owner, member) -> false);
        assertTrue(notes.get(0).startsWith("Runs 2 method(s)"), notes.toString());
        Loader loader = new Loader(classes);
        Class<?> mod = loader.loadClass("mod_Items"), item = loader.loadClass("yr"), own = loader.loadClass("ItemOwn");
        Object made = mod.getMethod("make").invoke(null);
        assertEquals("/gui/items2.png", State.SHEETS.get(made));
        assertEquals(2, mod.getMethod("sheet", item).invoke(null, made));
        Object sub = own.getConstructor().newInstance();
        assertEquals(1, mod.getMethod("sheet", item).invoke(null, sub));
        assertEquals("/gui/items1.png", own.getMethod("getTextureFile").invoke(sub));
    }

    @Test
    void anAddedFieldStartsWithTheNumberItsConstructorGaveIt() throws Exception {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        ClassWriter item = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        item.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "yr", null, "java/lang/Object", null);
        item.visitField(Opcodes.ACC_PUBLIC, "sanity", "I", null, null);
        MethodVisitor m = code(item, Opcodes.ACC_PUBLIC, "<init>", "()V");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitIntInsn(Opcodes.SIPUSH, 300);
        m.visitFieldInsn(Opcodes.PUTFIELD, "yr", "sanity", "I");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m = code(item, Opcodes.ACC_PUBLIC, "getSanity", "()I");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, "yr", "sanity", "I");
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        classes.put("yr", end(item));
        ClassWriter mod = begin("mod_Sanity", "java/lang/Object");
        m = code(mod, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "of", "(Lyr;)I");
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "yr", "getSanity", "()I", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        classes.put("mod_Sanity", end(mod));

        EditedMembers.apply(classes, GAME, (owner, member) -> false);
        Loader loader = new Loader(classes);
        Class<?> made = loader.loadClass("yr");
        assertEquals(300, loader.loadClass("mod_Sanity").getMethod("of", made).invoke(null, made.getConstructor().newInstance()));
    }

    @Test
    void aMemberTheLayerHasIsLeftToIt() {
        Map<String, byte[]> classes = jar();
        byte[] before = classes.get("mod_Items");
        assertEquals(List.of(), EditedMembers.apply(classes, GAME, (owner, member) -> true));
        assertEquals(before, classes.get("mod_Items"));
    }
}
