package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A player's reach is Forge's 5 for old mods, in every game mode, and what they set it to is what they read. */
class Reach1122Test {
    private static final UUID LONGER = UUID.fromString("5b6e0a3c-0a58-4f7e-9f39-6f1d2f7d3a11");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static net.minecraft.world.entity.ai.attributes.AttributeInstance modern() {
        return new AttributeMap(net.minecraft.world.entity.player.Player.createAttributes().build()).getInstance(Attributes.BLOCK_INTERACTION_RANGE);
    }

    private static void creative(net.minecraft.world.entity.ai.attributes.AttributeInstance modern) {
        modern.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(ResourceLocation.withDefaultNamespace("creative_mode_block_range"), 0.5,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
    }

    @Test
    void itIsFiveInEveryGameMode() {
        var modern = modern();
        var reach = new AttributeView1122(EntityPlayer.REACH_DISTANCE, modern);
        assertEquals(4.5, modern.getValue(), "the game's own");
        assertEquals(5.0, reach.getBaseValue());
        assertEquals(5.0, reach.getAttributeValue());
        creative(modern);
        assertEquals(5.0, modern.getValue());
        assertEquals(5.0, reach.getAttributeValue());
        assertTrue(reach.getModifiers().isEmpty(), "creative mode had no modifier");
        reach.removeAllModifiers();
        assertEquals(5.0, modern.getValue(), "and keeps its half block");
    }

    @Test
    void whatAModSetsIsWhatItReads() {
        var modern = modern();
        var reach = new AttributeView1122(EntityPlayer.REACH_DISTANCE, modern);
        reach.setBaseValue(8.0);
        assertEquals(8.0, reach.getBaseValue());
        assertEquals(7.5, modern.getValue(), "half a block less outside creative, as the old client had it");
        reach.applyModifier(new AttributeModifier(LONGER, "longer", 1.0, 1));
        assertEquals(16.0, reach.getAttributeValue(), "doubled from Forge's number");
    }

    @Test
    void theServersManagersReadTheSame() throws ReflectiveOperationException {
        var player = Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        Allocated.set(player, net.minecraft.world.entity.LivingEntity.class, "attributes", new AttributeMap(net.minecraft.world.entity.player.Player.createAttributes().build()));
        assertEquals(5.0, org.kylebeep.legacyconnector.core.host.BlockReach.of(player));
        org.kylebeep.legacyconnector.core.host.BlockReach.set(player, 7.0);
        assertEquals(7.0, org.kylebeep.legacyconnector.core.host.BlockReach.of(player));
        assertEquals(6.5, player.blockInteractionRange());
    }
}
