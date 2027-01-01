package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.Map;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testentries.OwnWearItem1201;

/** The game's wear with the layer's mixin in it (the class path starts with the mixed class); prints {@code wear=answer}. */
public final class BreakConsumer1201Run {
    private BreakConsumer1201Run() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        GameForTests.living();
        BlocksLevel level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        Player player = AServerPlayer.source(level);
        Item own = Allocated.of(OwnWearItem1201.class);
        Allocated.set(own, Item.class, "components", DataComponentMap.builder().set(DataComponents.MAX_DAMAGE, 5).set(DataComponents.DAMAGE, 0)
                .set(DataComponents.MAX_STACK_SIZE, 1).build());
        ItemStack stack = new ItemStack(own);
        String answer;
        try {
            Item[] told = new Item[1];
            stack.hurtAndBreak(1, level, player, item -> told[0] = item);
            answer = told[0] == own ? "told the item" : "told " + told[0];
            stack.hurtAndBreak(1, player, EquipmentSlot.CHEST);
            java.util.List<Item> all = new java.util.ArrayList<>();
            stack.hurtAndBreak(2, level, player, all::add);
            answer += ", emptied " + stack.isEmpty() + " told " + all.size() + (all.contains(own) ? " its item" : " not its item");
        } catch (ClassCastException e) {
            answer = "ClassCastException";
        }
        System.out.println("wear=" + answer);
    }
}
