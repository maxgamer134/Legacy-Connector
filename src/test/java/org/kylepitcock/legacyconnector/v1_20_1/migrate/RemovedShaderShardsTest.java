package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.renderer.RenderStateShard;
import org.junit.jupiter.api.Test;

/** Shader shards 1.21.1 dropped (ATM8 client run 31: read as null, a mod's render type failed on the first frame) have stand-ins. */
class RemovedShaderShardsTest {
    @Test
    void positionColorTexHasOneShard() {
        RenderStateShard.ShaderStateShard shard = Round7ClientCompat.positionColorTexShader();
        assertNotNull(shard);
        assertSame(shard, Round7ClientCompat.positionColorTexShader());
    }

    @Test
    void renamedShardsExist() throws Exception {
        for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mc-fields.tsv"), StandardCharsets.UTF_8)) {
            String[] a = line.split("\t");
            if (line.startsWith("#") || a.length < 6 || !a[0].equals("net/minecraft/client/renderer/RenderStateShard") || !a[2].contains("ShaderStateShard")) continue;
            if (a[3].equals("-")) continue;
            var field = RenderStateShard.class.getDeclaredField(a[3]);
            assertTrue(java.lang.reflect.Modifier.isStatic(field.getModifiers()), a[3]);
        }
    }
}
