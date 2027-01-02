package org.kylebeep.legacyconnector.loader.transform;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.mapping.NotchNames;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 1.2.5 to 1.4.7 name rewrite on synthetic {@code mod_*} classes assembled in the test: a ModLoader mod registers a block, an item, a recipe and a name
 * with the capitalised API; every call must end up on the 1.4.7 shim's ModLoader, and game references on 1.4.7's obfuscation.
 */
class Notch125To147Test {
    // 1.2.5 "aaa" is Block, "bbb" an Item, "ccc" an ItemStack, "ddd" a World; 1.4.7 calls them x1, x2, x3, x4 (synthetic table rows)
    private static final String TABLE = String.join("\n",
            "C\tc\taaa\tx1", "C\tc\tbbb\tx2", "C\tc\tccc\tx3", "C\tc\tddd\tx4",
            "M\tc\taaa\ta\t(I)Laaa;\tx1\tb\t(I)Lx1;",
            "M\tc\tbbb\ta\t(Laaa;)V\tx2\tc\t(Lx1;)V",
            "M\tc\tddd\tb\t(III)Laaa;\tx4\td\t(III)Lx1;",
            "F\tc\taaa\tz\tLaaa;\tx1\ty\tLx1;") + "\n";

    private static Notch125To147.Table client() throws IOException {
        return Notch125To147.parse(new BufferedReader(new StringReader(TABLE)))[0];
    }

