package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Items1165;

/** A mod's own call of {@code onUsingTick} reaches that method alone, not {@code onUseTick}; any other item has Forge's empty default. */
class UsingTickCalls1192Test {
    static final List<String> SEEN = new ArrayList<>();

    public static class Used extends Item implements UsingTick1192 {
        Used() {
            super(new Properties());
        }

        @Override
        public void onUsingTick(ItemStack stack, LivingEntity entity, int count) {
            SEEN.add("using " + count);
        }

        @Override
        public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int count) {
            SEEN.add("use " + count);
        }
    }

    @Test
    void aCallOfTheUsingTickIsNotAUseTick() throws ReflectiveOperationException {
        GameForTests.boot();
        var items = OpenItemRegistry.open();
        try {
            Item used = new Used();
            ItemStack stack = new ItemStack(used);
            Items1165.usingTick(stack, null, 7);
            Items1165.usingTick(used, stack, null, 6);
            LinkGaps1192.usingTick(used, stack, null, 5);
            LinkGaps1192.usingTick(Items.CROSSBOW, new ItemStack(Items.CROSSBOW), null, 4);
            assertEquals(List.of("using 7", "using 6", "using 5"), SEEN);
        } finally {
            items.restore();
        }
    }
}
