package org.kylebeep.legacyconnector.v1_16_5.client.model.obj;

import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.client.model.obj.ObjTokenizer;

/** Forge 36's and 40's {@code LineReader(resource)}, which reads an OBJ or MTL file line by line: NeoForge's tokenizer takes the open stream. */
public final class ObjReader1165 {
    private ObjReader1165() {}

    public static ObjTokenizer reader(Resource resource) {
        try {
            return new ObjTokenizer(resource.open());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
