package org.kylebeep.legacyconnector.core;

import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;

/** An expiring item an old handler kept by cancelling Forge's event. */
public final class ItemExpiry {
    private ItemExpiry() {}

    /**
     * Old Forge kept a cancelled item whatever extra life it was given, and asked again on the next tick if that was none. The game removes an item whose
     * age still reaches its life, so it gets at least what lets it live one tick. The game adds to the lifespan it read before the handlers, Forge added
     * to the one they left: what they raised it by counts as well.
     *
     * @param before the item's lifespan before the old handlers were asked
     */
    public static void keep(ItemExpireEvent event, int extraLife, int before) {
        var item = event.getEntity();
        if (item.getAge() >= Short.MAX_VALUE - 1) { // its age has nowhere to go: Forge's went past the end of its numbers, which means without end
            item.setUnlimitedLifetime();
            return;
        }
        event.addExtraLife(needed((long) extraLife + item.lifespan - before, item.getAge(), before, event.getExtraLife()));
    }

    /** What handlers of a 1.13 to 1.20.1 mod said about an event: whether it is cancelled, the extra life they see, and what they have been given of it. */
    private static final class Said {
        boolean canceled;
        int extraLife;
        int given;
        int before;
    }

    private static final java.util.Map<ItemExpireEvent, Said> SAID = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Forge's event could be cancelled, began with the item's own lifespan as its extra life, and used that only when it was cancelled. */
    private static Said said(ItemExpireEvent event) {
        return SAID.computeIfAbsent(event, e -> {
            var said = new Said();
            var item = e.getEntity();
            said.before = item.lifespan;
            said.extraLife = item.getItem().isEmpty() ? 6000 : item.getItem().getEntityLifespan(item.level());
            return said;
        });
    }

    public static boolean canceled(ItemExpireEvent event) {
        var said = SAID.get(event);
        return said != null && said.canceled;
    }

    public static void setCanceled(ItemExpireEvent event, boolean canceled) {
        var said = said(event);
        said.canceled = canceled;
        settle(event, said);
    }

    public static int extraLife(ItemExpireEvent event) {
        return said(event).extraLife;
    }

    public static void setExtraLife(ItemExpireEvent event, int extraLife) {
        var said = said(event);
        said.extraLife = extraLife;
        if (said.canceled) settle(event, said);
    }

    private static void settle(ItemExpireEvent event, Said said) {
        event.addExtraLife(-said.given); // what other mods' handlers gave stays
        int others = event.getExtraLife();
        if (said.canceled && said.extraLife >= 0) keep(event, said.extraLife, said.before); // Forge's hook answered the life, and one below 0 is "gone"
        said.given = event.getExtraLife() - others;
    }

    static int needed(long extraLife, int age, int lifespan, int given) {
        return (int) Math.min(Short.MAX_VALUE, Math.max(extraLife, age - lifespan - given + 1)); // a life longer than an age can count is all there is
    }
}
