package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.InputStream;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** A library the game is started with lies in the JVM's first module layer, where the game's module loader does not look: the link check finds it there. */
class BootLibrariesTest {
    /** The game's loader answers for its own layers and the JDK only. */
    private static final ClassLoader GAME = ClassLoader.getPlatformClassLoader();

    private static ModuleLayer layerWithAsm() throws Exception {
        ModuleFinder jars = ModuleFinder.of(jar(ClassReader.class), jar(ClassNode.class));
        ModuleLayer boot = ModuleLayer.boot();
        Configuration c = boot.configuration().resolve(jars, ModuleFinder.of(), Set.of("org.objectweb.asm.tree"));
        return ModuleLayer.defineModulesWithOneLoader(c, List.of(boot), GAME).layer();
    }

    private static Path jar(Class<?> c) throws Exception {
        return Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    @Test
    void asmIsFoundInTheLayerTheGameIsStartedWith() throws Exception {
        assertNull(GAME.getResourceAsStream("org/objectweb/asm/tree/ClassNode.class"), "the loader alone does not have it");
        ModuleLayer layer = layerWithAsm();
        for (String name : List.of("org/objectweb/asm/tree/ClassNode", "org/objectweb/asm/ClassReader")) {
            try (InputStream in = Hierarchy.libraryClass(GAME, layer, name)) {
                assertNotNull(in, name);
                assertEquals(name, new ClassReader(in).getClassName());
            }
        }
    }

    @Test
    void whatNoModuleHasStaysMissing() throws Exception {
        ModuleLayer layer = layerWithAsm();
        assertNull(Hierarchy.libraryClass(GAME, layer, "org/objectweb/asm/tree/NotThere"));
        assertNull(Hierarchy.libraryClass(GAME, layer, "some/mod/Thing"));
        assertNull(Hierarchy.libraryClass(GAME, layer, "NoPackage"));
    }

    @Test
    void theLoadersOwnAnswerComesFirst() throws Exception {
        try (InputStream in = Hierarchy.libraryClass(GAME, layerWithAsm(), "java/util/List")) {
            assertEquals("java/util/List", new ClassReader(in).getClassName());
        }
    }
}
