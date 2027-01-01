package org.kylebeep.legacyconnector.core;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;

/**
 * An old mod's item used in the air in creative. From 1.4.7 to 1.20.1 the server gave the stack that came out of the use its size and wear back (1.7.10's
 * {@code ItemInWorldManager.tryUseItem}, 1.20.1's {@code ServerPlayerGameMode.useItem}), so a mod's item just counted itself down. The present game leaves that
 * to the item. Here it happens at the same place, after the size was compared: the client, which counted the item down, still gets the right one sent.
 * 1.12.2's items do it in their own adapter.
 *
 * @param held the version of 1.7.10 or older the item is from: its wear by that version's own number, else -1
 */
public record CreativeUse(int held) {
    /** What to give back after the use, or null where nothing is. */
    public static CreativeUse before(ServerPlayer player, ItemStack stack) {
        if (!player.isCreative() || stack.isEmpty()) return null;
        if (stack.getItem() instanceof LegacyItemHolder holder) {
            if (holder.legacyItem() == null || !knownFor(LegacyCallers.writtenFor(holder.legacyItem().getClass()))) return null;
            var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
            return view == null ? null : new CreativeUse(view.getItemDamage());
        }
        return LegacyCallers.hostedInPlace(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace()) ? new CreativeUse(-1) : null;
    }

    /** Beta and 1.2.5 are left as they are: their games were not read for this. */
    static boolean knownFor(String version) {
        return !version.startsWith("b") && !version.startsWith("1.2.");
    }

    /** The stack that came out of the use gets the size and the wear from before it, whatever it is. */
    public void giveBack(ItemStack out, int count, int damage) {
        if (out == ItemStack.EMPTY) return;
        out.setCount(count);
        if (held >= 0) {
            var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(out);
            if (view != null && view.isItemStackDamageable() && view.getItemDamage() != held) view.setItemDamage(held);
        } else if (out.isDamageableItem() && out.getDamageValue() != damage) {
            out.setDamageValue(damage);
        }
    }
}
