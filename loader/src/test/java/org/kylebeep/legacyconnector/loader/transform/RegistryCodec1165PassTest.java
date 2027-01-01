package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** 1.16's Registry was a Codec: where a mod holds, passes or returns one as a Codec, it becomes the registry's byNameCodec() right after it is pushed. */
class RegistryCodec1165PassTest {
    private static final String REG = "Lnet/minecraft/core/Registry;";
    private static final String DEF = "Lnet/minecraft/core/DefaultedRegistry;";
    private static final String CODEC = "Lcom/mojang/serialization/Codec;";

    private static ClassNode cls() {
        ClassNode c = new ClassNode();
        c.version = V17;
        c.access = ACC_PUBLIC;
        c.name = "mod/Codecs";
        c.superName = "java/lang/Object";
        return c;
    }

    private static MethodNode method(ClassNode c, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, name, desc, null, null);
        c.methods.add(m);
        m.maxStack = 4;
        m.maxLocals = 4;
        return m;
    }

    /** The instructions each converter call follows, as "opcode:name". */
    private static List<String> convertedAfter(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof MethodInsnNode mi && mi.owner.equals(RegistryCodec1165Pass.HELPER) && mi.name.equals("codec")) {
                AbstractInsnNode p = in.getPrevious();
                out.add(p.getOpcode() + ":" + (p instanceof org.objectweb.asm.tree.FieldInsnNode f ? f.name : p instanceof org.objectweb.asm.tree.VarInsnNode v ? "local" + v.var : "?"));
            }
        }
        return out;
    }

    @Test
    void aRegistryStoredPassedOrReturnedAsACodecBecomesItsCodec() {
        ClassNode c = cls();
        // static Codec BLOCK = Registry.BLOCK; static Codec ENCHANTMENT = Registry.ENCHANTMENT; (DataPack Anvil's Codecs)
        MethodNode clinit = method(c, "<clinit>", "()V");
        clinit.visitFieldInsn(GETSTATIC, "net/minecraft/core/Registry", "BLOCK", DEF);
        clinit.visitFieldInsn(PUTSTATIC, c.name, "BLOCK", CODEC);
        clinit.visitFieldInsn(GETSTATIC, "net/minecraft/core/Registry", "ENCHANTMENT", REG);
        clinit.visitFieldInsn(PUTSTATIC, c.name, "ENCHANTMENT", CODEC);
        // a registry kept in a local, then handed to a method taking a Codec
        clinit.visitFieldInsn(GETSTATIC, "net/minecraft/core/Registry", "ITEM", DEF);
        clinit.visitVarInsn(ASTORE, 0);
        clinit.visitVarInsn(ALOAD, 0);
        clinit.visitLdcInsn("item");
        clinit.visitMethodInsn(INVOKESTATIC, "mod/Util", "field", "(" + CODEC + "Ljava/lang/String;)V", false);
        // a registry used as a registry stays one
        clinit.visitFieldInsn(GETSTATIC, "net/minecraft/core/Registry", "FLUID", DEF);
        clinit.visitFieldInsn(PUTSTATIC, c.name, "FLUIDS", REG);
        // stored both as a codec and as a registry (DUP): left alone, a conversion would break the registry use
        clinit.visitFieldInsn(GETSTATIC, "net/minecraft/core/Registry", "POTION", DEF);
        clinit.visitInsn(DUP);
        clinit.visitFieldInsn(PUTSTATIC, c.name, "POTIONS", REG);
        clinit.visitFieldInsn(PUTSTATIC, c.name, "POTION_CODEC", CODEC);
        clinit.visitInsn(RETURN);
        // static Codec codec() { return Registry.BIOME_SOURCE; }
        MethodNode ret = method(c, "codec", "()" + CODEC);
        ret.visitFieldInsn(GETSTATIC, "net/minecraft/core/Registry", "BIOME_SOURCE", REG);
        ret.visitInsn(ARETURN);

        assertEquals(4, RegistryCodec1165Pass.apply(c));
        assertEquals(List.of(GETSTATIC + ":BLOCK", GETSTATIC + ":ENCHANTMENT", ALOAD + ":local0"), convertedAfter(clinit));
        assertEquals(List.of(GETSTATIC + ":BIOME_SOURCE"), convertedAfter(ret));
        assertTrue(convertedAfter(method(c, "none", "()V")).isEmpty());
    }

    @Test
    void aMethodWithoutRegistriesIsNotAnalysed() {
        ClassNode c = cls();
        MethodNode m = method(c, "run", "()V");
        m.visitFieldInsn(GETSTATIC, "mod/Other", "CODEC", CODEC);
        m.visitFieldInsn(PUTSTATIC, c.name, "C", CODEC);
        m.visitInsn(RETURN);
        assertEquals(0, RegistryCodec1165Pass.apply(c));
    }

    /** Read in the clients: 1.17.1's Registry implements Codec, 1.18.1's does not. */
    @Test
    void theVersionsWhoseRegistryWasACodec() {
        for (String version : List.of("1.16.5", "1.17.1")) assertTrue(RegistryCodec1165Pass.appliesTo(version), version);
        for (String version : List.of("1.18.1", "1.18.2", "1.20.1")) org.junit.jupiter.api.Assertions.assertFalse(RegistryCodec1165Pass.appliesTo(version), version);
    }
}
