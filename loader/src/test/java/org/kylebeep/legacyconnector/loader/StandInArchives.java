package org.kylebeep.legacyconnector.loader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** Old mod downloads built in the test. */
final class StandInArchives {
    private StandInArchives() {}

    static byte[] zip(Map<String, byte[]> files) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (var e : files.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    static byte[] text(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    static byte[] cls(String name, String superName) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, superName, null);
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** A ModLoader mod of 1.4.7 as a zip. */
    static byte[] mod(String id) {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("mcmod.info", text("[{\"modid\":\"" + id + "\",\"name\":\"" + id + "\",\"version\":\"1\",\"mcversion\":\"1.4.7\"}]"));
        f.put(id + ".class", cls(id, "net/minecraft/src/BaseMod"));
        return zip(f);
    }

    static Path write(Path file, Map<String, byte[]> files) throws IOException {
        Files.write(file, zip(files));
        return file;
    }
}
