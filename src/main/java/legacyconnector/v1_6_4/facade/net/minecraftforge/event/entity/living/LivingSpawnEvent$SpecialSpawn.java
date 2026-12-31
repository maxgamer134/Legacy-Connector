package legacyconnector.v1_6_4.facade.net.minecraftforge.event.entity.living;

/** Facade of the 1.7.10 shim's {@code LivingSpawnEvent.SpecialSpawn} for Forge 4 (Minecraft 1.3): a handler that set the mob up itself said so with a flag of the event's own; Forge 6 made the event cancelable instead. See {@code Hierarchy.facadeOf}. Never instantiated. */
public final class LivingSpawnEvent$SpecialSpawn {
    private LivingSpawnEvent$SpecialSpawn() {}

    public static void setHandeled(legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent.SpecialSpawn self) {
        self.setCanceled(true);
    }

    public static boolean isHandeled(legacyconnector.v1_7_10.net.minecraftforge.event.entity.living.LivingSpawnEvent.SpecialSpawn self) {
        return self.isCanceled();
    }
}
