package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.buffer.Unpooled;
import legacyconnector.v1_20_1.net.minecraftforge.common.ForgeTier;
import legacyconnector.v1_20_1.net.minecraftforge.network.HandshakeMessages$S2CConfigData;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat;

/** Forge's {@code Tier.getTag()} for 1.17.1 (a tag object mods compare with {@code ==}) and later (a key), and Forge's config sync message. */
class TierTags1171Test {
    @Test
    void aModTierAnswersWithTheTagItWasMadeWith() {
        Tag1171<Block> tag = NamedTag1171.of(Registries.BLOCK, Identifier.parse("mymod:needs_steel_tool"));
        ForgeTier tier = new ForgeTier(4, 1000, 8F, 3F, 10, tag, () -> null);
        assertSame(tag, ProbeGaps1171.tierTag(tier));
        assertEquals(TagKey.create(Registries.BLOCK, Identifier.parse("mymod:needs_steel_tool")), Round6Compat.tierTag(tier));
    }

    @Test
    void aTierWithoutATagHasNone() {
        ForgeTier tier = new ForgeTier(4, 1000, 8F, 3F, 10, (TagKey<Block>) null, () -> null);
        assertNull(ProbeGaps1171.tierTag(tier));
        assertNull(Round6Compat.tierTag(tier));
    }

    @Test
    void oneNamedTagPerKey() {
        Identifier id = Identifier.parse("mymod:gears");
        assertSame(NamedTag1171.of(Registries.ITEM, id), NamedTag1171.of(Registries.ITEM, id));
    }

    @Test
    void theConfigMessageComesBackAsWritten() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        new HandshakeMessages$S2CConfigData("mymod-server.toml", new byte[] {1, 2, 3}).encode(buffer);
        HandshakeMessages$S2CConfigData read = HandshakeMessages$S2CConfigData.decode(buffer);
        assertEquals("mymod-server.toml", read.getFileName());
        assertArrayEquals(new byte[] {1, 2, 3}, read.getBytes());
    }
}
