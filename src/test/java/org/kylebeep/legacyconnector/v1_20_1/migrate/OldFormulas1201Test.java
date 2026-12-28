package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Tables and formulas 1.21.1 dropped, against the numbers of 1.20.1's own classes. */
class OldFormulas1201Test {
    @BeforeAll
    static void bootstrap() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** Forge 1.20.1's {@code BlockPathTypes.getDanger}, every type. */
    @Test
    void theDangerOfAPathType() {
        for (PathType type : PathType.values()) {
            PathType expected = switch (type) {
                case DAMAGE_FIRE, DANGER_FIRE -> PathType.DANGER_FIRE;
                case DAMAGE_OTHER, DANGER_OTHER -> PathType.DANGER_OTHER;
                case LAVA -> PathType.DAMAGE_FIRE;
                default -> null;
            };
            assertEquals(expected, Round10Compat.pathDanger(type), type.name());
        }
        assertNull(Round10Compat.pathDanger(PathType.POWDER_SNOW));
    }

    /** A shulker sized 1 x 1 stays in its block; a chicken (0.4 x 0.7) has its front in the face, and its feet half its height below the centre. */
    @Test
    void anEntityPokesOutOfTheDispenser() {
        Vec3 center = new Vec3(10.5, 64.5, -3.5);
        near(new Vec3(10.5 + 9.9999997474E-6, 64.0, -3.5), Round16Compat.pokingOut(center, Direction.EAST, 1, 1));
        near(new Vec3(10.5, 64.15, -3.5 - 0.3000099999997474), Round16Compat.pokingOut(center, Direction.NORTH, 0.4F, 0.7F));
        near(new Vec3(10.5, 64.5 + 0.1500099999997474 - 0.35, -3.5), Round16Compat.pokingOut(center, Direction.UP, 0.4F, 0.7F));
        near(new Vec3(10.5, 64.5 - 0.1500099999997474 - 0.35, -3.5), Round16Compat.pokingOut(center, Direction.DOWN, 0.4F, 0.7F));
    }

    private static void near(Vec3 expected, Vec3 is) {
        assertEquals(0, expected.distanceTo(is), 1.0E-6, expected + " " + is);
    }

    /** {@code PotionBrewing.hasMix} tests the container first: an arrow holding the potion is no bottle. */
    @Test
    void aMixWantsAContainer() {
        var from = new LegacyBrewing.Mix<net.minecraft.world.item.alchemy.Potion>(holder("water"), Ingredient.of(Items.DIAMOND), holder("awkward"));
        var recipe = LegacyBrewing.recipe(from);
        ItemStack ingredient = new ItemStack(Items.DIAMOND);
        for (var bottle : new net.minecraft.world.item.Item[] {Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION}) {
            ItemStack out = recipe.getOutput(PotionContents.createItemStack(bottle, Potions.WATER), ingredient);
            assertTrue(out.is(bottle) && out.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS).is(Potions.AWKWARD), out.toString());
        }
        ItemStack arrow = PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.WATER);
        assertFalse(recipe.isInput(arrow));
        assertTrue(recipe.getOutput(arrow, ingredient).isEmpty());
    }

    private static net.minecraft.core.Holder.Reference<net.minecraft.world.item.alchemy.Potion> holder(String name) {
        return BuiltInRegistries.POTION.getHolder(net.minecraft.resources.Identifier.withDefaultNamespace(name)).orElseThrow();
    }
}
