package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.EntityAi1165;

/** What 1.20.1 asked a mod's override, asked again: expected answers from 1.20.1's own bytecode. */
class AskedOverrides1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** As the loader leaves a mod's button: the old method, and 1.21.1's answered through the helper. */
    public static class LoudButton extends ButtonBlock implements AskedOverrides1201.Press {
        static List<String> told;

        private LoudButton() {
            super(BlockSetType.STONE, 20, Properties.of());
        }

        @Override
        public void press(BlockState state, Level level, BlockPos pos) {
            told.add("pressed");
        }

        @Override
        public void press(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
            AskedOverrides1201.press(this, state, level, pos, player);
        }
    }

    public static class LoudLever extends LeverBlock implements AskedOverrides1201.Pull {
        static List<String> told;

        private LoudLever() {
            super(Properties.of());
        }

        @Override
        public BlockState pull(BlockState state, Level level, BlockPos pos) {
            told.add("pulled");
            return state.cycle(POWERED);
        }
    }

    @Test
    void aButtonsAndALeversOwnMethodRuns() throws Exception {
        LoudButton button = Allocated.of(LoudButton.class);
        Allocated.set(button, ButtonBlock.class, "type", BlockSetType.STONE);
        BlocksLevel level = BlocksLevel.of(Map.of());
        LoudButton.told = new ArrayList<>();
        ((ButtonBlock) button).press(Blocks.STONE_BUTTON.defaultBlockState(), level, BlockPos.ZERO, null);
        assertEquals(List.of("pressed"), LoudButton.told);
        LoudLever.told = new ArrayList<>();
        AskedOverrides1201.pull(Allocated.of(LoudLever.class), Blocks.LEVER.defaultBlockState(), level, BlockPos.ZERO, null);
        assertEquals(List.of("pulled"), LoudLever.told);
    }

    /** Minecraft's own press makes the click and the event, so they are made here only when the override did not go on to it. */
    @Test
    void theClickIsMadeOnce() {
        Object block = new Object(), other = new Object();
        assertTrue(AskedOverrides1201.used(block, null, () -> AskedOverrides1201.userOf(block)));
        assertFalse(AskedOverrides1201.used(block, null, () -> { }));
        assertFalse(AskedOverrides1201.used(block, null, () -> AskedOverrides1201.userOf(other)), "another button pressed on the way");
        assertNull(AskedOverrides1201.userOf(block), "nobody uses it any more");
    }

    public static class OwnSteps extends WalkNodeEvaluator implements AskedOverrides1201.Diagonal {
        List<Node> asked;
        boolean vanilla;

        @Override
        public boolean isDiagonalValid(Node root, Node xNode, Node zNode, Node diagonal) {
            asked = new ArrayList<>(java.util.Arrays.asList(root, xNode, zNode, diagonal));
            if (!vanilla) return true;
            SuperCalls.enter(this, KEY, "test/OwnSteps");
            try {
                return PathfinderCompat1201.isDiagonalValid(this, root, xNode, zNode, diagonal);
            } finally {
                SuperCalls.exit();
            }
        }
    }

    private static final String NODE = "Lnet/minecraft/world/level/pathfinder/Node;";
    private static final String KEY = "isDiagonalValid(" + NODE + NODE + NODE + NODE + ")Z";

    private static Node node(int x, int y, int z, PathType type, float malus) {
        Node n = new Node(x, y, z);
        n.type = type;
        n.costMalus = malus;
        return n;
    }

    @Test
    void aDiagonalStepIsAskedWithAllFourNodes() {
        OwnSteps own = new OwnSteps();
        Node root = node(0, 0, 0, PathType.WALKABLE, 0), x = node(1, 1, 0, PathType.WALKABLE, 0), z = node(0, 0, 1, PathType.WALKABLE, 0);
        Node diagonal = node(1, 0, 1, PathType.WALKABLE, 0);
        assertTrue(AskedOverrides1201.diagonalSides(own, root, x, z), "1.20.1 made the diagonal node whatever the sides were");
        assertTrue(AskedOverrides1201.diagonal(own, diagonal));
        assertEquals(List.of(root, x, z, diagonal), own.asked);
        assertFalse(AskedOverrides1201.diagonal(own, diagonal), "the sides are used up");
        own.vanilla = true;
        assertFalse(PathfinderCompat1201.isDiagonalValid(own, root, x, z, diagonal), "one side is higher");
        assertTrue(PathfinderCompat1201.isDiagonalValid(own, root, node(1, 0, 0, PathType.WALKABLE, 0), z, diagonal));
        assertTrue(PathfinderCompat1201.isDiagonalValid(own, root, node(1, -1, 0, PathType.LAVA, -1), z, diagonal), "a lower side may be anything");
        assertFalse(PathfinderCompat1201.isDiagonalValid(own, root, node(1, 0, 0, PathType.LAVA, -1), z, diagonal));
        assertFalse(PathfinderCompat1201.isDiagonalValid(own, root, node(1, 0, 0, PathType.WALKABLE_DOOR, 0), z, diagonal));
        assertFalse(PathfinderCompat1201.isDiagonalValid(own, root, x, z, null));
    }

    public static class Shoulder extends MobEffectInstance implements AskedOverrides1201.ApplyEffect {
        int asked;

        public Shoulder() {
            super(MobEffects.NIGHT_VISION, 20);
        }

        @Override
        public void applyEffect(LivingEntity entity) {
            asked++;
        }
    }

    /** A translated call reaches the override; the override's own super call does not come back to it. */
    @Test
    void theOverrideAnswersCallsAndNotItsSuperCall() {
        Shoulder effect = new Shoulder();
        EntityAi1165.applyEffect(effect, null);
        assertEquals(1, effect.asked);
        String key = "applyEffect(Lnet/minecraft/world/entity/LivingEntity;)V";
        SuperCalls.enter(effect, key, "test/Shoulder");
        assertNull(AskedOverrides1201.own(effect, AskedOverrides1201.ApplyEffect.class, key));
        SuperCalls.exit();
        assertSame(effect, AskedOverrides1201.own(effect, AskedOverrides1201.ApplyEffect.class, key));
        assertNull(AskedOverrides1201.own(new MobEffectInstance(MobEffects.POISON), AskedOverrides1201.ApplyEffect.class, key));
    }

    /** The renderer adds half a block to the attachment; 1.20.1's method held it already. */
    @Test
    void anEntitysOwnNameHeightCounts() {
        AskedOverrides1201.NameTagHeight frame = () -> 1.35F;
        assertEquals(0.85D, AskedOverrides1201.nameTag(frame, null).y, 1.0E-6);
        Vec3 usual = new Vec3(0, 1.8, 0);
        assertSame(usual, AskedOverrides1201.nameTag(new Object(), usual));
        assertNotNull(AskedOverrides1201.nameTag(frame, usual));
    }

    @Test
    void aSpritesOldUnitsAreSixteenths() {
        assertEquals(16.0D, BridgeHelpers.spriteUnits(1.0F));
        assertEquals(4.0D, BridgeHelpers.spriteUnits(0.25F));
    }
}
