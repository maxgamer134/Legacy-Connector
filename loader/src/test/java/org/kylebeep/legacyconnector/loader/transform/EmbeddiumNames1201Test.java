package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Beside Embeddium the old Sodium classes a 1.20.1 mod names are Embeddium's; beside Sodium, or neither, the rows stay as they are. */
class EmbeddiumNames1201Test {
    private static final String OLD = "me/jellysquid/mods/sodium/client/", IMPL = "org/embeddedt/embeddium/impl/", API = "org/embeddedt/embeddium/api/";

    @AfterEach
    void reset() {
        Mc1201Tables.setInstalled(Set.of());
    }

    @Test
    void theOldNamesLeadToEmbeddium() {
        Mc1201Tables.setInstalled(Set.of("embeddium"));
        assertEquals(IMPL + "render/chunk/RenderSection", Mc1201Tables.classOf(OLD + "render/chunk/RenderSection"));
        assertEquals(IMPL + "render/EmbeddiumWorldRenderer", Mc1201Tables.classOf(OLD + "render/SodiumWorldRenderer"));
        assertEquals(API + "render/chunk/BlockRenderContext", Mc1201Tables.classOf(OLD + "render/chunk/compile/pipeline/BlockRenderContext"));
        assertEquals(IMPL + "render/chunk/lists/VisibleChunkCollector", Mc1201Tables.classOf(OLD + "render/chunk/lists/VisibleChunkCollector"), "its own old collector, no stand-in");
        assertEquals(IMPL + "render/chunk/ChunkUpdateType", Mc1201Tables.classOf(OLD + "render/chunk/ChunkUpdateType"));
    }

    /** Every name was read from the two jars (0.3.31 for 1.20.1, 1.0.15 for 1.21.1). */
    @Test
    void theSettingsClassesLeadToEmbeddiumsOwn() {
        Mc1201Tables.setInstalled(Set.of("embeddium"));
        assertEquals(IMPL + "Embeddium", Mc1201Tables.classOf(OLD + "SodiumClientMod"));
        assertEquals(IMPL + "gui/EmbeddiumOptions", Mc1201Tables.classOf(OLD + "gui/SodiumGameOptions"));
        assertEquals(IMPL + "gui/EmbeddiumOptions$QualitySettings", Mc1201Tables.classOf(OLD + "gui/SodiumGameOptions$QualitySettings"));
        assertEquals(IMPL + "gui/EmbeddiumGameOptionPages", Mc1201Tables.classOf(OLD + "gui/SodiumGameOptionPages"));
        assertEquals(IMPL + "gui/EmbeddiumVideoOptionsScreen", Mc1201Tables.classOf(OLD + "gui/SodiumOptionsGUI"));
        assertEquals(IMPL + "gui/options/storage/EmbeddiumOptionsStorage", Mc1201Tables.classOf(OLD + "gui/options/storage/SodiumOptionsStorage"));
        assertEquals(API + "options/structure/OptionStorage", Mc1201Tables.classOf(OLD + "gui/options/storage/OptionStorage"));
        assertEquals(API + "options/structure/OptionImpl$Builder", Mc1201Tables.classOf(OLD + "gui/options/OptionImpl$Builder"));
        assertEquals(API + "options/structure/OptionBinding", Mc1201Tables.classOf(OLD + "gui/options/binding/OptionBinding"));
        assertEquals(API + "options/control/ControlValueFormatter", Mc1201Tables.classOf(OLD + "gui/options/control/ControlValueFormatter"));
        assertEquals(IMPL + "gui/console/message/MessageLevel", Mc1201Tables.classOf(OLD + "gui/console/message/MessageLevel"));
        assertEquals(API + "options/structure/OptionPage", Mc1201Tables.forSource("1.19.2").classes.get(OLD + "gui/options/OptionPage"), "an older version's jar too");
    }

    @Test
    void theSettingsRowsAreOnlyThereBesideEmbeddium() {
        Mc1201Tables.setInstalled(Set.of("sodium"));
        assertEquals("net/caffeinemc/mods/sodium/client/SodiumClientMod", Mc1201Tables.classOf(OLD + "SodiumClientMod"));
        assertEquals(null, Mc1201Tables.classOf(OLD + "gui/options/OptionPage"));
    }

