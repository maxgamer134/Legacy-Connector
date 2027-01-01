package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/** An installed mod replaces a whole game method (Sodium: LevelRenderer.setupRender): Mixin refuses a mixin class that hooks inside it, so that hook goes alone. */
class NativeOverwrites1201Test implements Opcodes {
    private static final String GAME = "net/minecraft/client/renderer/LevelRenderer";
    private static final String SETUP = "(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;ZZ)V";
    private static final String SP = "Lorg/spongepowered/asm/mixin/";

    @TempDir
    Path dir;

    /** The library sits in a jar inside the mod's jar; one of its mixins is in no config and replaces nothing. */
    @BeforeEach
    void library() throws IOException {
        ByteArrayOutputStream inner = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(inner)) {
            put(z, "lib/mixin/core/RendererMixin.class", overwriting("lib/mixin/core/RendererMixin", "setupRender", SETUP));
            put(z, "lib/mixin/core/UnusedMixin.class", overwriting("lib/mixin/core/UnusedMixin", "allChanged", "()V"));
            put(z, "lib.mixins.json", "{\"package\": \"lib.mixin\", \"client\": [\"core.RendererMixin\"]}".getBytes());
        }
        Path jar = dir.resolve("library.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) {
            put(z, "META-INF/jarjar/inner.jar", inner.toByteArray());
        }
        NativeClasses1201.setJars(List.of(jar));
    }

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    private static void put(ZipOutputStream z, String name, byte[] bytes) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(bytes);
        z.closeEntry();
    }

    private static ClassNode mixin(String name, int priority) {
        ClassNode c = new ClassNode();
        c.visit(V17, ACC_PUBLIC | ACC_ABSTRACT, name, null, "java/lang/Object", null);
        AnnotationNode a = new AnnotationNode(SP + "Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(GAME)))));
        if (priority != 1000) a.values.addAll(List.of("priority", priority));
        c.invisibleAnnotations = new ArrayList<>(List.of(a));
        return c;
    }

    private static MethodNode method(ClassNode c, String name, String desc, AnnotationNode a) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new InsnNode(RETURN));
        m.maxLocals = 6;
        m.visibleAnnotations = new ArrayList<>(List.of(a));
        c.methods.add(m);
        return m;
    }

    private static byte[] overwriting(String name, String method, String desc) {
        ClassNode c = mixin(name, 1000);
        method(c, method, desc, new AnnotationNode(SP + "Overwrite;"));
        ClassWriter w = new ClassWriter(0);
        c.accept(w);
        return w.toByteArray();
    }

    private static MethodNode hook(ClassNode c, String name, String point, String... selectors) {
        AnnotationNode at = new AnnotationNode(SP + "injection/At;");
        at.values = new ArrayList<>(List.of("value", point));
        AnnotationNode a = new AnnotationNode(SP + "injection/Inject;");
        a.values = new ArrayList<>(List.of("method", new ArrayList<>(List.of(selectors)), "at", new ArrayList<>(List.of(at))));
        return method(c, name, "(" + SP + "injection/callback/CallbackInfo;)V", a);
    }

    @Test
    void onlyTheHookInsideTheReplacedMethodGoes() {
        ClassNode c = mixin("mod/ViewMixin", 1000);
        MethodNode inside = hook(c, "inside", "INVOKE", "setupRender" + SETUP);
        MethodNode start = hook(c, "start", "HEAD", "setupRender");
        MethodNode end = hook(c, "end", "TAIL", "setupRender");
        MethodNode other = hook(c, "other", "INVOKE", "allChanged");
        MethodNode both = hook(c, "both", "INVOKE", "L" + GAME + ";setupRender" + SETUP, "allChanged");
        assertEquals(List.of(GAME + ".setupRender" + SETUP + "\tInject;", GAME + ".setupRender" + SETUP + "\tInject;"), NativeOverwrites1201.drop(c, List.of(GAME)));
        assertTrue(inside.visibleAnnotations.isEmpty());
        for (MethodNode m : List.of(start, end, other, both)) assertEquals(1, m.visibleAnnotations.size(), m.name);
        assertEquals(List.of("allChanged"), both.visibleAnnotations.get(0).values.get(1));
    }

    @Test
    void aHigherPriorityMayHookIt() {
        ClassNode c = mixin("mod/ViewMixin", 1100);
        hook(c, "inside", "INVOKE", "setupRender");
        assertEquals(List.of(), NativeOverwrites1201.drop(c, List.of(GAME)));
    }

    /** Embeddium's config lists no mixin: its plugin finds the classes of the package itself. */
    @Test
    void aPluginMayFindTheMixinsItself() throws IOException {
        byte[] open = "{\"package\": \"lib.mixin\", \"plugin\": \"lib.mixin.Plugin\", \"client\": []}".getBytes();
        ByteArrayOutputStream inner = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(inner)) {
            put(z, "lib/mixin/core/InnerMixin.class", overwriting("lib/mixin/core/InnerMixin", "allChanged", "()V"));
            put(z, "lib.mixins.json", open);
        }
        Path jar = dir.resolve("plugin.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) {
            put(z, "lib.mixins.json", open);
            put(z, "lib/mixin/core/RendererMixin.class", overwriting("lib/mixin/core/RendererMixin", "setupRender", SETUP));
            put(z, "lib/other/OtherMixin.class", overwriting("lib/other/OtherMixin", "graphicsChanged", "()V"));
            put(z, "META-INF/jarjar/inner.jar", inner.toByteArray());
        }
        NativeClasses1201.setJars(List.of(jar));
        assertEquals("{allChanged()V=1000, setupRender" + SETUP + "=1000}", NativeClasses1201.answer("native-overwrites", GAME));
    }

    /** A list that is empty and no plugin to fill it: nothing of the package is applied. */
    @Test
    void anEmptyListAloneAppliesNothing() throws IOException {
        Path jar = dir.resolve("empty.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(jar))) {
            put(z, "lib.mixins.json", "{\"package\": \"lib.mixin\", \"client\": []}".getBytes());
            put(z, "lib/mixin/core/RendererMixin.class", overwriting("lib/mixin/core/RendererMixin", "setupRender", SETUP));
        }
        NativeClasses1201.setJars(List.of(jar));
        assertEquals("{}", NativeClasses1201.answer("native-overwrites", GAME));
    }

    @Test
    void theAnswerIsAQuestionOfTheTranslation() {
        assertEquals("{setupRender" + SETUP + "=1000}", NativeClasses1201.answer("native-overwrites", GAME));
        assertEquals("{}", NativeClasses1201.answer("native-overwrites", "net/minecraft/client/Minecraft"));
    }
}
