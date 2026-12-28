package org.kylebeep.legacyconnector.core.client;

import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.kylebeep.legacyconnector.core.entity.LegacyProfessions;

/**
 * Villagers in the profession skin of a legacy mod drawn without the modern model's hat in the base pass. The villager model had no hat up to 1.12.2, so the
 * skin's hat area is left transparent ({@link LegacyProfessions}); the base villager texture under it may draw a hat there (Programmer Art's
 * is a green hood), which showed through. The profession layer shows the hat part again for its own pass, where the skin is transparent.
 */
public final class LegacyVillagerHat {
    private static boolean registered;

    private LegacyVillagerHat() {}

    /** Called by every platform whose mods add professions; the first call counts. */
    public static synchronized void register(IEventBus bus) {
        if (registered) return;
        registered = true;
        bus.addListener(LegacyVillagerHat::onRender);
    }

    private static void onRender(RenderLivingEvent.Pre<?, ?> e) {
        if (!(e.getEntity() instanceof Villager villager) || !(e.getRenderer().getModel() instanceof VillagerModel<?> model)) return;
        if (!model.getHead().hasChild("hat")) return;
        // vanilla draws the base pass with the hat shown (the profession layer of the villager drawn before left it so)
        model.getHead().getChild("hat").visible = !LegacyProfessions.wearsLegacySkin(villager.getVillagerData().getProfession());
    }
}
