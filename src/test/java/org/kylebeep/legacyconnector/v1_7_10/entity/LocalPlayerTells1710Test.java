package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The client's own player tells the server what a mod lets it do: the original sent a packet for a swing of the arm and for a dropped item. */
class LocalPlayerTells1710Test {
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

    private static EntityClientPlayerMP player() throws ReflectiveOperationException {
        EntityClientPlayerMP legacy = Allocated.of(EntityClientPlayerMP.class);
        Allocated.set(legacy, Entity.class, "mcc$entity", Allocated.of(Local.class));
        DONE.clear();
        return legacy;
    }

    @Test
    void theServerHearsOfTheSwing() throws ReflectiveOperationException {
        player().swingItem();
        assertEquals(List.of("swing MAIN_HAND"), DONE);
    }

    @Test
    void theServerIsAskedToDropTheItem() throws ReflectiveOperationException {
        var player = player();
        assertNull(player.dropOneItem(false), "the server makes the entity");
        assertNull(player.dropOneItem(true));
        assertEquals(List.of("drop false", "drop true"), DONE);
    }
}
