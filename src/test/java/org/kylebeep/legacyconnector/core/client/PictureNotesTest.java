package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParseException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.junit.jupiter.api.Test;

/** Animation files the old games could read and the modern one can not. */
class PictureNotesTest {
    private static ResourceMetadata read(String file) throws IOException {
        return PictureNotes.read(new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8)), ResourceMetadata::fromJsonStream);
    }

    private static String frames(ResourceMetadata data) {
        AnimationMetadataSection animation = data.getSection(AnimationMetadataSection.SERIALIZER).orElseThrow();
        List<String> frames = new ArrayList<>();
        animation.forEachFrame((index, time) -> frames.add(index + "x" + time));
        return String.join(" ", frames);
    }

    @Test
    void aCommaAfterTheLastFrame() throws IOException {
        assertEquals("0x2 1x2 2x7", frames(read("{\"animation\": {\"frametime\": 2, \"frames\": [0, 1, {\"index\": 2, \"time\": 7},\n]}}")));
    }

    @Test
    void commentsAndNamesWithoutQuotes() throws IOException {
        assertEquals("3x4", frames(read("{animation: { // slow\n frametime: 4, frames: [3] }}")));
    }

    @Test
    void aProperFileIsReadOnceByTheGame() throws IOException {
        int[] times = {0};
        ResourceMetadata data = PictureNotes.read(new ByteArrayInputStream("{\"animation\": {\"frames\": [1, 0]}}".getBytes(StandardCharsets.UTF_8)), in -> {
            times[0]++;
            return ResourceMetadata.fromJsonStream(in);
        });
        assertEquals("1x1 0x1", frames(data));
        assertEquals(1, times[0]);
    }

    @Test
    void whatTheOldGamesCouldNotReadStaysAnError() {
        assertThrows(JsonParseException.class, () -> read("{\"animation\": "));
        assertThrows(JsonParseException.class, () -> read("[1, 2,]"));
    }

    /** The mixin's place: the one method the game reads these files in, and its one call. */
    @Test
    void theGameReadsThemThere() throws Exception {
        var method = FallbackResourceManager.class.getDeclaredMethod("parseMetadata", IoSupplier.class);
        assertEquals(ResourceMetadata.class, method.getReturnType());
        int[] calls = {0};
        try (InputStream in = FallbackResourceManager.class.getResourceAsStream("FallbackResourceManager.class")) {
            new org.objectweb.asm.ClassReader(in).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if (!name.equals("parseMetadata")) return null;
                    return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String called, String calledDesc, boolean isInterface) {
                            if (called.equals("fromJsonStream")) calls[0]++;
                        }
                    };
                }
            }, 0);
        }
        assertEquals(1, calls[0]);
    }
}
