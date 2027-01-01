package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Architectury 13 is installed beside the 1.20.1 mods and still has these methods: their rows apply all the same. */
class ArchitecturyOwnBuild1201Test implements Opcodes {
    private static final String REGISTRARS = "dev/architectury/registry/registries/RegistrarManager", MESSAGES = "dev/architectury/networking/simple/SimpleNetworkManager";
    private static final String KEY = "Lnet/minecraft/resources/ResourceKey;", LOCATION = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String GET = "(" + KEY + ")Ldev/architectury/registry/registries/Registrar;", ID = "(Ljava/lang/Object;" + KEY + ")" + LOCATION;
    private static final String DECODER = "Ljava/lang/String;Ldev/architectury/networking/simple/MessageDecoder;", MESSAGE = "Ldev/architectury/networking/simple/MessageType;";
    private static final String HELPERS = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
    @TempDir
    Path folder;

    @BeforeEach
    void install() throws Exception {
        Path jar = folder.resolve("architectury.jar");
        try (var out = new ZipOutputStream(Files.newOutputStream(jar))) {
            put(out, REGISTRARS, new String[][] {{"get", GET}, {"getId", ID}});
            put(out, MESSAGES, new String[][] {{"registerS2C", "(" + DECODER + ")" + MESSAGE}, {"registerS2C", "(" + DECODER + "Ljava/util/List;)" + MESSAGE},
                    {"registerC2S", "(" + DECODER + ")" + MESSAGE}, {"registerC2S", "(" + DECODER + "Ljava/util/List;)" + MESSAGE}});
        }
        NativeClasses1201.setJars(List.of(jar));
        assertNotNull(NativeClasses1201.info(REGISTRARS), "the installed class is known");
        assertNotNull(NativeClasses1201.info(MESSAGES), "the installed class is known");
    }

    @AfterEach
    void remove() {
        NativeClasses1201.setJars(List.of());
    }

    private static void put(ZipOutputStream out, String name, String[][] methods) throws java.io.IOException {
        var w = new ClassWriter(0);
        w.visit(V21, ACC_PUBLIC, name, null, "java/lang/Object", null);
        for (String[] m : methods) w.visitMethod(ACC_PUBLIC | ACC_NATIVE | (m[0].equals("getId") ? ACC_STATIC : 0), m[0], m[1], null, null).visitEnd();
        w.visitEnd();
        out.putNextEntry(new ZipEntry(name + ".class"));
        out.write(w.toByteArray());
    }

    /** The calls and casts a mod's one call becomes. */
    private static List<String> migrated(int opcode, String owner, String name, String desc) {
        var c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "test/User";
        c.superName = "java/lang/Object";
        List<Type> loads = new ArrayList<>();
        if (opcode != INVOKESTATIC) loads.add(Type.getObjectType(owner));
        loads.addAll(List.of(Type.getArgumentTypes(desc)));
        var m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", Type.getMethodDescriptor(Type.getReturnType(desc), loads.toArray(new Type[0])), null, null);
        for (int i = 0; i < loads.size(); i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = m.maxLocals = loads.size();
        c.methods.add(m);
        var h = new Mc1201Hierarchy();
        h.add(c);
        Mc1201Migration.apply(c, h);
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call) calls.add(call.owner.replace(HELPERS, "") + "." + call.name);
        return calls;
    }

    @Test
    void aRegistrarOfEnchantments() {
        assertEquals(List.of("ArchitecturyRegistryCompat.registryKey", REGISTRARS + ".get"), migrated(INVOKEVIRTUAL, REGISTRARS, "get", GET));
    }

    @Test
    void theIdOfAnEnchantment() {
        assertEquals(List.of("ArchitecturyRegistryCompat.getId"), migrated(INVOKESTATIC, REGISTRARS, "getId", ID));
    }

    @Test
    void messages() {
        for (String name : new String[] {"registerS2C", "registerC2S"}) {
            for (String more : new String[] {"", "Ljava/util/List;"}) {
                assertEquals(List.of("ArchitecturyMessageCompat." + name), migrated(INVOKEVIRTUAL, MESSAGES, name, "(" + DECODER + more + ")" + MESSAGE), name + more);
            }
        }
    }
}
