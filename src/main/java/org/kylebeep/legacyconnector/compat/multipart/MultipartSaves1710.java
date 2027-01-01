package org.kylebeep.legacyconnector.compat.multipart;

import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/**
 * Forge Multipart's blocks in worlds that an earlier build of the layer saved. The mod makes its tile entity classes while it runs and saves each under the one
 * id {@code savedMultipart}; that build wrote the class's own name, which means nothing in the next start, and the parts were lost when the block was read.
 */
public final class MultipartSaves1710 {
    private MultipartSaves1710() {}

    public static void register() {
        TileEntityBridge.savedBefore("mcc:TileMultipart_cmp$$", "savedMultipart");
    }
}
