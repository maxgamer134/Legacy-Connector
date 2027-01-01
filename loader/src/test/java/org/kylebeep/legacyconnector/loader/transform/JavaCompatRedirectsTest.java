package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** The Java 8 to 21 call redirects: each rewrite keeps the operand stack shape, which is what these tests pin down. */
class JavaCompatRedirectsTest implements Opcodes {
    private static final String COMPAT = "org/kylebeep/legacyconnector/compat/jdk/";

    private static ClassNode node(String name) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        return n;
    }

    private static MethodNode method(ClassNode n, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, name, desc, null, null);
        m.maxStack = 4;
        m.maxLocals = 4;
        n.methods.add(m);
        return m;
    }

    /** Opcode and member of every real instruction, e.g. {@code 184 a/B.c(D)}. */
    private static List<String> insns(MethodNode m) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() < 0) continue;
            String op = Integer.toString(i.getOpcode());
            if (i instanceof MethodInsnNode c) op += " " + c.owner + "." + c.name + c.desc;
            else if (i instanceof FieldInsnNode f) op += " " + f.owner + "." + f.name;
            else if (i instanceof TypeInsnNode t) op += " " + t.desc;
            out.add(op);
        }
        return out;
    }

    private static String op(int opcode, String rest) {
        return opcode + (rest.isEmpty() ? "" : " " + rest);
    }

    @Test
    void thisComputersAddressGoesThroughTheLayer() {
        ClassNode n = node("t/Server");
        MethodNode m = method(n, "f", "()V");
        m.visitMethodInsn(INVOKESTATIC, "java/net/InetAddress", "getLoopbackAddress", "()Ljava/net/InetAddress;", false);
        m.visitMethodInsn(INVOKESTATIC, "java/net/InetAddress", "getLocalHost", "()Ljava/net/InetAddress;", false);
        m.visitMethodInsn(INVOKESTATIC, "java/net/InetAddress", "getByName", "(Ljava/lang/String;)Ljava/net/InetAddress;", false);
        m.visitMethodInsn(INVOKESTATIC, "java/net/InetAddress", "getAllByName", "(Ljava/lang/String;)[Ljava/net/InetAddress;", false);
        assertEquals(3, JavaCompatRedirects.apply(n));
    }

    /** A settings file a mod refused is its own copy: the files it names go through the layer. */
    @Test
    void theFilesAModNamesGoThroughTheLayer() {
        ClassNode n = node("t/Files");
        MethodNode m = method(n, "f", "(Ljava/io/File;)Ljava/io/File;");
        m.visitTypeInsn(NEW, "java/io/File");
        m.visitInsn(DUP);
        m.visitTypeInsn(NEW, "java/io/File");
        m.visitInsn(DUP);
        m.visitVarInsn(ALOAD, 0);
        m.visitLdcInsn("config");
        m.visitMethodInsn(INVOKESPECIAL, "java/io/File", "<init>", "(Ljava/io/File;Ljava/lang/String;)V", false);
        m.visitLdcInsn("IC2.ini");
        m.visitMethodInsn(INVOKESPECIAL, "java/io/File", "<init>", "(Ljava/io/File;Ljava/lang/String;)V", false);
        m.visitInsn(ARETURN);
        assertEquals(2, JavaCompatRedirects.apply(n));
        String file = op(INVOKESTATIC, COMPAT + "FileCompat.file(Ljava/io/File;Ljava/lang/String;)Ljava/io/File;");
        assertEquals(List.of("25", "18", file, "18", file, "176"), insns(m));
    }

    /** A file made from arguments with a branch in them, and one from an address, stay as they are. */
    @Test
    void aFileMadeAcrossABranchStays() {
        ClassNode n = node("t/Branch");
        MethodNode m = method(n, "f", "(Z)V");
        org.objectweb.asm.Label other = new org.objectweb.asm.Label(), end = new org.objectweb.asm.Label();
        m.visitTypeInsn(NEW, "java/io/File");
        m.visitInsn(DUP);
        m.visitVarInsn(ILOAD, 0);
        m.visitJumpInsn(IFEQ, other);
        m.visitLdcInsn("a");
        m.visitJumpInsn(GOTO, end);
        m.visitLabel(other);
        m.visitLdcInsn("b");
        m.visitLabel(end);
        m.visitMethodInsn(INVOKESPECIAL, "java/io/File", "<init>", "(Ljava/lang/String;)V", false);
        m.visitTypeInsn(NEW, "java/io/File");
        m.visitInsn(DUP);
        m.visitInsn(ACONST_NULL);
        m.visitMethodInsn(INVOKESPECIAL, "java/io/File", "<init>", "(Ljava/net/URI;)V", false);
        assertEquals(0, JavaCompatRedirects.apply(n));
    }

    private static MethodNode errorWindow(ClassNode n, boolean contents) {
        MethodNode m = method(n, "error", "(Ljava/lang/String;)V");
        m.visitTypeInsn(NEW, "javax/swing/JFrame");
        m.visitInsn(DUP);
        m.visitLdcInsn("Error");
        m.visitMethodInsn(INVOKESPECIAL, "javax/swing/JFrame", "<init>", "(Ljava/lang/String;)V", false);
        m.visitVarInsn(ASTORE, 1);
        m.visitVarInsn(ALOAD, 1);
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKEVIRTUAL, "javax/swing/JFrame", "setVisible", "(Z)V", false);
        if (contents) {
            m.visitVarInsn(ALOAD, 1);
            m.visitMethodInsn(INVOKEVIRTUAL, "javax/swing/JFrame", "pack", "()V", false);
        }
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, 0);
        m.visitLdcInsn("Error");
        m.visitInsn(ICONST_0);
        m.visitMethodInsn(INVOKESTATIC, "javax/swing/JOptionPane", "showMessageDialog", "(Ljava/awt/Component;Ljava/lang/Object;Ljava/lang/String;I)V", false);
        return m;
    }

    /** The window a mod opens only to put its error message in front of it cannot open here: the message is asked for without one. */
    @Test
    void aWindowMadeOnlyForAMessageIsNotOpened() {
        ClassNode n = node("t/Window");
        MethodNode m = errorWindow(n, false);
        assertEquals(3, JavaCompatRedirects.apply(n));
        assertEquals(List.of("18", op(INVOKESTATIC, COMPAT + "DialogCompat.owner(Ljava/lang/String;)Ljavax/swing/JFrame;"), "58", "25", "4",
                op(INVOKESTATIC, COMPAT + "DialogCompat.setVisible(Ljavax/swing/JFrame;Z)V"), "25", "25", "18", "3",
                op(INVOKESTATIC, COMPAT + "DialogCompat.showMessageDialog(Ljava/awt/Component;Ljava/lang/Object;Ljava/lang/String;I)V")), insns(m));
    }

    /** A window with contents of its own is the mod's tool, not the frame of a message. */
    @Test
    void aWindowWithContentsStaysAsItIs() {
        ClassNode n = node("t/Tool");
        MethodNode m = errorWindow(n, true);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKEVIRTUAL, "javax/swing/JFrame.pack()V")));
    }

    @Test
    void theChoiceOfDrawBuffersGoesThroughTheLayer() {
        ClassNode n = node("t/Buffers");
        MethodNode m = method(n, "f", "()V");
        List<String> expected = new ArrayList<>();
        for (String d : new String[] {"(Ljava/nio/IntBuffer;)V", "(I)V"}) {
            m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/GL20", "glDrawBuffers", d, false);
            m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/ARBDrawBuffers", "glDrawBuffersARB", d, false);
            m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/ATIDrawBuffers", "glDrawBuffersATI", d, false);
            for (int i = 0; i < 3; i++) expected.add(op(INVOKESTATIC, COMPAT + "GlCompat.glDrawBuffers" + d));
        }
        assertEquals(6, JavaCompatRedirects.apply(n));
        assertEquals(expected, insns(m));
    }

    /** Mods look for a game field by its name or type among the declared ones: both are asked of the layer, which knows what they were in the mod's game. */
    @Test
    void aFieldsNameAndTypeAreThoseOfTheModsGame() {
        ClassNode n = node("t/Fields");
        MethodNode m = method(n, "f", "()V");
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/reflect/Field", "getName", "()Ljava/lang/String;", false);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/reflect/Field", "getType", "()Ljava/lang/Class;", false);
        assertEquals(2, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(INVOKESTATIC, COMPAT + "ReflectionCompat.getName(Ljava/lang/reflect/Field;)Ljava/lang/String;"),
                op(INVOKESTATIC, COMPAT + "ReflectionCompat.getType(Ljava/lang/reflect/Field;)Ljava/lang/Class;")), insns(m));
    }

    @Test
    void framebufferBlitsGoThroughTheLayer() {
        ClassNode n = node("t/Blit");
        MethodNode m = method(n, "f", "()V");
        String blit = "(IIIIIIIIII)V";
        m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/GL30", "glBlitFramebuffer", blit, false);
        m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/ARBFramebufferObject", "glBlitFramebuffer", blit, false);
        m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/EXTFramebufferBlit", "glBlitFramebufferEXT", blit, false);
        assertEquals(3, JavaCompatRedirects.apply(n));
        String to = op(INVOKESTATIC, COMPAT + "GlCompat.glBlitFramebuffer" + blit);
        assertEquals(List.of(to, to, to), insns(m));
    }

    @Test
    void renderbufferNumbersGoThroughTheLayer() {
        ClassNode n = node("t/Shared");
        MethodNode m = method(n, "f", "()V");
        for (String[] c : new String[][] {{"GL30", ""}, {"ARBFramebufferObject", ""}, {"EXTFramebufferObject", "EXT"}}) {
            m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/" + c[0], "glBindRenderbuffer" + c[1], "(II)V", false);
            m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/opengl/" + c[0], "glFramebufferRenderbuffer" + c[1], "(IIII)V", false);
        }
        assertEquals(6, JavaCompatRedirects.apply(n));
        String bind = op(INVOKESTATIC, COMPAT + "GlCompat.glBindRenderbuffer(II)V"), attach = op(INVOKESTATIC, COMPAT + "GlCompat.glFramebufferRenderbuffer(IIII)V");
        assertEquals(List.of(bind, attach, bind, attach, bind, attach), insns(m));
    }

    @Test
    void redirectsGuavasDroppedCloseQuietly() {
        ClassNode n = node("t/Close");
        MethodNode m = method(n, "x", "(Ljava/io/Closeable;)V");
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(ALOAD, 0));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "com/google/common/io/Closeables", "closeQuietly", "(Ljava/io/Closeable;)V", false));
        JavaCompatRedirects.apply(n);
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "GuavaCompat.closeQuietly(Ljava/io/Closeable;)V")), insns(m).toString());
    }

    /** The game's sound engine starts after the mods: a call without a context breaks LWJGL's OpenAL for the whole session. */
    @Test
    void openAlCallsAskForAContextFirst() {
        ClassNode n = node("t/Audio");
        MethodNode m = method(n, "f", "(Ljava/nio/IntBuffer;)V");
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/openal/AL10", "alGenSources", "(Ljava/nio/IntBuffer;)V", false);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/openal/AL10", "alSourcePlay", "(Ljava/nio/IntBuffer;)V", false);
        m.visitMethodInsn(INVOKESTATIC, "legacyconnector_synth/vb1_7_3/org/lwjgl/openal/AL10", "alGetError", "()I", false);
        m.visitInsn(POP);
        m.visitMethodInsn(INVOKESTATIC, "org/lwjgl/openal/ALC", "destroy", "()V", false);
        m.visitInsn(RETURN);
        JavaCompatRedirects.apply(n);
        JavaCompatRedirects.apply(n);
        List<String> is = insns(m);
        String ready = op(INVOKESTATIC, COMPAT + "OpenAlCompat.ready()V");
        assertEquals(2, is.stream().filter(ready::equals).count(), is.toString());
        assertEquals(ready, is.get(is.indexOf(op(INVOKESTATIC, "org/lwjgl/openal/AL10.alGenSources(Ljava/nio/IntBuffer;)V")) - 1));
        assertEquals(ready, is.get(is.indexOf(op(INVOKESTATIC, "org/lwjgl/openal/AL10.alSourcePlayv(Ljava/nio/IntBuffer;)V")) - 1));
    }

    @Test
    void theServerThreadsClassIsAQuestionForTheSide() {
        ClassNode n = node("t/Side");
        MethodNode m = method(n, "f", "()Z");
        m.visitMethodInsn(INVOKESTATIC, "java/lang/Thread", "currentThread", "()Ljava/lang/Thread;", false);
        m.visitTypeInsn(INSTANCEOF, "legacyconnector_synth/v1_4_7/net/minecraft/server/ThreadMinecraftServer");
        m.visitInsn(IRETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, "org/kylebeep/legacyconnector/v1_6_4/bridge/ServerThreads.isServerThread(Ljava/lang/Object;)Z")), insns(m).toString());
    }

    @Test
    void redirectsUuidParsingForLegacyCode() {
        ClassNode n = node("t/Uuid");
        MethodNode m = method(n, "f", "(Ljava/lang/String;)Ljava/util/UUID;");
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, "java/util/UUID", "fromString", "(Ljava/lang/String;)Ljava/util/UUID;", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "UuidCompat.fromString(Ljava/lang/String;)Ljava/util/UUID;")));
    }

    @Test
    void methodHandleSetterAndModifierReadsKeepStackShape() {
        ClassNode n = node("t/LegacyReflection");
        MethodNode m = method(n, "f", "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/reflect/Field;)V");
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/invoke/MethodHandles$Lookup", "unreflectSetter", "(Ljava/lang/reflect/Field;)Ljava/lang/invoke/MethodHandle;", false);
        m.visitInsn(POP);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/reflect/Field", "getModifiers", "()I", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        assertEquals(2, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "ReflectionCompat.unreflectSetter(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/reflect/Field;)Ljava/lang/invoke/MethodHandle;")));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "ReflectionCompat.getModifiers(Ljava/lang/reflect/Field;)I")));
    }

    @Test
    void scriptEngineLookupKeepsReceiverAndName() {
        ClassNode n = node("t/Script");
        MethodNode m = method(n, "f", "(Ljavax/script/ScriptEngineManager;)Ljavax/script/ScriptEngine;");
        m.visitVarInsn(ALOAD, 0);
        m.visitLdcInsn("Nashorn");
        m.visitMethodInsn(INVOKEVIRTUAL, "javax/script/ScriptEngineManager", "getEngineByName", "(Ljava/lang/String;)Ljavax/script/ScriptEngine;", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "ScriptEngineCompat.getEngineByName(Ljavax/script/ScriptEngineManager;Ljava/lang/String;)Ljavax/script/ScriptEngine;")));
    }

    @Test
    void aScriptsTextPassesTheLayer() {
        ClassNode n = node("t/Script");
        MethodNode m = method(n, "f", "(Ljavax/script/ScriptEngine;Ljavax/script/Compilable;Ljava/lang/String;Ljava/io/Reader;)V");
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 2);
        m.visitMethodInsn(INVOKEINTERFACE, "javax/script/ScriptEngine", "eval", "(Ljava/lang/String;)Ljava/lang/Object;", true);
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, 3);
        m.visitMethodInsn(INVOKEINTERFACE, "javax/script/Compilable", "compile", "(Ljava/io/Reader;)Ljavax/script/CompiledScript;", true);
        m.visitInsn(RETURN);
        assertEquals(2, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "ScriptEngineCompat.eval(Ljavax/script/ScriptEngine;Ljava/lang/String;)Ljava/lang/Object;")));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "ScriptEngineCompat.compile(Ljavax/script/Compilable;Ljava/io/Reader;)Ljavax/script/CompiledScript;")));
    }

    @Test
    void classGetDeclaredFieldBecomesStaticWithReceiverFirst() {
        ClassNode n = node("t/A");
        MethodNode m = method(n, "f", "(Ljava/lang/Class;)Ljava/lang/reflect/Field;");
        m.visitVarInsn(ALOAD, 0);
        m.visitLdcInsn("modifiers");
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getDeclaredField", "(Ljava/lang/String;)Ljava/lang/reflect/Field;", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "ReflectionCompat.getDeclaredField(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/reflect/Field;")),
                insns(m).toString());
    }

    /** A lambda made from {@code Property::getValue}: Function.apply(Object) implemented by a method handle in the bootstrap arguments. */
    private static org.objectweb.asm.tree.InvokeDynamicInsnNode methodReference(MethodNode m, String owner, String name, String desc, int tag) {
        org.objectweb.asm.Handle metafactory = new org.objectweb.asm.Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                        + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);
        String erased = "(Ljava/lang/Object;)Ljava/lang/Object;";
        String instantiated = "(L" + owner + ";)Ljava/lang/String;";
        m.visitInvokeDynamicInsn("apply", "()Ljava/util/function/Function;", metafactory, org.objectweb.asm.Type.getType(erased),
                new org.objectweb.asm.Handle(tag, owner, name, desc, false), org.objectweb.asm.Type.getType(instantiated));
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        return (org.objectweb.asm.tree.InvokeDynamicInsnNode) m.instructions.getFirst();
    }

    @Test
    void methodReferenceToARedirectedVirtualMethodBecomesAStaticHandle() {
        ClassNode n = node("t/Ref");
        MethodNode m = method(n, "f", "()V");
        var indy = methodReference(m, "com/mojang/authlib/properties/Property", "getValue", "()Ljava/lang/String;", H_INVOKEVIRTUAL);
        assertEquals(1, JavaCompatRedirects.apply(n));
        org.objectweb.asm.Handle h = (org.objectweb.asm.Handle) indy.bsmArgs[1];
        assertEquals(H_INVOKESTATIC, h.getTag());
        assertEquals(COMPAT + "LibraryCompat", h.getOwner());
        assertEquals("getValue", h.getName());
        assertEquals("(Lcom/mojang/authlib/properties/Property;)Ljava/lang/String;", h.getDesc());
        // the lambda's own types are unchanged
        assertEquals("(Ljava/lang/Object;)Ljava/lang/Object;", indy.bsmArgs[0].toString());
        assertEquals("(Lcom/mojang/authlib/properties/Property;)Ljava/lang/String;", indy.bsmArgs[2].toString());
    }

    @Test
    void methodReferencesToOtherMethodsAndSuperReferencesAreLeftAlone() {
        ClassNode n = node("t/Ref2");
        MethodNode m = method(n, "f", "()V");
        var indy = methodReference(m, "java/lang/Object", "toString", "()Ljava/lang/String;", H_INVOKEVIRTUAL);
        ClassNode n2 = node("t/Ref3");
        MethodNode m2 = method(n2, "f", "()V");
        var special = methodReference(m2, "com/mojang/authlib/properties/Property", "getValue", "()Ljava/lang/String;", H_INVOKESPECIAL);
        assertEquals(0, JavaCompatRedirects.apply(n));
        assertEquals(0, JavaCompatRedirects.apply(n2));
        assertEquals(H_INVOKEVIRTUAL, ((org.objectweb.asm.Handle) indy.bsmArgs[1]).getTag());
        assertEquals(H_INVOKESPECIAL, ((org.objectweb.asm.Handle) special.bsmArgs[1]).getTag());
    }

    @Test
    void superCallsToARedirectedMethodAreLeftAlone() {
        ClassNode n = node("t/B");
        MethodNode m = method(n, "f", "(Ljava/lang/StringBuilder;)V");
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/StringBuilder", "append", "(B)Ljava/lang/StringBuilder;", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        assertEquals(0, JavaCompatRedirects.apply(n));
    }

    @Test
    void narrowAppendOverloadWidensToInt() {
        ClassNode n = node("t/C");
        MethodNode m = method(n, "f", "(Ljava/lang/StringBuilder;)V");
        m.visitVarInsn(ALOAD, 0);
        m.visitInsn(ICONST_1);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(B)Ljava/lang/StringBuilder;", false);
        m.visitInsn(POP);
        m.visitInsn(RETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKEVIRTUAL, "java/lang/StringBuilder.append(I)Ljava/lang/StringBuilder;")), insns(m).toString());
    }

    @Test
    void stopwatchConstructorBecomesFactoryAndDropsNewDup() {
        ClassNode n = node("t/D");
        MethodNode m = method(n, "f", "()Ljava/lang/Object;");
        m.visitTypeInsn(NEW, "com/google/common/base/Stopwatch");
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, "com/google/common/base/Stopwatch", "<init>", "()V", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(INVOKESTATIC, "com/google/common/base/Stopwatch.createUnstarted()Lcom/google/common/base/Stopwatch;"), op(ARETURN, "")),
                insns(m));
    }

    @Test
    void factoryRewriteKeepsArgumentsAndSkipsNestedConstructors() {
        ClassNode n = node("t/E");
        MethodNode m = method(n, "f", "()Ljava/lang/Object;");
        // new AttributeKey(new String("x")): the nested NEW/<init> pair belongs to the argument
        m.visitTypeInsn(NEW, "io/netty/util/AttributeKey");
        m.visitInsn(DUP);
        m.visitTypeInsn(NEW, "java/lang/String");
        m.visitInsn(DUP);
        m.visitLdcInsn("x");
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/String", "<init>", "(Ljava/lang/String;)V", false);
        m.visitMethodInsn(INVOKESPECIAL, "io/netty/util/AttributeKey", "<init>", "(Ljava/lang/String;)V", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        List<String> expected = List.of(op(NEW, "java/lang/String"), op(DUP, ""), op(LDC, ""),
                op(INVOKESPECIAL, "java/lang/String.<init>(Ljava/lang/String;)V"),
                op(INVOKESTATIC, "io/netty/util/AttributeKey.valueOf(Ljava/lang/String;)Lio/netty/util/AttributeKey;"), op(ARETURN, ""));
        assertEquals(expected, insns(m));
    }

    @Test
    void aClassMayConstructItsOwnFactoryTarget() {
        ClassNode n = node("com/google/common/base/Stopwatch");
        MethodNode m = method(n, "f", "()Ljava/lang/Object;");
        m.visitTypeInsn(NEW, "com/google/common/base/Stopwatch");
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, "com/google/common/base/Stopwatch", "<init>", "()V", false);
        m.visitInsn(ARETURN);
        assertEquals(0, JavaCompatRedirects.apply(n));
    }

    @Test
    void charMatcherConstantsBecomeFactoryCalls() {
        ClassNode n = node("t/F");
        MethodNode m = method(n, "f", "()Ljava/lang/Object;");
        m.visitFieldInsn(GETSTATIC, "com/google/common/base/CharMatcher", "WHITESPACE", "Lcom/google/common/base/CharMatcher;");
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(INVOKESTATIC, "com/google/common/base/CharMatcher.whitespace()Lcom/google/common/base/CharMatcher;"), op(ARETURN, "")),
                insns(m));
    }

    @Test
    void authlibAgentBecomesNull() {
        ClassNode n = node("t/G");
        MethodNode m = method(n, "f", "()Ljava/lang/Object;");
        m.visitFieldInsn(GETSTATIC, "com/mojang/authlib/Agent", "MINECRAFT", "Lcom/mojang/authlib/Agent;");
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(ACONST_NULL, ""), op(ARETURN, "")), insns(m));
    }

    @Test
    void urlClassLoaderCastBecomesHelper() {
        ClassNode n = node("t/H");
        MethodNode m = method(n, "f", "(Ljava/lang/Object;)Ljava/lang/Object;");
        m.visitVarInsn(ALOAD, 0);
        m.visitTypeInsn(CHECKCAST, "java/net/URLClassLoader");
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "JdkCompat.asURLClassLoader(Ljava/lang/Object;)Ljava/net/URLClassLoader;")));
        assertFalse(insns(m).stream().anyMatch(s -> s.startsWith(CHECKCAST + " ")));
    }

    @Test
    void launchClassLoaderCastOfTheShimBecomesCastHelper() {
        ClassNode n = node("t/I");
        MethodNode m = method(n, "f", "(Ljava/lang/Object;)Ljava/lang/Object;");
        String lcl = "legacyconnector/v1_7_10/net/minecraft/launchwrapper/LaunchClassLoader";
        m.visitVarInsn(ALOAD, 0);
        m.visitTypeInsn(CHECKCAST, lcl);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, lcl + ".mcc$cast(Ljava/lang/Object;)L" + lcl + ";")), insns(m).toString());
    }

    @Test
    void toArrayThenTypedCastPassesATypedArrayAndGrowsTheStack() {
        ClassNode n = node("t/J");
        MethodNode m = method(n, "f", "(Ljava/util/List;)[Ljava/lang/Integer;");
        m.maxStack = 1;
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEINTERFACE, "java/util/List", "toArray", "()[Ljava/lang/Object;", true);
        m.visitTypeInsn(CHECKCAST, "[Ljava/lang/Integer;");
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(ALOAD, ""), op(ICONST_0, ""), op(ANEWARRAY, "java/lang/Integer"),
                op(INVOKEINTERFACE, "java/util/List.toArray([Ljava/lang/Object;)[Ljava/lang/Object;"), op(CHECKCAST, "[Ljava/lang/Integer;"), op(ARETURN, "")),
                insns(m));
        assertEquals(2, m.maxStack);
    }

    @Test
    void toArrayCastToObjectArrayOrPrimitiveArrayIsUntouched() {
        ClassNode n = node("t/K");
        MethodNode m = method(n, "f", "(Ljava/util/List;)Ljava/lang/Object;");
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEINTERFACE, "java/util/List", "toArray", "()[Ljava/lang/Object;", true);
        m.visitTypeInsn(CHECKCAST, "[Ljava/lang/Object;");
        m.visitInsn(ARETURN);
        MethodNode m2 = method(n, "g", "(Ljava/util/List;)Ljava/lang/Object;");
        m2.visitVarInsn(ALOAD, 0);
        m2.visitMethodInsn(INVOKEINTERFACE, "java/util/List", "toArray", "()[Ljava/lang/Object;", true);
        m2.visitTypeInsn(CHECKCAST, "[I");
        m2.visitInsn(ARETURN);
        assertEquals(0, JavaCompatRedirects.apply(n));
    }

    @Test
    void streamToArrayThenTypedCastIsUntouched() {
        // Stream has no toArray(Object[]); its toArray() gave an Object[] on Java 8 too
        ClassNode n = node("t/S");
        MethodNode m = method(n, "f", "(Ljava/util/stream/Stream;)[Ljava/lang/String;");
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEINTERFACE, "java/util/stream/Stream", "toArray", "()[Ljava/lang/Object;", true);
        m.visitTypeInsn(CHECKCAST, "[Ljava/lang/String;");
        m.visitInsn(ARETURN);
        assertEquals(0, JavaCompatRedirects.apply(n));
    }

    @Test
    void removedUnsafeFieldOffsetGoesToTheCompatClass() {
        ClassNode n = node("t/U");
        MethodNode m = method(n, "f", "(Lsun/misc/Unsafe;Ljava/lang/reflect/Field;)I");
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEVIRTUAL, "sun/misc/Unsafe", "fieldOffset", "(Ljava/lang/reflect/Field;)I", false);
        m.visitInsn(IRETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "UnsafeCompat.fieldOffset(Lsun/misc/Unsafe;Ljava/lang/reflect/Field;)I")), insns(m).toString());
        // defineClass (Java 11) and defineAnonymousClass (Java 17) too: a mod's bundled Objenesis or cglib
        MethodNode d = method(n, "d", "(Lsun/misc/Unsafe;[B)V");
        d.visitVarInsn(ALOAD, 0);
        d.visitInsn(ACONST_NULL);
        d.visitVarInsn(ALOAD, 1);
        d.visitInsn(ICONST_0);
        d.visitInsn(ICONST_0);
        d.visitInsn(ACONST_NULL);
        d.visitInsn(ACONST_NULL);
        d.visitMethodInsn(INVOKEVIRTUAL, "sun/misc/Unsafe", "defineClass",
                "(Ljava/lang/String;[BIILjava/lang/ClassLoader;Ljava/security/ProtectionDomain;)Ljava/lang/Class;", false);
        d.visitInsn(POP);
        d.visitVarInsn(ALOAD, 0);
        d.visitInsn(ACONST_NULL);
        d.visitVarInsn(ALOAD, 1);
        d.visitInsn(ACONST_NULL);
        d.visitMethodInsn(INVOKEVIRTUAL, "sun/misc/Unsafe", "defineAnonymousClass", "(Ljava/lang/Class;[B[Ljava/lang/Object;)Ljava/lang/Class;", false);
        d.visitInsn(POP);
        d.visitInsn(RETURN);
        assertEquals(2, JavaCompatRedirects.apply(n));
        assertTrue(insns(d).contains(op(INVOKESTATIC, COMPAT + "UnsafeCompat.defineClass(Lsun/misc/Unsafe;Ljava/lang/String;[BIILjava/lang/ClassLoader;Ljava/security/ProtectionDomain;)Ljava/lang/Class;")), insns(d).toString());
        assertTrue(insns(d).contains(op(INVOKESTATIC, COMPAT + "UnsafeCompat.defineAnonymousClass(Lsun/misc/Unsafe;Ljava/lang/Class;[B[Ljava/lang/Object;)Ljava/lang/Class;")), insns(d).toString());
    }

    @Test
    void oldTexturesPayloadGetterNamesTheRecordComponent() {
        String payload = "com/mojang/authlib/yggdrasil/response/MinecraftTexturesPayload";
        ClassNode n = node("t/P");
        MethodNode m = method(n, "f", "(L" + payload + ";)Ljava/util/Map;");
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, payload, "getTextures", "()Ljava/util/Map;", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertTrue(insns(m).contains(op(INVOKEVIRTUAL, payload + ".textures()Ljava/util/Map;")), insns(m).toString());
    }

    @Test
    void toArrayOfANonJavaUtilClassIsUntouched() {
        ClassNode n = node("t/L");
        MethodNode m = method(n, "f", "(Lx/Mine;)Ljava/lang/Object;");
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, "x/Mine", "toArray", "()[Ljava/lang/Object;", false);
        m.visitTypeInsn(CHECKCAST, "[Ljava/lang/String;");
        m.visitInsn(ARETURN);
        assertEquals(0, JavaCompatRedirects.apply(n));
    }

    /** A profile without an id answers null to a mod, as the old authlib did. */
    @Test
    void theIdOfAProfileIsAskedOfTheLayer() {
        ClassNode n = node("t/M2");
        MethodNode m = method(n, "f", "(Lcom/mojang/authlib/GameProfile;)Ljava/util/UUID;");
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, "com/mojang/authlib/GameProfile", "getId", "()Ljava/util/UUID;", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(ALOAD, ""), op(INVOKESTATIC, COMPAT + "GameProfileCompat.getId(Lcom/mojang/authlib/GameProfile;)Ljava/util/UUID;"), op(ARETURN, "")), insns(m));
    }

    @Test
    void gameProfileConstructorArgumentsAreFixedInPlace() {
        ClassNode n = node("t/M");
        MethodNode m = method(n, "f", "(Ljava/util/UUID;Ljava/lang/String;)Ljava/lang/Object;");
        m.visitTypeInsn(NEW, "com/mojang/authlib/GameProfile");
        m.visitInsn(DUP);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKESPECIAL, "com/mojang/authlib/GameProfile", "<init>", "(Ljava/util/UUID;Ljava/lang/String;)V", false);
        m.visitInsn(ARETURN);
        int before = m.maxStack;
        assertEquals(1, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(NEW, "com/mojang/authlib/GameProfile"), op(DUP, ""), op(ALOAD, ""), op(ALOAD, ""), op(DUP2, ""),
                op(INVOKESTATIC, COMPAT + "GameProfileCompat.id(Ljava/util/UUID;Ljava/lang/String;)Ljava/util/UUID;"), op(DUP_X2, ""), op(POP, ""), op(SWAP, ""),
                op(POP, ""), op(INVOKESTATIC, COMPAT + "GameProfileCompat.name(Ljava/lang/String;)Ljava/lang/String;"),
                op(INVOKESPECIAL, "com/mojang/authlib/GameProfile.<init>(Ljava/util/UUID;Ljava/lang/String;)V"), op(ARETURN, "")), insns(m));
        assertEquals(before + 2, m.maxStack);
    }

    @Test
    void asm5RemappingMethodAdapterSuperCallDropsLeadingArguments() {
        ClassNode n = node("t/N");
        n.superName = "org/objectweb/asm/commons/MethodRemapper";
        MethodNode m = new MethodNode(ACC_PUBLIC, "<init>", "(ILjava/lang/String;Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V", null, null);
        m.maxStack = 5;
        m.maxLocals = 5;
        n.methods.add(m);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ILOAD, 1);
        m.visitVarInsn(ALOAD, 2);
        m.visitVarInsn(ALOAD, 3);
        m.visitVarInsn(ALOAD, 4);
        m.visitMethodInsn(INVOKESPECIAL, "org/objectweb/asm/commons/MethodRemapper", "<init>",
                "(ILjava/lang/String;Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V", false);
        m.visitInsn(RETURN);
        assertEquals(1, JavaCompatRedirects.apply(n));
        MethodInsnNode call = null;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) if (i instanceof MethodInsnNode c) call = c;
        assertNotNull(call);
        assertEquals("(Lorg/objectweb/asm/MethodVisitor;Lorg/objectweb/asm/commons/Remapper;)V", call.desc);
        assertEquals(7, m.maxLocals, "two temporaries past the old locals");
    }

    @Test
    void filterImplementationsGetLifeCycleMethodsOnce() {
        ClassNode n = node("t/Filter");
        n.interfaces.add("org/apache/logging/log4j/core/Filter");
        assertEquals(6, JavaCompatRedirects.apply(n));
        assertTrue(n.methods.stream().anyMatch(x -> x.name.equals("getState")));
        assertTrue(n.methods.stream().anyMatch(x -> x.name.equals("isStarted")));
        int methods = n.methods.size();
        assertEquals(0, JavaCompatRedirects.apply(n), "a class that already has stop() is not extended again");
        assertEquals(methods, n.methods.size());
    }

    /** A beta9 filter with only the varargs {@code filter}: log4j 2.6+ calls the fixed-arity overloads, which now pack their parameters. */
    @Test
    void beta9FilterAnswersFixedArityOverloads() throws Exception {
        String result = "org/apache/logging/log4j/core/Filter$Result";
        String head = "(Lorg/apache/logging/log4j/core/Logger;Lorg/apache/logging/log4j/Level;Lorg/apache/logging/log4j/Marker;Ljava/lang/String;";
        ClassNode n = node("t/Beta9Filter");
        n.interfaces.add("org/apache/logging/log4j/core/Filter");
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.maxStack = 1;
        init.maxLocals = 1;
        n.methods.add(init);
        // filter(..., String msg, Object... params): DENY when it sees three parameters with the last one "x", NEUTRAL otherwise
        MethodNode varargs = new MethodNode(ACC_PUBLIC | ACC_VARARGS, "filter", head + "[Ljava/lang/Object;)L" + result + ";", null, null);
        org.objectweb.asm.Label neutral = new org.objectweb.asm.Label();
        varargs.visitVarInsn(ALOAD, 5);
        varargs.visitInsn(ARRAYLENGTH);
        varargs.visitInsn(ICONST_3);
        varargs.visitJumpInsn(IF_ICMPNE, neutral);
        varargs.visitLdcInsn("x");
        varargs.visitVarInsn(ALOAD, 5);
        varargs.visitInsn(ICONST_2);
        varargs.visitInsn(AALOAD);
        varargs.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "equals", "(Ljava/lang/Object;)Z", false);
        varargs.visitJumpInsn(IFEQ, neutral);
        varargs.visitFieldInsn(GETSTATIC, result, "DENY", "L" + result + ";");
        varargs.visitInsn(ARETURN);
        varargs.visitLabel(neutral);
        varargs.visitFieldInsn(GETSTATIC, result, "NEUTRAL", "L" + result + ";");
        varargs.visitInsn(ARETURN);
        n.methods.add(varargs);
        // the fixed-arity overloads (10) and the life cycle (6)
        assertEquals(16, JavaCompatRedirects.apply(n));
        assertEquals(0, JavaCompatRedirects.apply(n), "nothing is added twice");

        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES);
        n.accept(w);
        byte[] bytes = w.toByteArray();
        Class<?> c = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass("t.Beta9Filter", bytes, 0, bytes.length);
            }
        }.define();
        var filter = (org.apache.logging.log4j.core.Filter) c.getConstructor().newInstance();
        var level = org.apache.logging.log4j.Level.INFO;
        assertEquals(org.apache.logging.log4j.core.Filter.Result.DENY, filter.filter(null, level, null, "m", "a", "b", "x"));
        assertEquals(org.apache.logging.log4j.core.Filter.Result.NEUTRAL, filter.filter(null, level, null, "m", "a", "b", "c"));
        assertEquals(org.apache.logging.log4j.core.Filter.Result.NEUTRAL, filter.filter(null, level, null, "m", "a"));
        assertEquals(org.apache.logging.log4j.core.Filter.Result.NEUTRAL,
                filter.filter(null, level, null, "m", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10"));
    }

    @Test
    void filterWithoutVarargsMethodGetsNoOverloads() {
        ClassNode n = node("t/ModernFilter");
        n.interfaces.add("org/apache/logging/log4j/core/Filter");
        assertEquals(0, JavaCompatRedirects.addFilterArities(n));
    }

    @Test
    void filterInterfaceItselfIsNotExtended() {
        ClassNode n = node("t/FilterIface");
        n.access |= ACC_INTERFACE | ACC_ABSTRACT;
        n.interfaces.add("org/apache/logging/log4j/core/Filter");
        assertEquals(0, JavaCompatRedirects.apply(n));
    }

    @Test
    void objectInputStreamsAreBuiltByTheGuardedFactory() {
        ClassNode n = node("t/Reader");
        MethodNode m = method(n, "f", "(Ljava/io/InputStream;)Ljava/io/ObjectInputStream;");
        m.visitTypeInsn(NEW, "java/io/ObjectInputStream");
        m.visitInsn(DUP);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, "java/io/ObjectInputStream", "<init>", "(Ljava/io/InputStream;)V", false);
        m.visitInsn(ARETURN);
        assertEquals(1, JavaCompatRedirects.guardDeserialization(n));
        assertEquals(List.of(op(ALOAD, ""), op(INVOKESTATIC, COMPAT + "LegacyDeserialization.objectInputStream(Ljava/io/InputStream;)Ljava/io/ObjectInputStream;"),
                op(ARETURN, "")), insns(m));
    }

    @Test
    void aModsOwnStreamSubclassIsGuardedAfterItsSuperCall() {
        ClassNode n = node("t/OwnStream");
        n.superName = "java/io/ObjectInputStream";
        MethodNode init = new MethodNode(ACC_PUBLIC, "<init>", "(Ljava/io/InputStream;)V", null, null);
        n.methods.add(init);
        init.visitVarInsn(ALOAD, 0);
        init.visitVarInsn(ALOAD, 1);
        init.visitMethodInsn(INVOKESPECIAL, "java/io/ObjectInputStream", "<init>", "(Ljava/io/InputStream;)V", false);
        init.visitInsn(RETURN);
        assertEquals(1, JavaCompatRedirects.guardDeserialization(n));
        assertEquals(List.of(op(ALOAD, ""), op(ALOAD, ""), op(INVOKESPECIAL, "java/io/ObjectInputStream.<init>(Ljava/io/InputStream;)V"),
                op(ALOAD, ""), op(INVOKESTATIC, COMPAT + "LegacyDeserialization.guard(Ljava/io/ObjectInputStream;)V"), op(RETURN, "")), insns(init));
    }

    @Test
    void commonsLangDeserializeAndModFiltersGoThroughTheGuard() {
        ClassNode n = node("t/Lang");
        MethodNode m = method(n, "f", "([BLjava/io/ObjectInputStream;Ljava/io/ObjectInputFilter;)Ljava/lang/Object;");
        m.visitVarInsn(ALOAD, 1);
        m.visitVarInsn(ALOAD, 2);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/io/ObjectInputStream", "setObjectInputFilter", "(Ljava/io/ObjectInputFilter;)V", false);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, "org/apache/commons/lang3/SerializationUtils", "deserialize", "([B)Ljava/lang/Object;", false);
        m.visitInsn(ARETURN);
        assertEquals(2, JavaCompatRedirects.guardDeserialization(n));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "LegacyDeserialization.setObjectInputFilter(Ljava/io/ObjectInputStream;Ljava/io/ObjectInputFilter;)V")));
        assertTrue(insns(m).contains(op(INVOKESTATIC, COMPAT + "LegacyDeserialization.deserialize([B)Ljava/lang/Object;")));
    }

    @Test
    void castsToTheForgeDelegateTypeConvertHolders() {
        ClassNode n = node("t/Brewing");
        MethodNode m = method(n, "f", "(Ljava/lang/Object;)Ljava/lang/Object;");
        m.visitVarInsn(ALOAD, 0);
        m.visitTypeInsn(CHECKCAST, DelegateCasts1182.DELEGATE);
        m.visitInsn(ARETURN);
        assertEquals(1, DelegateCasts1182.apply(n));
        assertEquals(List.of(op(ALOAD, ""), op(INVOKESTATIC, "org/kylebeep/legacyconnector/v1_18_2/migrate/RegistryNames1182.asDelegate(Ljava/lang/Object;)L"
                + DelegateCasts1182.DELEGATE + ";"), op(ARETURN, "")), insns(m));
    }

    @Test
    void unrelatedClassIsLeftAlone() {
        ClassNode n = node("t/Plain");
        MethodNode m = method(n, "f", "()V");
        m.visitInsn(RETURN);
        assertEquals(0, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(RETURN, "")), insns(m));
    }

    private static String redirectedCall(int opcode, String owner, String name, String desc) {
        ClassNode n = node("t/Lib");
        MethodNode m = method(n, "f", "()V");
        m.visitMethodInsn(opcode, owner, name, desc, opcode == INVOKEINTERFACE);
        assertEquals(1, JavaCompatRedirects.apply(n), owner + "." + name);
        return insns(m).get(0);
    }

    @Test
    void removedLibraryMethodsReachTheirReplacements() {
        assertEquals(op(INVOKESTATIC, "org/lwjgl/system/MemoryUtil.memFree(Ljava/nio/Buffer;)V"),
                redirectedCall(INVOKESTATIC, "org/lwjgl/system/MemoryUtil", "memFree", "(Ljava/nio/ByteBuffer;)V"));
        assertEquals(op(INVOKEVIRTUAL, "com/google/common/net/HostAndPort.getHost()Ljava/lang/String;"),
                redirectedCall(INVOKEVIRTUAL, "com/google/common/net/HostAndPort", "getHostText", "()Ljava/lang/String;"));
        assertEquals(op(INVOKESTATIC, COMPAT + "GuavaCompat.closeQuietly(Ljava/io/Closeable;)V"),
                redirectedCall(INVOKESTATIC, "com/google/common/io/Closeables", "closeQuietly", "(Ljava/io/Closeable;)V"));
        String w = "Lcom/sun/jna/platform/win32/";
        assertEquals(op(INVOKESTATIC, COMPAT + "JnaCompat.CallNextHookEx(" + w + "User32;" + w + "WinUser$HHOOK;I" + w + "WinDef$WPARAM;Lcom/sun/jna/Pointer;)"
                        + w + "WinDef$LRESULT;"),
                redirectedCall(INVOKEINTERFACE, "com/sun/jna/platform/win32/User32", "CallNextHookEx",
                        "(" + w + "WinUser$HHOOK;I" + w + "WinDef$WPARAM;Lcom/sun/jna/Pointer;)" + w + "WinDef$LRESULT;"));
    }

    @Test
    void oldMixinPlatformCallsGoToTheRegistrationHelper() {
        String helper = "org/kylebeep/legacyconnector/mixinplugin/LegacyMixinRegistration.";
        String platform = "org/spongepowered/asm/launch/platform/";
        assertEquals(op(INVOKESTATIC, helper + "getProperty(Ljava/lang/String;)Ljava/lang/Object;"),
                redirectedCall(INVOKESTATIC, "org/spongepowered/asm/launch/GlobalProperties", "get", "(Ljava/lang/String;)Ljava/lang/Object;"));
        assertEquals(op(INVOKESTATIC, helper + "addContainer(L" + platform + "MixinPlatformManager;Ljava/net/URI;)L" + platform + "MixinContainer;"),
                redirectedCall(INVOKEVIRTUAL, platform + "MixinPlatformManager", "addContainer", "(Ljava/net/URI;)L" + platform + "MixinContainer;"));
    }

    @Test
    void gsonLinkedTreeMapIsBuiltByAFactoryAndPointerSizeMoves() {
        ClassNode n = node("t/Gson");
        MethodNode m = method(n, "f", "(Ljava/util/Comparator;)Ljava/lang/Object;");
        m.visitFieldInsn(GETSTATIC, "com/sun/jna/Pointer", "SIZE", "I");
        m.visitInsn(POP);
        m.visitTypeInsn(NEW, "com/google/gson/internal/LinkedTreeMap");
        m.visitInsn(DUP);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, "com/google/gson/internal/LinkedTreeMap", "<init>", "(Ljava/util/Comparator;)V", false);
        m.visitInsn(ARETURN);
        assertEquals(2, JavaCompatRedirects.apply(n));
        assertEquals(List.of(op(GETSTATIC, "com/sun/jna/Native.POINTER_SIZE"), op(POP, ""), op(ALOAD, ""),
                op(INVOKESTATIC, COMPAT + "LibraryCompat.linkedTreeMap(Ljava/util/Comparator;)Lcom/google/gson/internal/LinkedTreeMap;"), op(ARETURN, "")), insns(m));
    }

    @Test
    void deletingAFolderAsksWhetherItIsADimensions() {
        ClassNode n = node("mod/Files");
        MethodNode m = method(n, "wipe", "(Ljava/io/File;)V");
        for (String name : List.of("cleanDirectory", "deleteDirectory", "forceDelete")) {
            m.instructions.add(new MethodInsnNode(INVOKESTATIC, "org/apache/commons/io/FileUtils", name, "(Ljava/io/File;)V", false));
        }
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "org/apache/commons/io/FileUtils", "deleteQuietly", "(Ljava/io/File;)Z", false));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, "org/apache/commons/io/FileUtils", "readFileToString", "(Ljava/io/File;)Ljava/lang/String;", false));
        assertEquals(4, JavaCompatRedirects.apply(n));
        String folders = "184 org/kylebeep/legacyconnector/core/DimensionFolders.";
        assertEquals(List.of(folders + "cleanDirectory(Ljava/io/File;)V", folders + "deleteDirectory(Ljava/io/File;)V", folders + "forceDelete(Ljava/io/File;)V",
                folders + "deleteQuietly(Ljava/io/File;)Z", "184 org/apache/commons/io/FileUtils.readFileToString(Ljava/io/File;)Ljava/lang/String;"), insns(m));
    }
}
