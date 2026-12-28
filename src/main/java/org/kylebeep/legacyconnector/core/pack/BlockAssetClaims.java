package org.kylebeep.legacyconnector.core.pack;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.Identifier;

/**
 * Blocks whose blockstate one legacy version's assets translated for a block another version hosts: a 1.12.2 add-on's block extending a 1.7.10
 * mod's block is a 1.7.10 block (its metadata, its tile), but its own blockstate and models are 1.12.2 files, which the 1.12.2 translation
 * writes; the hosting version's assets then leave that block's blockstate and models alone. Cleared when the generated pack is built again.
 */
public final class BlockAssetClaims {
    private BlockAssetClaims() {
    }

    private static final Set<Identifier> CLAIMED = ConcurrentHashMap.newKeySet();

    public static void clear() {
        CLAIMED.clear();
    }

    public static void claim(Identifier block) {
        CLAIMED.add(block);
    }

    public static boolean claimed(Identifier block) {
        return !CLAIMED.isEmpty() && CLAIMED.contains(block);
    }
}
