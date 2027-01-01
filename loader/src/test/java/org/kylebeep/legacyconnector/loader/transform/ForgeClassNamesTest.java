package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.kylebeep.legacyconnector.loader.EmbeddedJar;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.Opcodes;

/**
 * Forge's universal jars hold Forge's own classes with the game's obfuscated names: {@code GuiModList.initGui} is called {@code b} there, a name only its
 * superclass {@code bdw} (GuiScreen) explains. The jars here have the class names, superclasses, method names and descriptors of the released ones (Forge
 * 10.13.4.1614 and 14.23.5); the scan from them to the written list must give the keys the places ask for.
 */
class ForgeClassNamesTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    Path temp;

    private static final String PLUGIN = """
            package my;
            public class Plugin implements %s.fml.relauncher.IFMLLoadingPlugin {
                public String[] getASMTransformerClass() { return new String[] {"my.Transformer"}; }
                public String getModContainerClass() { return null; }
                public String getSetupClass() { return null; }
                public void injectData(java.util.Map<String, Object> data) {}
                public String getAccessTransformerClass() { return null; }
            }
            """;

    /** Calls {@code mod.Hooks.hook(<this if there is one>)} before each return of the method, whichever of its two names the class shown has. */
    private static final String TRANSFORMER = """
            package my;
            import org.objectweb.asm.*;
            import org.objectweb.asm.tree.*;
            public class Transformer implements net.minecraft.launchwrapper.IClassTransformer {
                public byte[] transform(String name, String shown, byte[] bytes) {
                    if (bytes == null || !"%1$s".equals(shown)) return bytes;
                    ClassNode c = new ClassNode();
                    new ClassReader(bytes).accept(c, 0);
                    for (Object o : c.methods) {
                        MethodNode m = (MethodNode) o;
                        if (!m.name.equals("%2$s") && !m.name.equals("%3$s")) continue;
                        for (AbstractInsnNode i : m.instructions.toArray()) {
                            if (i.getOpcode() < Opcodes.IRETURN || i.getOpcode() > Opcodes.RETURN) continue;
                            InsnList add = new InsnList();
                            add.add(new VarInsnNode(Opcodes.ALOAD, 0));
                            add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Hooks", "hook", "(Ljava/lang/Object;)V", false));
                            m.instructions.insertBefore(i, add);
                        }
                    }
                    ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    c.accept(w);
                    return w.toByteArray();
                }
            }
            """;

    private static byte[] type(String name, String above, int access, String method, String desc) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, above, null);
        if (method != null) {
            var m = w.visitMethod(access, method, desc, null, null);
            m.visitCode();
            char returned = desc.charAt(desc.indexOf(')') + 1);
            if (returned == 'V') m.visitInsn(Opcodes.RETURN);
            else {
                m.visitInsn(returned == 'L' ? Opcodes.ACONST_NULL : Opcodes.ICONST_1);
                m.visitInsn(returned == 'L' ? Opcodes.ARETURN : Opcodes.IRETURN);
            }
            m.visitMaxs(1, 9);
            m.visitEnd();
        }
        w.visitEnd();
        return w.toByteArray();
    }

    private Path jar(String file, Map<String, byte[]> classes) throws Exception {
        Path jar = temp.resolve(file);
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (var e : classes.entrySet()) {
                out.putNextEntry(new JarEntry(e.getKey() + ".class"));
                out.write(e.getValue());
            }
        }
        return jar;
    }

    private LegacyCoreModTransformers coremod(LegacyVersion version, String target, String inJar, String srg) throws Exception {
        return coremod(version, TRANSFORMER.formatted(target.replace('/', '.'), inJar, srg));
    }

    private LegacyCoreModTransformers coremod(LegacyVersion version, String source) throws Exception {
        Path api = temp.resolve("api.jar"), classes = Files.createDirectories(temp.resolve("classes"));
        EmbeddedJar.find("/META-INF/legacyconnector/coremod-api/" + version.id()).extract(api);
        Path plugin = Files.writeString(temp.resolve("Plugin.java"), PLUGIN.formatted(version == LegacyVersion.V1_7_10 ? "cpw.mods" : "net.minecraftforge"));
        Path transformer = Files.writeString(temp.resolve("Transformer.java"), source);
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler);
        assertEquals(0, compiler.run(null, null, null, "-proc:none", "-nowarn", "-cp", api + File.pathSeparator + System.getProperty("java.class.path"),
                "-d", classes.toString(), plugin.toString(), transformer.toString()));
        LegacyJar mod = new LegacyJar(jar("my.jar", Map.of("my/Plugin", Files.readAllBytes(classes.resolve("my/Plugin.class")),
                "my/Transformer", Files.readAllBytes(classes.resolve("my/Transformer.class")))));
        mod.version = version;
        mod.coreModClass = "my.Plugin";
        var transformers = LegacyCoreModTransformers.load(List.of(mod), Files.createDirectories(temp.resolve("cache")), temp, "CLIENT", null, version);
        assertFalse(transformers.isEmpty());
        return transformers;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        // the class, its superclass in the jar | the method there | the key the place asks for (CoremodSitesEdits.Client.MOD_LIST, GUI_FACTORY; CoremodSites1122.SPLASH_COLOUR; TerrainGen)
        "1.7.10|cpw/mods/fml/client/GuiModList|bdw|b|()V|func_73866_w_()V",
        "1.12.2|net/minecraftforge/fml/client/GuiModList|blk|b|()V|",
        "1.7.10|cpw/mods/fml/client/FMLClientHandler|java/lang/Object|getGuiFactoryFor|(Lcpw/mods/fml/common/ModContainer;)Lcpw/mods/fml/client/IModGuiFactory;"
                + "|getGuiFactoryFor(Lcpw/mods/fml/common/ModContainer;)Lcpw/mods/fml/client/IModGuiFactory;",
        "1.7.10|net/minecraftforge/event/terraingen/TerrainGen|java/lang/Object|saplingGrowTree|(Lahb;Ljava/util/Random;III)Z"
                + "|saplingGrowTree(Lnet/minecraft/world/World;Ljava/util/Random;III)Z",
        "1.12.2|net/minecraftforge/event/terraingen/TerrainGen|java/lang/Object|saplingGrowTree|(Lamu;Ljava/util/Random;Let;)Z"
                + "|saplingGrowTree(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;)Z",
        "1.12.2|net/minecraftforge/client/ForgeHooksClient|java/lang/Object|shouldCauseReequipAnimation|(Laip;Laip;I)Z"
                + "|shouldCauseReequipAnimation(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;I)Z",
        "1.12.2|net/minecraftforge/fml/client/SplashProgress|java/lang/Object|getHex|(Ljava/lang/String;I)I|getHex(Ljava/lang/String;I)I"})
    void aHookInForgesOwnClassHasTheKeyItsPlaceAsksFor(String mc, String type, String above, String method, String desc, String key) throws Exception {
        LegacyVersion version = mc.equals("1.7.10") ? LegacyVersion.V1_7_10 : LegacyVersion.V1_12_2;
        Path forge = jar("forge.jar", Map.of(type, type(type, above, Opcodes.ACC_PUBLIC, method, desc)));
        Path client = jar("client.jar", above.contains("/") ? Map.of("a", type("a", "java/lang/Object", 0, null, null))
                : Map.of(above, type(above, "java/lang/Object", Opcodes.ACC_PUBLIC, method, desc)));
        Path list = temp.resolve("coremod-hooks-" + mc + ".txt");
        CoremodHookScan.write(coremod(version, type, method, key == null ? "none" : key.substring(0, key.indexOf('('))), client, ForgeBinPatches.of(forge), list, mc);
        List<String> keys = Files.exists(list) ? Files.readAllLines(list).stream().filter(l -> l.contains("\tmod/Hooks\t")).map(l -> l.substring(0, l.indexOf('\t'))).toList() : List.of();
        // no key: a class of Forge's without a place is not shown
        assertEquals(key == null ? List.of() : List.of(type + "." + key + "#tail"), keys);
    }

    /** ForgeHooksClient.shouldCauseReequipAnimation instruction by instruction as Forge 1.12.2's jar has it (obfuscated names: aip = ItemStack, ain = Item). */
    private static byte[] reequip() {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, HOOKS_CLIENT, null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "slotMainHand", "I", null, null).visitEnd();
        var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "shouldCauseReequipAnimation", "(Laip;Laip;I)Z", null, null);
        Label one = new Label(), lowered = new Label(), both = new Label(), same = new Label(), stored = new Label(), ask = new Label();
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aip", "b", "()Z", false);
        m.visitVarInsn(Opcodes.ISTORE, 3);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aip", "b", "()Z", false);
        m.visitVarInsn(Opcodes.ISTORE, 4);
        m.visitVarInsn(Opcodes.ILOAD, 3);
        m.visitJumpInsn(Opcodes.IFEQ, one);
        m.visitVarInsn(Opcodes.ILOAD, 4);
        m.visitJumpInsn(Opcodes.IFEQ, one);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(one);
        m.visitVarInsn(Opcodes.ILOAD, 3);
        m.visitJumpInsn(Opcodes.IFNE, lowered);
        m.visitVarInsn(Opcodes.ILOAD, 4);
        m.visitJumpInsn(Opcodes.IFEQ, both);
        m.visitLabel(lowered);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitLabel(both);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitVarInsn(Opcodes.ISTORE, 5);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitInsn(Opcodes.ICONST_M1);
        m.visitJumpInsn(Opcodes.IF_ICMPEQ, ask);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitFieldInsn(Opcodes.GETSTATIC, HOOKS_CLIENT, "slotMainHand", "I");
        m.visitJumpInsn(Opcodes.IF_ICMPEQ, same);
        m.visitInsn(Opcodes.ICONST_1);
        m.visitJumpInsn(Opcodes.GOTO, stored);
        m.visitLabel(same);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitLabel(stored);
        m.visitVarInsn(Opcodes.ISTORE, 5);
        m.visitVarInsn(Opcodes.ILOAD, 2);
        m.visitFieldInsn(Opcodes.PUTSTATIC, HOOKS_CLIENT, "slotMainHand", "I");
        m.visitLabel(ask);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aip", "c", "()Lain;", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.ILOAD, 5);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "ain", "shouldCauseReequipAnimation", "(Laip;Laip;Z)Z", false);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(4, 6);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static final String HOOKS_CLIENT = "net/minecraftforge/client/ForgeHooksClient";

    /** A coremod that replaces the whole method by a call of its own is listed under the key CoremodSitesR8A1122.REEQUIP asks for. */
    @org.junit.jupiter.api.Test
    void theHandQuestionReplacedAsAWholeIsListed() throws Exception {
        String whole = """
                package my;
                import org.objectweb.asm.*;
                import org.objectweb.asm.tree.*;
                public class Transformer implements net.minecraft.launchwrapper.IClassTransformer {
                    public byte[] transform(String name, String shown, byte[] bytes) {
                        if (bytes == null || !"net.minecraftforge.client.ForgeHooksClient".equals(shown)) return bytes;
                        ClassNode c = new ClassNode();
                        new ClassReader(bytes).accept(c, 0);
                        for (Object o : c.methods) {
                            MethodNode m = (MethodNode) o;
                            if (!m.name.equals("shouldCauseReequipAnimation")) continue;
                            m.instructions.clear();
                            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
                            m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
                            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Hooks", "hand", m.desc, false));
                            m.instructions.add(new InsnNode(Opcodes.IRETURN));
                        }
                        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                        c.accept(w);
                        return w.toByteArray();
                    }
                }
                """;
        Path forge = jar("forge.jar", Map.of(HOOKS_CLIENT, reequip())), client = jar("client.jar", Map.of("aip", type("aip", "java/lang/Object", 0, null, null)));
        Path list = temp.resolve("coremod-hooks-1.12.2.txt");
        CoremodHookScan.write(coremod(LegacyVersion.V1_12_2, whole), client, ForgeBinPatches.of(forge), list, "1.12.2");
        List<String> lines = Files.readAllLines(list).stream().filter(l -> l.contains("\tmod/Hooks\t")).toList();
        assertEquals(1, lines.size(), lines.toString());
        String[] columns = lines.getFirst().split("\t", -1);
        assertEquals(HOOKS_CLIENT + ".shouldCauseReequipAnimation(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;I)Z#replace:func_77973_b()Lnet/minecraft/item/Item;",
                columns[0]);
        assertEquals("hand", columns[2]);
    }
}
