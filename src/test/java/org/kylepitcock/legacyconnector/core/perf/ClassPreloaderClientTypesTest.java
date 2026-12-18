package org.kylepitcock.legacyconnector.core.perf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** On a dedicated server the preload leaves out classes whose super classes or interfaces reach a client type. */
class ClassPreloaderClientTypesTest {
    @Test
    void followsSuperClassesAndInterfacesOfListedClasses() {
        Map<String, String[]> headers = Map.of(
                "mod/block/TankRenderer", new String[] {"java/lang/Object", "net/minecraft/client/renderer/blockentity/BlockEntityRenderer"},
                "mod/block/FancyTankRenderer", new String[] {"mod/block/TankRenderer"},
                "mod/foundation/gui/BaseScreen", new String[] {"net/minecraft/client/gui/screens/Screen"},
                "mod/foundation/gui/ConfigScreen", new String[] {"mod/foundation/gui/BaseScreen"},
                "mod/block/TankBlock", new String[] {"net/minecraft/world/level/block/Block", "mod/api/Tank"},
                "mod/api/Tank", new String[] {"java/lang/Object"},
                "mod/cycle/A", new String[] {"mod/cycle/B"},
                "mod/cycle/B", new String[] {"mod/cycle/A"});
        var client = new ClassPreloader.ClientTypes(headers);
        assertTrue(client.reaches("mod/block/TankRenderer"), "implements a client interface");
        assertTrue(client.reaches("mod/block/FancyTankRenderer"), "through a listed super class");
        assertTrue(client.reaches("mod/foundation/gui/ConfigScreen"), "a screen outside a client package");
        assertFalse(client.reaches("mod/block/TankBlock"));
        assertFalse(client.reaches("mod/cycle/A"), "a cycle ends");
        assertFalse(client.reaches("mod/unknown/Thing"), "a class without a header is judged by its name");
    }

    @Test
    void readsTheHeaderFromBytes() {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "mod/X", null, "mod/Base", new String[] {"mod/I", "mod/J"});
        w.visitEnd();
        assertArrayEquals(new String[] {"mod/Base", "mod/I", "mod/J"}, ClassPreloader.header(w.toByteArray()));
    }

    /** A nested class marked @OnlyIn(Dist.CLIENT) (a mod's {@code Foo$Client}) is refused on a server whatever its parents. */
    @Test
    void aClassMarkedClientOnlyIsAClientType() {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "mod/Recipes$Client", null, "java/lang/Object", null);
        var a = w.visitAnnotation("Lnet/neoforged/api/distmarker/OnlyIn;", true);
        a.visitEnum("value", "Lnet/neoforged/api/distmarker/Dist;", "CLIENT");
        a.visitEnd();
        w.visitEnd();
        String[] header = ClassPreloader.header(w.toByteArray());
        assertArrayEquals(new String[] {"java/lang/Object", ClassPreloader.CLIENT_ONLY}, header);
        assertTrue(new ClassPreloader.ClientTypes(Map.of("mod/Recipes$Client", header)).reaches("mod/Recipes$Client"));
    }
}
