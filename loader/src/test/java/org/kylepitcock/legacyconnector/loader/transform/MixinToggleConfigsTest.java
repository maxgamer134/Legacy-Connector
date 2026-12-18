package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/**
 * {@link MixinToggleConfigs}: mixin configs a 1.12.2 mod switches with annotated config fields are decided as the booter library decides
 * them: the field's {@code B:} line in {@code config/<name>.cfg}, else its default, and dropped when a compat-handled mod's presence is
 * not the wanted one.
 */
class MixinToggleConfigsTest implements Opcodes {
    private static final String CONFIG = "Lfermiumbooter/annotations/MixinConfig;";
    private static final String TOGGLE = "Lfermiumbooter/annotations/MixinConfig$MixinToggle;";
    private static final String COMPAT = "Lfermiumbooter/annotations/MixinConfig$CompatHandling;";
    private static final String NAME = "Lnet/minecraftforge/common/config/Config$Name;";

    @TempDir Path dir;

    @AfterEach
    void reset() {
        MixinToggleConfigs.configure(null);
    }

    private static ClassNode configClass() {
        ClassNode c = new ClassNode();
        c.visit(V1_8, ACC_PUBLIC, "mod/config/ModConfig", null, "java/lang/Object", null);
        AnnotationNode cfg = new AnnotationNode(CONFIG);
        cfg.values = new java.util.ArrayList<>(List.of("name", "examplemod"));
        c.visibleAnnotations = new java.util.ArrayList<>(List.of(cfg));
        c.fields.add(field("plainOff", null, "mixins.mod.early.a.json", null, false, null));
        c.fields.add(field("namedOn", "Named Patch (Other)", null, "mixins.mod.late.b.json", false, null));
        c.fields.add(field("defaultOn", null, "mixins.mod.early.c.json", null, true, null));
        c.fields.add(field("needsOther", null, null, "mixins.mod.late.d.json", true, "othermod"));
        return c;
    }

    private static FieldNode field(String name, String displayName, String early, String late, boolean def, String compatMod) {
        FieldNode f = new FieldNode(ACC_PUBLIC, name, "Z", null, null);
        AnnotationNode toggle = new AnnotationNode(TOGGLE);
        toggle.values = new java.util.ArrayList<>();
        if (early != null) toggle.values.addAll(List.of("earlyMixin", early));
        if (late != null) toggle.values.addAll(List.of("lateMixin", late));
        toggle.values.addAll(List.of("defaultValue", def));
        f.visibleAnnotations = new java.util.ArrayList<>(List.of(toggle));
        if (displayName != null) {
            AnnotationNode n = new AnnotationNode(NAME);
            n.values = new java.util.ArrayList<>(List.of("value", displayName));
            f.visibleAnnotations.add(n);
        }
        if (compatMod != null) {
            AnnotationNode c = new AnnotationNode(COMPAT); // desired and disableMixin left at their defaults (true)
            c.values = new java.util.ArrayList<>(List.of("modid", compatMod));
            f.visibleAnnotations.add(c);
        }
        return f;
    }

    @Test
    void withoutConfigFileEveryFieldKeepsItsDefault() {
        List<MixinToggleConfigs.Group> groups = MixinToggleConfigs.scan(List.of(configClass()));
        assertEquals(1, groups.size());
        assertEquals("examplemod", groups.get(0).cfgName());
        Map<String, Boolean> d = MixinToggleConfigs.decide(groups, id -> id.equals("othermod"));
        assertEquals(Boolean.FALSE, d.get("mixins.mod.early.a.json"));
        assertEquals(Boolean.FALSE, d.get("mixins.mod.late.b.json"));
        assertEquals(Boolean.TRUE, d.get("mixins.mod.early.c.json"));
        assertEquals(Boolean.TRUE, d.get("mixins.mod.late.d.json"));
        assertNull(d.get("mixins.mod.unlisted.json"), "a config no toggle names is not governed");
    }

    @Test
    void configFileLinesDecideByPlainOrQuotedName() throws Exception {
        Files.createDirectories(dir.resolve("config"));
        Files.writeString(dir.resolve("config/examplemod.cfg"), String.join("\n",
                "general {",
                "    B:plainOff=true",
                "    B:\"Named Patch (Other)\"=true",
                "    B:defaultOn=false",
                "    S:unrelated=B:needsOther=false",
                "}"), StandardCharsets.UTF_8);
        MixinToggleConfigs.configure(dir);
        Map<String, Boolean> d = MixinToggleConfigs.decide(MixinToggleConfigs.scan(List.of(configClass())), id -> true);
        assertTrue(d.get("mixins.mod.early.a.json"));
        assertTrue(d.get("mixins.mod.late.b.json"));
        assertFalse(d.get("mixins.mod.early.c.json"));
        assertTrue(d.get("mixins.mod.late.d.json"), "only lines starting with B: count, as in the original");
    }

    @Test
    void compatHandlingDropsConfigWhenItsModIsMissing() {
        Map<String, Boolean> d = MixinToggleConfigs.decide(MixinToggleConfigs.scan(List.of(configClass())), id -> false);
        assertFalse(d.get("mixins.mod.late.d.json"));
        assertTrue(d.get("mixins.mod.early.c.json"));
    }

    @Test
    void cacheKeyFollowsTheConfigFile() throws Exception {
        ClassWriter w = new ClassWriter(0);
        configClass().accept(w);
        Path jar = dir.resolve("mod.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("mixins.mod.early.a.json"));
            zip.write("{\"package\":\"mod.mixin\"}".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("mod/config/ModConfig.class"));
            zip.write(w.toByteArray());
        }
        Files.createDirectories(dir.resolve("config"));
        Files.writeString(dir.resolve("config/examplemod.cfg"), "B:plainOff=false\n", StandardCharsets.UTF_8);
        MixinToggleConfigs.configure(dir);
        byte[] off = digest(jar);
        Files.writeString(dir.resolve("config/examplemod.cfg"), "B:plainOff=true\n", StandardCharsets.UTF_8);
        byte[] on = digest(jar);
        assertFalse(java.util.Arrays.equals(off, on), "switching a toggle changes the translation key");
        assertArrayEquals(on, digest(jar));

        Path plain = dir.resolve("plain.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(plain))) {
            zip.putNextEntry(new ZipEntry("a/B.class"));
            zip.write(new byte[] {1, 2, 3});
        }
        assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(), digest(plain), "jars without toggles add nothing");
    }

    private static byte[] digest(Path jar) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        MixinToggleConfigs.updateDigest(md, jar);
        return md.digest();
    }
}