    /** {@code public class mod_Test extends BaseMod} (default package): Load() registers through the capitalised API. */
    private static byte[] modClass() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "mod_Test", null, "BaseMod", null);
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "BaseMod", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor load = cw.visitMethod(Opcodes.ACC_PUBLIC, "Load", "()V", null, null); // Beta-era capitalised hook
        load.visitCode();
        // block: aaa.a(1), registered and named; item recipe; smelting
        load.visitLdcInsn(1);
        load.visitMethodInsn(Opcodes.INVOKESTATIC, "aaa", "a", "(I)Laaa;", false);
        load.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "RegisterBlock", "(Laaa;)V", false);
        load.visitInsn(Opcodes.ACONST_NULL);
        load.visitLdcInsn("Test Block");
        load.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "AddName", "(Ljava/lang/Object;Ljava/lang/String;)V", false);
        load.visitInsn(Opcodes.ACONST_NULL);
        load.visitInsn(Opcodes.ACONST_NULL);
        load.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "AddRecipe", "(Lccc;[Ljava/lang/Object;)V", false);
        load.visitInsn(Opcodes.ACONST_NULL);
        load.visitInsn(Opcodes.ACONST_NULL);
        load.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoader", "AddShapelessRecipe", "(Lccc;[Ljava/lang/Object;)V", false);
        load.visitFieldInsn(Opcodes.GETSTATIC, "aaa", "z", "Laaa;");
        load.visitInsn(Opcodes.POP);
        load.visitInsn(Opcodes.RETURN);
        load.visitMaxs(0, 0);
        load.visitEnd();
        MethodVisitor version = cw.visitMethod(Opcodes.ACC_PUBLIC, "Version", "()Ljava/lang/String;", null, null);
        version.visitCode();
        version.visitLdcInsn("1");
        version.visitInsn(Opcodes.ARETURN);
        version.visitMaxs(0, 0);
        version.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** {@code class mod_Test$Item extends bbb} overriding {@code a(aaa)} and calling the inherited {@code this.a(aaa)}. */
    private static byte[] subclass() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "TestItem", null, "bbb", null);
        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Laaa;)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "bbb", "a", "(Laaa;)V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        MethodVisitor call = cw.visitMethod(Opcodes.ACC_PUBLIC, "go", "()V", null, null);
        call.visitCode();
        call.visitVarInsn(Opcodes.ALOAD, 0);
        call.visitInsn(Opcodes.ACONST_NULL);
        call.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "TestItem", "a", "(Laaa;)V", false); // owner is the mod class: resolved up to bbb
        call.visitInsn(Opcodes.RETURN);
        call.visitMaxs(0, 0);
        call.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** Every member insn of a class as {@code owner.name desc}, plus its declared methods as {@code decl name desc}. */
    private static List<String> members(byte[] bytes) {
        List<String> out = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                out.add("decl " + name + desc);
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                        out.add(owner + "." + n + d);
                    }

                    @Override
                    public void visitFieldInsn(int op, String owner, String n, String d) {
                        out.add(owner + "." + n + ":" + d);
                    }
                };
            }
        }, 0);
        return out;
    }

    private static Map<String, byte[]> jar() {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("mod_Test", modClass());
        classes.put("TestItem", subclass());
        return classes;
    }

    @Test
    void registrationsReachTheLowerCaseModLoaderFacade() throws IOException {
        Map<String, byte[]> classes = jar();
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("mod_Test"));
        assertTrue(m.contains("ModLoader.registerBlock(Lx1;)V"), m.toString());
        assertTrue(m.contains("ModLoader.addName(Ljava/lang/Object;Ljava/lang/String;)V"), m.toString());
        assertTrue(m.contains("ModLoader.addRecipe(Lx3;[Ljava/lang/Object;)V"), m.toString());
        assertTrue(m.contains("ModLoader.addShapelessRecipe(Lx3;[Ljava/lang/Object;)V"), m.toString());
        assertTrue(m.contains("x1.b(I)Lx1;"), "game method resolved through the table: " + m);
        assertTrue(m.contains("x1.y:Lx1;"), "game field: " + m);
        assertTrue(m.contains("decl load()V"), "capitalised hook renamed: " + m);
        assertTrue(m.contains("decl getVersion()Ljava/lang/String;"), m.toString());
        assertEquals("BaseMod", new ClassReader(classes.get("mod_Test")).getSuperName(), "BaseMod stays the ModLoader class of the 1.4.7 chain");
    }

    /** Real 1.2.5 mods (Backpack, TooManyItems, ReiMinimap) declare getVersion() and a helper Version(): renaming the helper would duplicate the method. */
    @Test
    void helperNamedLikeABetaHookIsNotRenamedOntoAnExistingMethod() throws IOException {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "mod_Both", null, "BaseMod", null);
        for (String name : new String[] {"getVersion", "Version"}) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, name, "()Ljava/lang/String;", null, null);
            mv.visitCode();
            mv.visitLdcInsn("1");
            mv.visitInsn(Opcodes.ARETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("mod_Both", cw.toByteArray());
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("mod_Both"));
        assertTrue(m.contains("decl getVersion()Ljava/lang/String;"), m.toString());
        assertTrue(m.contains("decl Version()Ljava/lang/String;"), "helper kept as it is: " + m);
    }

    @Test
    void subclassOverrideAndInheritedCallFollowTheGameMethod() throws IOException {
        Map<String, byte[]> classes = jar();
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        ClassReader r = new ClassReader(classes.get("TestItem"));
        assertEquals("x2", r.getSuperName());
        List<String> m = members(classes.get("TestItem"));
        assertTrue(m.contains("decl c(Lx1;)V"), "the override is renamed with the game method: " + m);
        assertTrue(m.contains("x2.c(Lx1;)V"), "super call: " + m);
        assertTrue(m.contains("TestItem.c(Lx1;)V"), "call through the mod class resolves up to the game declaration: " + m);
    }

    /**
     * A mod's field hides a game field of the same letters only when the type is the same too: a mod's {@code int z} kept the game's {@code z} from being
     * renamed, and the 1.4.7 stage then read the letter as another field.
     */
    @Test
    void aModFieldOfAnotherTypeDoesNotHideTheGameField() throws IOException {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Hider", null, "aaa", null);
        cw.visitField(Opcodes.ACC_PUBLIC, "z", "I", null, null).visitEnd();
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "go", "()V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, "Hider", "z", "Laaa;");
        mv.visitInsn(Opcodes.POP);
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, "Hider", "z", "I");
        mv.visitInsn(Opcodes.POP);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("Hider", cw.toByteArray());
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("Hider"));
        assertTrue(m.contains("Hider.y:Lx1;"), "the game's field: " + m);
        assertTrue(m.contains("Hider.z:I"), "the mod's own field keeps its name: " + m);
    }

    @Test
    void copiesOfGameClassesAreDroppedAndReported() throws IOException {
        Map<String, byte[]> classes = jar();
        classes.put("aaa", modClass()); // a jar that ships its own (modified) Block
        List<String> notes = Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        assertFalse(classes.containsKey("aaa"));
        assertTrue(notes.stream().anyMatch(n -> n.startsWith("Dropped 1 modified Minecraft class")), notes.toString());
    }

    /** Every capitalised static the rewrite promises to rename has its lower-case form in the 1.4.7 shim's ModLoader. */
    @Test
    void renamedStaticsExistInTheShimModLoader() throws IOException {
        Path src = Path.of("..", "src", "main", "java", "legacyconnector", "v1_6_4", "net", "minecraft", "src", "ModLoader.java");
        assertTrue(Files.exists(src), "run from the loader module: " + src.toAbsolutePath());
        Set<String> shim = new HashSet<>();
        Matcher mm = Pattern.compile("public static [^=;(]*?\\b([a-zA-Z$]+)\\(").matcher(Files.readString(src));
        while (mm.find()) shim.add(mm.group(1));
        for (String name : Notch125To147.MODLOADER_STATICS) {
            String lower = Character.toLowerCase(name.charAt(0)) + name.substring(1);
            assertTrue(shim.contains(lower), name + " -> " + lower + " is not a static of the 1.4.7 shim ModLoader");
        }
    }

    /** A mod overriding a game method whose signature changed (B row): the old method is renamed, a method with the 1.4.7 signature calls it. */
    @Test
    void overrideOfAChangedSignatureGetsABridge() throws IOException {
        String table = TABLE + "B\tc\tbbb\td\t(Laaa;III)Z\tx2\tonUse\t(Lx1;IIIFFF)Z\n";
        Notch125To147.Table t = Notch125To147.parse(new BufferedReader(new StringReader(table)))[0];
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "ItemX", null, "bbb", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "d", "(Laaa;III)Z", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("ItemX", cw.toByteArray());
        List<String> notes = Notch125To147.apply(t, NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("ItemX"));
        assertTrue(m.contains("decl onUse(Lx1;III)Z"), "the old method is renamed: " + m);
        assertTrue(m.contains("decl onUse(Lx1;IIIFFF)Z"), "the 1.4.7 shaped bridge: " + m);
        assertTrue(m.contains("ItemX.onUse(Lx1;III)Z"), "the bridge calls the original: " + m);
        assertTrue(notes.stream().anyMatch(n -> n.startsWith("1 override(s)") && n.contains("1 bridged")), notes.toString());
    }

    /** A call of a game method whose signature changed goes through an adapter generated into the calling class. */
    @Test
    void callOfAChangedSignatureGoesThroughAnAdapter() throws IOException {
        String table = TABLE + "B\tc\tbbb\td\t(Laaa;III)Z\tx2\tonUse\t(Lx1;IIIFFF)Z\n";
        Notch125To147.Table t = Notch125To147.parse(new BufferedReader(new StringReader(table)))[0];
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Caller", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "run", "(Lbbb;Laaa;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitVarInsn(Opcodes.ALOAD, 2);
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.ICONST_2);
        mv.visitInsn(Opcodes.ICONST_3);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "bbb", "d", "(Laaa;III)Z", false);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("Caller", cw.toByteArray());
        Notch125To147.apply(t, NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("Caller"));
        assertTrue(m.contains("Caller.mcc125$call$0(Lx2;Lx1;III)Z"), "the call goes to the adapter: " + m);
        assertTrue(m.contains("decl mcc125$call$0(Lx2;Lx1;III)Z"), "the adapter is declared: " + m);
        assertTrue(m.contains("x2.onUse(Lx1;IIIFFF)Z"), "and calls the 1.4.7 method: " + m);
        assertEquals(1, Notch125To147.lastAdaptedCalls().size());
    }

    /** A call whose 1.4.7 shape needs arguments the call does not carry (a World) is not adapted: it reaches the shim's 1.2.5 member under the Feather name. */
    @Test
    void refusedCallAdapterFallsBackToTheUnjoinedName() throws IOException {
        // B row: the 1.4.7 method takes a World (ddd) the old call does not have; U row: the Feather name of the 1.2.5 member
        String table = TABLE + "B\tc\taaa\tn\t()F\tx1\tm\t(Lddd;III)F\n" + "U\tc\taaa\tn\t()F\tgetMiningTime\n";
        Notch125To147.Table t = Notch125To147.parse(new BufferedReader(new StringReader(table)))[0];
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Caller", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "run", "(Laaa;)F", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aaa", "n", "()F", false);
        mv.visitInsn(Opcodes.FRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("Caller", cw.toByteArray());
        Notch125To147.apply(t, NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("Caller"));
        assertTrue(m.contains("x1.mcc125$getMiningTime()F"), m.toString());
        assertEquals(0, Notch125To147.lastAdaptedCalls().size());
    }

    /** FML 2.x's cpw.mods.fml.common.Side is FML 3's relauncher.Side. */
    @Test
    void fmlTwoSideClassIsTheRelauncherSide() throws IOException {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Caller", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "run", "(Lcpw/mods/fml/common/Side;)Z", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "cpw/mods/fml/common/Side", "isClient", "()Z", false);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("Caller", cw.toByteArray());
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        assertTrue(members(classes.get("Caller")).contains("cpw/mods/fml/relauncher/Side.isClient()Z"));
    }

    /** An override of an unjoined game member is named after the Feather name, not left under the obfuscated letter (the 1.4.7 stage would rename the letter again). */
    @Test
    void overrideOfAnUnjoinedMemberCarriesTheSideIndependentName() throws IOException {
        String table = TABLE + "U\tc\tbbb\tq\t(Laaa;)V\tonQ\n";
        Notch125To147.Table t = Notch125To147.parse(new BufferedReader(new StringReader(table)))[0];
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "ItemZ", null, "bbb", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "q", "(Laaa;)V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("ItemZ", cw.toByteArray());
        Notch125To147.apply(t, NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("ItemZ"));
        assertTrue(m.contains("decl mcc125$onQ(Lx1;)V"), m.toString());
        assertEquals(1, Notch125To147.lastUnjoinedOverrides()[0]);
    }

    /** The server BaseMod.onTickInGame(MinecraftServer) of ModLoaderMP is void, the shim's boolean: a bridge with the boolean signature calls the mod's. */
    @Test
    void voidApiHookGetsABooleanBridge() throws IOException {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "mod_Tick", null, "BaseMod", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "onTickInGame", "(Lnet/minecraft/server/MinecraftServer;)V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("mod_Tick", cw.toByteArray());
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("mod_Tick"));
        assertTrue(m.contains("decl onTickInGame(Lnet/minecraft/server/MinecraftServer;)V"), m.toString());
        assertTrue(m.contains("decl onTickInGame(Lnet/minecraft/server/MinecraftServer;)Z"), "the shim shaped hook: " + m);
    }

    /** Calls whose descriptor names a type or result the shim has differently are rewritten (Railcraft's setCollisionHandler). */
    @Test
    void descriptorRewriteRowsApplyToCalls() throws IOException {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Caller2", null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "run", "(Lforge/IMinecartCollisionHandler;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 1);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, "SomeMinecart", "setCollisionHandler", "(Lforge/IMinecartCollisionHandler;)V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("Caller2", cw.toByteArray());
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("Caller2"));
        assertTrue(m.contains("SomeMinecart.setCollisionHandler(Lnet/minecraftforge/common/IMinecartCollisionHandler;)V"), m.toString());
    }

    /** ModLoaderMP of 1.0 and 1.1: a mod class extending BaseModMp is a BaseMod, so all its capitalised hooks and the capitalised ModLoaderMp statics are renamed. */
    @Test
    void modLoaderMpModsKeepTheirHooks() throws IOException {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "mod_Mp", null, "BaseModMp", new String[] {"ISpawnable"});
        for (String[] h : new String[][] {{"ModsLoaded", "()V"}, {"HandlePacket", "(LPacket230ModLoader;)V"}, {"OnTickInGame", "(Lnet/minecraft/server/MinecraftServer;)V"}}) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, h[0], h[1], null, null);
            mv.visitCode();
            if (h[0].equals("ModsLoaded")) {
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoaderMp", "Init", "()V", false);
                mv.visitVarInsn(Opcodes.ALOAD, 0);
                mv.visitInsn(Opcodes.ICONST_1);
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, "ModLoaderMp", "RegisterGUI", "(LBaseModMp;I)V", false);
            }
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 0);
            mv.visitEnd();
        }
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("mod_Mp", cw.toByteArray());
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        String m = members(classes.get("mod_Mp")).toString();
        assertTrue(m.contains("decl modsLoaded()V"), m);
        assertTrue(m.contains("decl handlePacket(Lnet/minecraft/src/Packet230ModLoader;)V"), m);
        assertTrue(m.contains("decl onTickInGame(Lnet/minecraft/server/MinecraftServer;)Z"), "the shim shaped hook: " + m);
        assertTrue(m.contains("initialize()V") && m.contains("registerGUI(Lnet/minecraft/src/BaseModMp;I)V"), m);
        assertEquals("net/minecraft/src/ISpawnable", new org.objectweb.asm.ClassReader(classes.get("mod_Mp")).getInterfaces()[0]);
    }

    /** A class that calls {@code n} members the release does not have, and names {@code uses}. */
    private static byte[] foreign(String name, int n, String uses) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        mv.visitCode();
        for (int i = 0; i < n; i++) mv.visitMethodInsn(Opcodes.INVOKESTATIC, "ddd", "q" + (char) ('a' + i), "()V", false);
        if (uses != null) {
            mv.visitLdcInsn(uses);
            mv.visitInsn(Opcodes.POP);
        }
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** Classes of an older build of the mod, compiled for another Minecraft: left out when only each other names them, kept when the mod still uses them. */
    @Test
    void unusedClassesOfAnotherReleaseAreLeftOut() throws IOException {
        Map<String, byte[]> classes = jar();
        classes.put("OldA", foreign("OldA", 9, "OldB"));
        classes.put("OldB", foreign("OldB", 9, "OldA"));
        classes.put("OldSmall", foreign("OldSmall", 3, null)); // too few names to tell
        classes.put("StillUsed", foreign("StillUsed", 9, "AlsoUsed"));
        classes.put("AlsoUsed", foreign("AlsoUsed", 9, null)); // through a class that stays
        classes.put("User", foreign("User", 0, "StillUsed"));
        classes.put("mod_Other", foreign("mod_Other", 9, null)); // an entry point: ModLoader finds it by its name
        List<String> notes = Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        assertEquals(java.util.Set.of("mod_Test", "TestItem", "OldSmall", "StillUsed", "AlsoUsed", "User", "mod_Other"), classes.keySet());
        assertTrue(notes.stream().anyMatch(n -> n.contains("OldA, OldB")), notes.toString());
    }

    private static byte[] empty(String name, String superName) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, superName, null);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** The player hook API is the layer's: a bundled copy goes, the add-on class keeps the API's name on the client and gets the server player's on the server. */
    @Test
    void theBundledPlayerHookApiIsDropped() throws IOException {
        for (int side = 0; side < 2; side++) {
            Map<String, byte[]> classes = new LinkedHashMap<>();
            for (String api : List.of("PlayerAPI", "PlayerBase", "PlayerBaseSorting")) classes.put(api, empty(api, "java/lang/Object"));
            classes.put("MyHooks", empty("MyHooks", "PlayerBase"));
            Notch125To147.Table table = Notch125To147.parse(new BufferedReader(new StringReader(TABLE)))[side];
            Notch125To147.apply(table, NotchNames.get("1.4.7"), classes);
            assertEquals(Set.of("MyHooks"), classes.keySet());
            assertEquals(side == 0 ? "PlayerBase" : "ServerPlayerBase", new ClassReader(classes.get("MyHooks")).getSuperName());
        }
    }

    /** A mod's own class that happens to be called PlayerBase stays the mod's. */
    @Test
    void aModsOwnPlayerBaseStays() throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("PlayerBase", empty("PlayerBase", "java/lang/Object"));
        Notch125To147.apply(client(), NotchNames.get("1.4.7"), classes);
        assertEquals(Set.of("PlayerBase"), classes.keySet());
    }

    // "sub" extends "base" in 1.2.5, both are y1 in 1.4.7; "rg".a takes a World there and a class of its own (x9) in 1.4.7; "md".i became a Map
    private static final String MERGED = String.join("\n",
            "C\tc\tbase\ty1", "C\tc\tsub\ty1", "C\tc\tddd\tx4", "C\tc\trg\ty2", "C\tc\tmd\ty3",
            "M\tc\tbase\th\t()Z\ty1\tq\t()Z", "M\tc\trg\ta\t(Lddd;)V\ty2\ta\t(Lx9;)V",
            "F\tc\tmd\ti\tLjava/util/List;\ty3\tg\tLjava/util/Map;") + "\n";

    private static byte[] user(String name, String superName, java.util.function.Consumer<MethodVisitor> code) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, superName, null);
        MethodVisitor m = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "go", "()V", null, null);
        m.visitCode();
        code.accept(m);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static List<String> merged(Map<String, byte[]> classes, String of) throws IOException {
        Notch125To147.apply(Notch125To147.parse(new BufferedReader(new StringReader(MERGED)))[0], NotchNames.get("1.4.7"), classes);
        return members(classes.get(of));
    }

    @Test
    void aMemberOfTheBaseClassIsFoundThroughASubclassMergedIntoIt() throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("User", user("User", "java/lang/Object", m -> {
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "sub", "h", "()Z", false);
            m.visitInsn(Opcodes.POP);
        }));
        assertTrue(merged(classes, "User").contains("y1.q()Z"), "base member: " + members(classes.get("User")));
    }

    @Test
    void aRetypedArgumentIsFoundThroughAModsSubclass() throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("Fake", user("Fake", "rg", m -> {}));
        classes.put("User", user("User", "java/lang/Object", m -> {
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitInsn(Opcodes.ACONST_NULL);
            m.visitTypeInsn(Opcodes.CHECKCAST, "ddd");
            m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "Fake", "a", "(Lddd;)V", false);
        }));
        assertTrue(merged(classes, "User").contains("Fake.a(Lx9;)V"), members(classes.get("User")).toString());
        List<String> casts = new ArrayList<>();
        new ClassReader(classes.get("User")).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int op, String type) {
                        casts.add(type);
                    }
                };
            }
        }, 0);
        assertEquals(List.of("x4", "x9"), casts);
    }

    @Test
    void aListThatBecameAMapKeepsItsTypeForTheForwardRule() throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("MazeData", user("MazeData", "md", m -> {}));
        classes.put("User", user("User", "java/lang/Object", m -> {
            for (String owner : List.of("md", "MazeData")) {
                m.visitInsn(Opcodes.ACONST_NULL);
                m.visitFieldInsn(Opcodes.GETFIELD, owner, "i", "Ljava/util/List;");
                m.visitInsn(Opcodes.POP);
            }
        }));
        List<String> m = merged(classes, "User");
        assertTrue(m.contains("y3.g:Ljava/util/List;"), m.toString());
        assertTrue(m.contains("MazeData.g:Ljava/util/List;"), m.toString());
    }

    /** The new letter with the old signature is another 1.4.7 method (the icon of a render pass): the mod's method must not become an override of that one. */
    @Test
    void overrideWhoseOldSignatureIsAnotherMethodToday() throws IOException {
        String table = "C\tc\tbbb\tup\nC\tc\tccc\tur\nB\tc\tbbb\ta\t(II)I\tup\ta\t(Lur;I)I\n";
        Notch125To147.Table t = Notch125To147.parse(new BufferedReader(new StringReader(table)))[0];
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "ItemX", null, "bbb", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "a", "(II)I", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ICONST_1);
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put("ItemX", cw.toByteArray());
        Notch125To147.apply(t, NotchNames.get("1.4.7"), classes);
        List<String> m = members(classes.get("ItemX"));
        assertFalse(m.contains("decl a(II)I"), "the colour is not the icon: " + m);
        assertTrue(m.contains("decl a(Lur;I)I"), "the 1.4.7 shaped bridge: " + m);
        assertTrue(m.contains("ItemX.mcc125$was$a$a(II)I"), "the bridge calls the original: " + m);
    }
}
