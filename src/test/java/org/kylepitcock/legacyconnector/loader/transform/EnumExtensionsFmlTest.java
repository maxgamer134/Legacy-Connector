package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.common.asm.enumextension.RuntimeEnumExtender;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/**
 * The enum extension file {@link EnumExtensions1201} writes, read by FML's own enum extender (FML checks it only while the game starts: a wrong
 * entry stops every mod). One create call per helper; every declared constant must load and land in the real 1.21.1 enum class.
 */
class EnumExtensionsFmlTest {
    @TempDir
    Path dir;

    /** A mod class with one create call per helper: the constant name a string constant, the key (where there is one) prefixed by the mod id. */
    private static byte[] modClass() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "mymod/Content", null, "java/lang/Object", null);
        var m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "init", "()V", null, null);
        m.visitCode();
        int n = 0;
        for (EnumExtensions1201.Spec s : EnumExtensions1201.SPECS) {
            Type[] args = Type.getArgumentTypes(s.desc());
            for (int i = 0; i < args.length; i++) {
                if (i == s.nameArg()) m.visitLdcInsn("THING_" + n);
                else if (i == s.keyArg()) m.visitLdcInsn("mymod:thing_" + n);
                else switch (args[i].getSort()) {
                    case Type.INT, Type.BOOLEAN -> m.visitInsn(Opcodes.ICONST_0);
                    case Type.FLOAT -> m.visitInsn(Opcodes.FCONST_0);
                    default -> m.visitInsn(Opcodes.ACONST_NULL);
                }
            }
            m.visitMethodInsn(Opcodes.INVOKESTATIC, s.owner(), s.name(), s.desc(), false);
            m.visitInsn(Opcodes.POP);
            n++;
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    @Test
    void fmlLoadsTheDeclaredConstantsAndAddsThemToTheRealEnums() throws Exception {
        Map<String, byte[]> classes = new HashMap<>();
        classes.put("mymod/Content.class", modClass());
        EnumExtensions1201.Result result = EnumExtensions1201.apply(classes, "mymod");
        assertTrue(result.unresolved.isEmpty(), result.unresolved.toString());
        assertEquals(EnumExtensions1201.SPECS.size(), result.entries.size());
        Path file = dir.resolve("enumextensions.json");
        Files.writeString(file, EnumExtensions1201.json(result.entries), StandardCharsets.UTF_8);

        IModInfo mod = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(), new Class<?>[] {IModInfo.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getModId" -> "mymod";
            case "toString" -> "mymod";
            case "hashCode" -> 1;
            case "equals" -> proxy == args[0];
            default -> null;
        });
        int issuesBefore = ModLoader.getLoadingIssues().size();
        RuntimeEnumExtender.loadEnumPrototypes(Map.of(mod, file));
        assertEquals(issuesBefore, ModLoader.getLoadingIssues().size(), () -> "FML reported: " + ModLoader.getLoadingIssues());

        Set<String> enums = new LinkedHashSet<>();
        for (EnumExtensions1201.Entry e : result.entries) enums.add(e.enumName());
        RuntimeEnumExtender extender = new RuntimeEnumExtender();
        for (String name : enums) {
            ClassNode node = new ClassNode();
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(name + ".class")) {
                new ClassReader(in.readAllBytes()).accept(node, 0);
            }
            assertTrue(extender.processClass(ILaunchPluginService.Phase.BEFORE, node, Type.getObjectType(name)), name + " was extended");
            Set<String> fields = new LinkedHashSet<>();
            for (FieldNode f : node.fields) fields.add(f.name);
            for (EnumExtensions1201.Entry e : result.entries) {
                if (e.enumName().equals(name)) assertTrue(fields.contains(e.field()), e.field() + " in " + name + ": " + fields);
            }
            // the extended class is still valid bytecode
            // ModLauncher recomputes maxima when writing plugin output; do the same before defining it here.
            ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            node.accept(w);
            new ClassReader(w.toByteArray()).accept(new ClassNode(), 0);
            if (name.equals("net/minecraft/client/model/HumanoidModel$ArmPose")) {
                byte[] bytes = w.toByteArray();
                Class<?> extended = new ClassLoader(getClass().getClassLoader()) {
                    Class<?> define() {
                        return defineClass(name.replace('/', '.'), bytes, 0, bytes.length);
                    }
                }.define();
                Object[] constants = extended.getEnumConstants(); // actually runs the constructor's non-null check
                Object pose = constants[constants.length - 1];
                var field = extended.getDeclaredField("forgeArmPose");
                field.setAccessible(true);
                assertNotNull(field.get(pose), "the declared pose must initialize before a mod binds its callback");
                java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
                net.neoforged.neoforge.client.IArmPoseTransformer callback = (model, entity, arm) -> calls.incrementAndGet();
                org.kylepitcock.legacyconnector.v1_20_1.migrate.EnumBind.set((Enum<?>) pose, "forgeArmPose", callback);
                assertSame(callback, field.get(pose));
                ((net.neoforged.neoforge.client.IArmPoseTransformer) field.get(pose)).applyTransform(null, null, null);
                assertEquals(1, calls.get(), "the legacy callback replaces the initialization placeholder");
            }
        }
    }
}
