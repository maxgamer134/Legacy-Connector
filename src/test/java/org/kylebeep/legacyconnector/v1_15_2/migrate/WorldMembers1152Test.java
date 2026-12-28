package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.NoiseBasedCountPlacement;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_14_4.world.VoronoiZoom1144;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.area.AreaFactory;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.area.LazyArea;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.context.LazyAreaContext;
import org.kylebeep.legacyconnector.v1_17_1.world.NoiseCountFactorDecoratorConfiguration1171;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192;

/** The answers of batch 22's members that need no world. */
class WorldMembers1152Test {
    @BeforeAll
    static void boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aHoverEventIsAText() {
        assertEquals("hi", WorldMembers1152.hoverValue(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("hi"))).getString());
        String item = WorldMembers1152.hoverValue(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(new ItemStack(Items.STICK, 3)))).getString();
        assertTrue(item.contains("minecraft:stick") && item.contains("Count:3b"), item);
        UUID id = new UUID(1, 2);
        String entity = WorldMembers1152.hoverValue(new HoverEvent(HoverEvent.Action.SHOW_ENTITY,
                new HoverEvent.EntityTooltipInfo(EntityType.PIG, id, Component.literal("Bob")))).getString();
        assertTrue(entity.contains("minecraft:pig") && entity.contains(id.toString()) && entity.contains("Bob"), entity);
    }

    @Test
    void theAttributesOfAMap() {
        AttributeMap map = new AttributeMap(AttributeSupplier.builder().add(Attributes.MAX_HEALTH, 7).add(Attributes.ARMOR).build());
        assertEquals(2, WorldMembers1152.attributes(map).size());
        assertTrue(WorldMembers1152.attributes(map).contains(map.getInstance(Attributes.MAX_HEALTH)));
    }

    @Test
    void aModsOwnRegistryCanBeReadAsItIsFilled() {
        var registry = WorldMembers1152.<String>newRegistry();
        var id = net.minecraft.resources.Identifier.parse("testmod:one");
        net.minecraft.core.Registry.register(registry, id, "first");
        assertEquals("first", registry.getValue(id));
        assertEquals(id, registry.getKey("first"));
        assertNotEquals(registry.key(), WorldMembers1152.newRegistry().key());
    }

    @Test
    void aMaterialSaysWhetherItNeedsATool() {
        LegacyMaterial1192 own = new LegacyMaterial1192(MapColor.STONE, false, true, true, true, false, true, false, PushReaction.NORMAL);
        assertFalse(Blocks1152.isAlwaysDestroyable(own));
        assertTrue(own.isFlammable());
        assertFalse(own.isReplaceable());
        assertTrue(Blocks1152.isAlwaysDestroyable(new LegacyMaterial1192(MapColor.STONE, false, true, true, true, true, false, false, PushReaction.NORMAL)));
        assertFalse(Blocks1152.isAlwaysDestroyable(LegacyMaterial1192.STONE));
        assertFalse(Blocks1152.isAlwaysDestroyable(LegacyMaterial1192.BARRIER));
        assertTrue(Blocks1152.isAlwaysDestroyable(LegacyMaterial1192.WOOD));
    }

    @Test
    void theBiasedNoiseDecoratorCountsWithTheNoise() {
        var placed = LegacyDecorator1152.modifiers("TOP_SOLID_HEIGHTMAP_NOISE_BIASED",
                new NoiseCountFactorDecoratorConfiguration1171(120, 80.0, 0.3, Heightmap.Types.OCEAN_FLOOR_WG));
        assertEquals(3, placed.size());
        assertInstanceOf(NoiseBasedCountPlacement.class, placed.get(0));
    }

    /** Every pixel is the biome of one of the four corners around it, and all four turn up. */
    @Test
    void theVoronoiZoomPicksACornerOfItsCell() {
        AreaFactory<LazyArea> parent = () -> new LazyAreaContext(25, 5L, 1L).createResult((x, z) -> x * 1000 + z + 300);
        LazyArea zoomed = VoronoiZoom1144.INSTANCE.run(new LazyAreaContext(25, 5L, 10L), parent).make();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int x = 0; x < 64; x++) for (int z = 0; z < 64; z++) {
            int cx = (x - 2) >> 2, cz = (z - 2) >> 2, value = zoomed.get(x, z) - 300;
            int px = Math.floorDiv(value, 1000), pz = value - px * 1000;
            if (pz > 500) {
                px++;
                pz -= 1000;
            }
            assertTrue((px == cx || px == cx + 1) && (pz == cz || pz == cz + 1), x + " " + z + " -> " + px + " " + pz);
            seen.add((px - cx) + 2 * (pz - cz));
        }
        assertEquals(java.util.Set.of(0, 1, 2, 3), seen);
    }
}