    @Test
    void anOlderVersionsStandInStays() {
        String renderer = OLD + "render/SodiumWorldRenderer", standIn = Mc1201Tables.forSource("1.19.2").classes.get(renderer);
        Mc1201Tables.setInstalled(Set.of("embeddium"));
        assertEquals(standIn, Mc1201Tables.forSource("1.19.2").classes.get(renderer));
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/SodiumWorldRenderer02", standIn);
    }

    @Test
    void noRowLeadsToSodiumBesideEmbeddium() {
        Mc1201Tables.setInstalled(Set.of("embeddium"));
        for (var row : Mc1201Tables.get().classes.entrySet()) {
            if (row.getKey().startsWith(OLD)) assertFalse(row.getValue().startsWith("net/caffeinemc/"), row.toString());
        }
    }

    @Test
    void withoutItNothingChangesAndTheTranslationsAreKeptApart() {
        String without = Mc1201Tables.fallbackRootsKey();
        assertEquals("[]", without);
        assertEquals("net/caffeinemc/mods/sodium/client/render/chunk/RenderSection", Mc1201Tables.classOf(OLD + "render/chunk/RenderSection"));
        Mc1201Tables.setInstalled(Set.of("sodium"));
        assertEquals("net/caffeinemc/mods/sodium/client/render/chunk/RenderSection", Mc1201Tables.classOf(OLD + "render/chunk/RenderSection"));
        assertEquals(without, Mc1201Tables.fallbackRootsKey());
        Mc1201Tables.setInstalled(Set.of("embeddium"));
        assertNotEquals(without, Mc1201Tables.fallbackRootsKey());
    }

