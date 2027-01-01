package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.EntityEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * {@code EntityPlayer.updateSize} of 1.12.2, at the end of every tick: a player takes the size of its pose where it has room. A mod writes its size in the
 * tick event after that, every tick; when it stops, the player is as before.
 */
class PlayerSizeEndOfTickTest {
    /** A player whose size is asked of the layer as the game's event does it. */
    private static final class Body extends Player {
        /** The factor of the height the server sent, 1: none. */
        private double told = 1.0D;

        Body(Level level) {
            super(level, BlockPos.ZERO, 0.0F, new GameProfile(new UUID(5, 6), "Somebody"));
        }

        @Override
        public AttributeMap getAttributes() {
            if (told == 1.0D) return super.getAttributes();
            return new AttributeMap(AttributeSupplier.builder().build()) {
                @Override
                public boolean hasAttribute(Holder<Attribute> attribute) {
                    return attribute == SizeAttributes.HEIGHT;
                }

                @Override
                public double getValue(Holder<Attribute> attribute) {
                    return attribute == SizeAttributes.HEIGHT ? told : attribute.value().getDefaultValue();
                }

                @Override
                public boolean hasModifier(Holder<Attribute> attribute, ResourceLocation id) {
                    return false;
                }
            };
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public void refreshDimensions() {
            EntityDimensions own = getDimensions(getPose());
            var event = new EntityEvent.Size(this, getPose(), own, own);
            LegacyEntitySizes.onEntitySize(event);
            try {
                Field dimensions = Entity.class.getDeclaredField("dimensions"), eye = Entity.class.getDeclaredField("eyeHeight");
                dimensions.setAccessible(true);
                eye.setAccessible(true);
                dimensions.set(this, event.getNewSize());
                eye.setFloat(this, event.getNewSize().eyeHeight());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static Body in(BlocksLevel level) {
        Body body = new Body(level);
        body.setPos(0.5D, 64.0D, 0.5D);
        return body;
    }

    private static BlocksLevel open() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of()).withServer();
    }

    @Test
    void aSizeWrittenEveryTickHoldsAndIsGoneWhenTheModStops() throws Exception {
        Body body = in(open());
        for (int tick = 0; tick < 3; tick++) {
            LegacyEntitySizes.endOfTick(body);
            assertEquals(1.8F, body.getBbHeight(), 1.0E-4F, "what the mod's listener finds in tick " + tick);
            LegacyEntitySizes.setSize(body, 0.5F, 0.8F);
            assertEquals(0.8F, body.getBbHeight(), 1.0E-4F);
            LegacyEntitySizes.afterEndOfTick(body);
            assertEquals(0.8F, body.getBbHeight(), 1.0E-4F, "through the next tick");
            assertEquals(0.5F, body.getBbWidth(), 1.0E-4F);
        }
        LegacyEntitySizes.endOfTick(body);
        LegacyEntitySizes.afterEndOfTick(body);
        assertEquals(1.8F, body.getBbHeight(), 1.0E-4F, "the mod wrote nothing");
        assertEquals(0.6F, body.getBbWidth(), 1.0E-4F);
        assertTrue(Float.isNaN(LegacyEntitySizes.storedHeight(body)), "nothing is kept of it");
    }

    @Test
    void whereThereIsNoRoomItStaysSmall() throws Exception {
        var level = BlocksLevel.of(Map.of(new BlockPos(0, 65, 0), Blocks.STONE.defaultBlockState())).withServer();
        Body body = in(level);
        LegacyEntitySizes.setSize(body, 0.5F, 0.8F);
        LegacyEntitySizes.endOfTick(body);
        LegacyEntitySizes.afterEndOfTick(body);
        assertEquals(0.8F, body.getBbHeight(), 1.0E-4F);
        level.put(new BlockPos(0, 65, 0), Blocks.AIR.defaultBlockState());
        LegacyEntitySizes.endOfTick(body);
        LegacyEntitySizes.afterEndOfTick(body);
        assertEquals(1.8F, body.getBbHeight(), 1.0E-4F, "out in the open again");
    }

    /** A client's own mod stops writing, and the server's word of some ticks ago is still there: the player does not shrink once more. */
    @Test
    void onAClientTheServersOlderSizeDoesNotComeBack() throws Exception {
        var level = open();
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var memory = (sun.misc.Unsafe) unsafe.get(null);
        Body body = in(level);
        memory.putBoolean(level, memory.objectFieldOffset(Level.class.getDeclaredField("isClientSide")), true);
        LegacyEntitySizes.setSize(body, 0.5F, 0.8F);
        LegacyEntitySizes.afterEndOfTick(body);
        body.told = 0.5D;
        LegacyEntitySizes.endOfTick(body);
        LegacyEntitySizes.afterEndOfTick(body);
        body.refreshDimensions();
        assertEquals(1.8F, body.getBbHeight(), 1.0E-4F, "the mod stopped");
        body.tickCount += 200;
        body.refreshDimensions();
        assertEquals(0.9F, body.getBbHeight(), 1.0E-4F, "a size the server keeps counts again");
    }

    /** 1.7.10's player kept what was written. */
    @Test
    void anAbsoluteSizeStays() throws Exception {
        Body body = in(open());
        LegacyEntitySizes.setSize(body, 0.5F, 0.8F, true);
        LegacyEntitySizes.endOfTick(body);
        LegacyEntitySizes.afterEndOfTick(body);
        assertEquals(0.8F, body.getBbHeight(), 1.0E-4F);
    }
}
