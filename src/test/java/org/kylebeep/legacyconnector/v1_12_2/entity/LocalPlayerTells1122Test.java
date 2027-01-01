package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The client's own player tells the server what a mod lets it do: the original sent a packet for a swing of the arm and for a dropped item. */
class LocalPlayerTells1122Test {
    static final List<String> DONE = new ArrayList<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Made without its constructor. The game's {@code swing(hand)} and {@code drop(all)} send the packet; {@code swing(hand, self)} only moves the arm. */
    static class Local extends LocalPlayer {
        Local() {
            super(null, null, null, null, null, false, false);
        }

        @Override
        public void swing(InteractionHand hand) {
            DONE.add("swing " + hand);
        }

        @Override
        public void swing(InteractionHand hand, boolean self) {
            DONE.add("arm only " + hand);
        }

        @Override
        public boolean drop(boolean all) {
            DONE.add("drop " + all);
            return true;
        }
    }

    private static EntityPlayerSP player() throws ReflectiveOperationException {
        EntityPlayerSP legacy = Allocated.of(EntityPlayerSP.class);
        Allocated.set(legacy, Entity.class, "mcc$entity", Allocated.of(Local.class));
        DONE.clear();
        return legacy;
    }

    @Test
    void theServerHearsOfTheSwing() throws ReflectiveOperationException {
        player().swingArm(legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND);
        assertEquals(List.of("swing OFF_HAND"), DONE);
    }

    @Test
    void theServerIsAskedToDropTheItem() throws ReflectiveOperationException {
        var player = player();
        assertNull(player.dropItem(false), "the server makes the entity");
        assertNull(player.dropItem(true));
        assertEquals(List.of("drop false", "drop true"), DONE);
    }
}
