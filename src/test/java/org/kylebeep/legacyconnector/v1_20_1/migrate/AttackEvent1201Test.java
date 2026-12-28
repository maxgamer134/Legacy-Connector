package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** Forge 1.20.1's attack event: posted by the game's own hurt methods, which a unit test has without the layer's mixins, so their part is asked directly. */
class AttackEvent1201Test {
    private static final String HURT = "(Lnet/minecraft/world/damagesource/DamageSource;F)Z";

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static <T extends LivingEntity> T blank(Class<T> type) throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) f.get(null)).allocateInstance(type));
    }

    @Test
    void aListenerHearsTheHitAsItCameAndCanStopIt() throws Exception {
        Field active = Forge1201Runtime.class.getDeclaredField("active");
        active.setAccessible(true);
        boolean before = active.getBoolean(null);
        Pig pig = blank(Pig.class);
        DamageSource source = new DamageSource(net.minecraft.core.Holder.direct(new net.minecraft.world.damagesource.DamageType("test", 0)));
        List<Float> heard = new ArrayList<>();
        Consumer<LivingAttackEvent> listener = e -> {
            if (e.getEntity() != pig || e.getSource() != source) return;
            heard.add(e.getAmount());
            if (e.getAmount() == 3) e.setCanceled(true);
        };
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener(LivingAttackEvent.class, listener);
        try {
            active.setBoolean(null, true);
            assertTrue(DamageHooks1201.attackGoesOn(pig, source, 1));
            assertTrue(DamageHooks1201.attackGoesOn(pig, source, 0), "a hit without damage is told too");
            assertFalse(DamageHooks1201.attackGoesOn(pig, source, 3));
            assertEquals(List.of(1F, 0F, 3F), heard);
            active.setBoolean(null, false);
            assertTrue(DamageHooks1201.attackGoesOn(pig, source, 3), "without a mod of these versions nobody is asked");
            assertEquals(3, heard.size());
        } finally {
            active.setBoolean(null, before);
            NeoForge.EVENT_BUS.unregister(listener);
        }
    }

    /** The mixins wait for these methods; a player's own hurt runs into the living entity's, which therefore leaves players out. */
    @Test
    void everyHurtTheEventIsPostedFromIsThere() throws Exception {
        for (Class<?> c : List.of(LivingEntity.class, Player.class, net.minecraft.client.player.LocalPlayer.class, net.minecraft.client.player.RemotePlayer.class)) {
            ClassNode n = new ClassNode();
            try (var in = c.getResourceAsStream("/" + c.getName().replace('.', '/') + ".class")) {
                new ClassReader(in).accept(n, ClassReader.SKIP_CODE);
            }
            assertEquals(1, n.methods.stream().filter(m -> m.name.equals("hurt") && m.desc.equals(HURT)).count(), c.getName());
        }
    }
}