    /** The calls of the method after the migration, as {@code owner.name desc}. */
    private static java.util.List<String> migrated(String argument, AbstractInsnNode... body) {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "test/Options";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "use", "(L" + argument + ";)V", null, null);
        for (AbstractInsnNode in : body) m.instructions.add(in);
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 3;
        m.maxLocals = 1;
        n.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(n);
        Mc1201Migration.apply(n, h);
        return calls(m);
    }

    /** The old screen made its pages itself; Embeddium's takes them. */
    @Test
    void theSettingsScreenGetsItsPages() {
        String screen = IMPL + "gui/EmbeddiumVideoOptionsScreen", parent = "net/minecraft/client/gui/screens/Screen";
        assertEquals(java.util.List.of(
                "org/kylebeep/legacyconnector/v1_20_1/migrate/EmbeddiumCompat.pages(L" + parent + ";)Ljava/util/List;",
                screen + ".<init>(L" + parent + ";Ljava/util/List;)V"),
                migrated(parent, new TypeInsnNode(Opcodes.NEW, screen), new InsnNode(Opcodes.DUP), new VarInsnNode(Opcodes.ALOAD, 0),
                        new MethodInsnNode(Opcodes.INVOKESPECIAL, screen, "<init>", "(L" + parent + ";)V", false), new InsnNode(Opcodes.POP)));
    }

    /** {@code writeChanges()} was {@code writeToDisk(this)}, which is all that is left. */
    @Test
    void theOptionsAreWrittenByTheStaticMethod() {
        String options = IMPL + "gui/EmbeddiumOptions";
        assertEquals(java.util.List.of(options + ".writeToDisk(L" + options + ";)V"),
                migrated(options, new VarInsnNode(Opcodes.ALOAD, 0), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, options, "writeChanges", "()V", false)));
    }

    private static final String CONTROL = API + "options/control/Control", OPTION = API + "options/structure/Option", IDENTIFIER = "()L" + API + "options/OptionIdentifier;",
            ELEMENT = "(L" + API + "math/Dim2i;)L" + API + "options/";

    /** Embeddium's jar with the two interfaces as 1.0.15 declares them (only what the rows are about). */
    private static java.nio.file.Path embeddium(java.nio.file.Path dir) throws java.io.IOException {
        java.nio.file.Path jar = dir.resolve("embeddium.jar");
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            for (String[] type : new String[][] {{CONTROL, "createElement", ELEMENT + "structure/OptionControlElement;"}, {OPTION, "getId", IDENTIFIER}}) {
                var cw = new org.objectweb.asm.ClassWriter(0);
                cw.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, type[0], null, "java/lang/Object", null);
                cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, type[1], type[2], null, null).visitEnd();
                cw.visitEnd();
                out.putNextEntry(new java.util.zip.ZipEntry(type[0] + ".class"));
                out.write(cw.toByteArray());
                out.closeEntry();
            }
        }
        return jar;
    }

    /** A mod's class with one method that gives null, after the migration beside Embeddium. */
    private static ClassNode modsOwn(java.nio.file.Path dir, String type, String method, String desc) throws java.io.IOException {
        ClassNode n = new ClassNode();
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        n.name = "test/Button";
        n.superName = "java/lang/Object";
        n.interfaces.add(type);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, method, desc, null, null);
        m.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 1;
        m.maxLocals = 2;
        n.methods.add(m);
        NativeClasses1201.setJars(java.util.List.of(embeddium(dir)));
        try {
            Mc1201Migration.apply(n, new Mc1201Hierarchy().add(n));
        } finally {
            NativeClasses1201.setJars(java.util.List.of());
        }
        return n;
    }

    /** {@code createElement} is declared with the interface now that the old element class implements. */
    @Test
    void aModsOwnControlMakesItsElement(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        String old = ELEMENT + "control/ControlElement;";
        MethodNode bridge = declared(modsOwn(dir, CONTROL, "createElement", old), "createElement", ELEMENT + "structure/OptionControlElement;");
        assertNotNull(bridge, "the control's method in its new form");
        assertEquals(java.util.List.of("test/Button.createElement" + old), calls(bridge));
    }

    /** {@code getId} has lost the body it had; an option that has its own keeps it. */
    @Test
    void aModsOwnOptionHasAnId(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        MethodNode id = declared(modsOwn(dir, OPTION, "getName", "()Lnet/minecraft/network/chat/Component;"), "getId", IDENTIFIER);
        assertNotNull(id, "the option's id");
        assertEquals("org/kylebeep/legacyconnector/v1_20_1/migrate/EmbeddiumCompat.noId(Ljava/lang/Object;)Ljava/lang/Object;", calls(id).get(0));
        ClassNode own = modsOwn(dir, OPTION, "getId", IDENTIFIER);
        assertEquals(java.util.List.of(), calls(declared(own, "getId", IDENTIFIER)));
        assertEquals(1, own.methods.size());
    }

    private static MethodNode declared(ClassNode n, String name, String desc) {
        for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return m;
        return null;
    }

    private static java.util.List<String> calls(MethodNode m) {
        java.util.List<String> calls = new java.util.ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        return calls;
    }

    /** An option or a group without an id was allowed; Embeddium 1.0 throws when it is built. */
    @Test
    void buildersStartWithTheIdTheyFellBackTo() {
        String made = "org/embeddedt/embeddium/api/options/structure/", storage = made + "OptionStorage";
        String helper = "org/kylebeep/legacyconnector/v1_20_1/migrate/EmbeddiumCompat.";
        assertEquals(java.util.List.of(helper + "optionBuilder(Ljava/lang/Class;Ljava/lang/Object;)Ljava/lang/Object;"),
                migrated(storage, new InsnNode(Opcodes.ACONST_NULL), new VarInsnNode(Opcodes.ALOAD, 0), new MethodInsnNode(Opcodes.INVOKESTATIC, made + "OptionImpl",
                        "createBuilder", "(Ljava/lang/Class;L" + storage + ";)L" + made + "OptionImpl$Builder;", false), new InsnNode(Opcodes.POP)));
        assertEquals(java.util.List.of(helper + "groupBuilder()Ljava/lang/Object;"),
                migrated(storage, new MethodInsnNode(Opcodes.INVOKESTATIC, made + "OptionGroup", "createBuilder", "()L" + made + "OptionGroup$Builder;", false),
                        new InsnNode(Opcodes.POP)));
    }
}
