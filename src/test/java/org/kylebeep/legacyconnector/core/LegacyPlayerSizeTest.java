package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The client's own player with a size a 1.7.10 mod gave it: taken back before the server's word arrives, and sneaking. */
class LegacyPlayerSizeTest {
    private static sun.misc.Unsafe unsafe;
    private static Level client;

    /** What the server sent of the player's size. */
    private static final class Sent extends AttributeMap {
        double eye = 1.0;

        Sent() {
            super(AttributeSupplier.builder().build());
        }

        @Override
        public boolean hasAttribute(Holder<Attribute> attribute) {
            return true;
        }

        @Override
        public boolean hasModifier(Holder<Attribute> attribute, ResourceLocation id) {
            return attribute == SizeAttributes.EYE_HEIGHT && eye != 1.0 && id.getPath().endsWith("absolute");
        }

        @Override
        public double getValue(Holder<Attribute> attribute) {
            return attribute == SizeAttributes.EYE_HEIGHT ? eye : 1.0;
        }
    }

    /** A player made without its constructor: it answers what sizes ask, as the game does. */
    private static final class Body extends Player {
        Sent sent;
        Pose pose;
        float eye;

        private Body() {
            super(null, null, 0.0F, null);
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
        public Level level() {
            return client;
        }

        @Override
        public AttributeMap getAttributes() {
            return sent;
        }

        @Override
        public Pose getPose() {
            return pose;
        }

        @Override
        public void refreshDimensions() {
            EntityDimensions now = getDimensions(pose);
            var event = new EntityEvent.Size(this, pose, now, now);
            LegacyEntitySizes.onEntitySize(event);
            eye = event.getNewSize().eyeHeight();
            try {
                Field dimensions = Entity.class.getDeclaredField("dimensions"), height = Entity.class.getDeclaredField("eyeHeight");
                dimensions.setAccessible(true);
                height.setAccessible(true);
                dimensions.set(this, event.getNewSize());
                height.setFloat(this, eye);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        unsafe = (sun.misc.Unsafe) field.get(null);
        client = (Level) unsafe.allocateInstance(net.minecraft.client.multiplayer.ClientLevel.class);
        unsafe.putBoolean(client, unsafe.objectFieldOffset(Level.class.getDeclaredField("isClientSide")), true);
    }

    private static Body player() throws Exception {
        Body body = (Body) unsafe.allocateInstance(Body.class);
        body.sent = new Sent();
        body.pose = Pose.STANDING;
        body.refreshDimensions();
        return body;
    }

    /** The server's answer: its attribute changes, and the game asks for the dimensions anew. */
    private static void server(Body body, float eye) {
        body.sent.eye = SizeAttributes.factor(eye, 1.62F);
        body.refreshDimensions();
    }

    @Test
    void aSizeTakenBackDoesNotFallToTheServersOlderOne() throws Exception {
        Body body = player();
        float[] growing = {0.10F, 0.53F, 0.97F, 1.40F};
        for (int i = 0; i < growing.length; i++) {
            LegacyEntitySizes.setEyeHeight(body, growing[i], true);
            server(body, growing[Math.max(0, i - 2)]);
            assertEquals(growing[i], body.eye, 1.0E-4F, "its own size");
            body.tickCount++;
        }
        LegacyEntitySizes.setEyeHeight(body, 1.62F, true);
        assertEquals(1.62F, body.eye, 1.0E-4F, "taken back");
        for (float late : new float[] {0.97F, 1.40F, 1.62F}) {
            server(body, late);
            body.tickCount++;
            LegacyEntitySizes.setEyeHeight(body, 1.62F, true); // the mod writes it every tick
            assertEquals(1.62F, body.eye, 1.0E-4F, "while the server sends " + late);
        }
        server(body, 0.8F);
        assertEquals(0.8F, body.eye, 1.0E-4F, "a size only the server gives counts again");
    }

    @Test
    void aServerThatKeepsItsSizeWinsInTheEnd() throws Exception {
        Body body = player();
        LegacyEntitySizes.setEyeHeight(body, 0.8F, true);
        server(body, 0.8F);
        LegacyEntitySizes.setEyeHeight(body, 1.62F, true);
        assertEquals(1.62F, body.eye, 1.0E-4F);
        body.tickCount += 200;
        LegacyEntitySizes.setEyeHeight(body, 1.62F, true);
        assertEquals(0.8F, body.eye, 1.0E-4F);
    }

    /** 1.7.10: posY = feet + yOffset - ySize, and ySize is 0.08 while sneaking, for a giant as for a dwarf. */
    @Test
    void sneakingLowersTheEyeOfASizedPlayerAsIn1710() throws Exception {
        for (float eye : new float[] {1.49F, 2.268F}) {
            Body body = player();
            LegacyEntitySizes.setHeight(body, eye / 0.9F, true);
            LegacyEntitySizes.setEyeHeight(body, eye, true);
            assertEquals(eye, body.eye, 1.0E-4F);
            body.pose = Pose.CROUCHING;
            body.refreshDimensions();
            assertEquals(eye - 0.08F, body.eye, 1.0E-4F);
            assertEquals(eye, LegacyEntitySizes.standingEye(body), 1.0E-4F, "what a hook of the sneaking drop counts from");
        }
        Body own = player();
        own.pose = Pose.CROUCHING;
        own.refreshDimensions();
        assertEquals(1.27F, own.eye, 1.0E-4F, "without a mod's size the game's own");
        assertEquals(1.62F, LegacyEntitySizes.standingEye(own), 1.0E-4F);
    }
}
