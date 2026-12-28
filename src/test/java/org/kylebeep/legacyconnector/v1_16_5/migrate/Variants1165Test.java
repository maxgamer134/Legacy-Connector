package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.animal.feline.CatVariant;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The 1.16 numeric mob variants ({@link Variants1165}). */
class Variants1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void catTypesKeepTheir116Numbers() {
        assertEquals(0, Variants1165.catTypeOf(CatVariant.TABBY));
        assertEquals(3, Variants1165.catTypeOf(CatVariant.SIAMESE));
        assertEquals(10, Variants1165.catTypeOf(CatVariant.ALL_BLACK));
        assertEquals(CatVariant.JELLIE, Variants1165.catVariant(9).unwrapKey().orElseThrow());
    }

    @Test
    void killerBunnyIs99() {
        assertEquals(Rabbit.Variant.EVIL, Variants1165.rabbitGroupData(99).variant);
        assertEquals(Rabbit.Variant.GOLD, Variants1165.rabbitGroupData(4).variant);
    }

    @Test
    void tropicalFishPackedVariants() {
        int[] common = Variants1165.fishCommonVariants();
        assertEquals(22, common.length);
        // 1.16's first common variant: calculateVariant(1, 1, ORANGE, GRAY), the large base's second pattern (stripey)
        TropicalFish.Variant first = new TropicalFish.Variant(common[0]);
        assertEquals(TropicalFish.Pattern.STRIPEY, first.pattern());
        assertEquals(DyeColor.ORANGE, first.baseColor());
        assertEquals(1, common[0] & 255, "large base");
        assertEquals(1, common[0] >> 8 & 255, "second pattern of its base");
        assertEquals("entity.minecraft.tropical_fish.type.stripey", Variants1165.fishTypeName(common[0]));
        assertEquals("entity.minecraft.tropical_fish.type.kob", Variants1165.fishTypeName(0));
        assertEquals("entity.minecraft.tropical_fish.type.clayfish", Variants1165.fishTypeName(1 | 5 << 8));
    }

    @Test
    void motivesAreTheVanillaVariants() {
        var skeleton = Variants1165.motive("SKELETON");
        assertEquals(4, skeleton.width());
        assertEquals(3, skeleton.height());
        assertEquals(net.minecraft.resources.Identifier.withDefaultNamespace("skeleton"), skeleton.assetId());
        assertEquals(new net.minecraft.world.entity.decoration.painting.PaintingVariant(2, 1, net.minecraft.resources.Identifier.withDefaultNamespace("pool")),
                Variants1165.motive("POOL"));
    }
}
