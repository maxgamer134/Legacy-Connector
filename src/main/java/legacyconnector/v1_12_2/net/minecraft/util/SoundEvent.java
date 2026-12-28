package legacyconnector.v1_12_2.net.minecraft.util;

import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;

/** A named sound; vanilla ones are wrappers over the modern events. */
public class SoundEvent extends IForgeRegistryEntry.Impl<SoundEvent> {
    public static final legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced<ResourceLocation, SoundEvent> REGISTRY =
            org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.view(org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.SOUND_EVENTS, null);

    private final ResourceLocation soundName;
    /** The modern sound event, when it is a vanilla one. */
    public net.minecraft.sounds.SoundEvent mcc$modern;

    public SoundEvent(ResourceLocation soundName) {
        this.soundName = soundName;
    }

    /**
     * 1.9 to 1.11.2: {@code SoundEvent.registerSound(String)}, private in the game (mods reached it by reflection or an access transformer) to add
     * their sounds by name. Forge backed {@link #REGISTRY} with its sound registry, so the sound was a registered one: registered in the sound
     * registry here (the active mod's namespace when the name has none), read back through {@link #REGISTRY}; a name already there is left alone.
     */
    public static void registerSound(String soundNameIn) {
        ResourceLocation name = soundNameIn.indexOf(':') >= 0 ? new ResourceLocation(soundNameIn)
                : new ResourceLocation(IForgeRegistryEntry.Impl.mcc$activeModId(), soundNameIn);
        var registry = org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.SOUND_EVENTS;
        if (registry.containsKey(name)) return;
        SoundEvent sound = new SoundEvent(name);
        sound.setRegistryName(name);
        registry.register(sound);
    }

    public ResourceLocation getSoundName() {
        return soundName;
    }

    /**
     * The modern event to play: the vanilla one, or for a mod sound an unregistered event of the mod's (modern) namespace, sent
     * to clients by name (the client plays it from the mod's sounds.json).
     */
    public net.minecraft.sounds.SoundEvent mcc$event() {
        var m = mcc$modern;
        if (m != null) return m;
        // a mod's own event over the name of a game sound, which may have another name today (entity.endermen.teleport)
        m = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.vanillaSound(soundName);
        if (m != null) return mcc$modern = m;
        // the client plays the sound's own name (SoundEvent.getSoundName); a mod may register it under another
        ResourceLocation name = soundName != null ? soundName : getRegistryName();
        if (name == null) return null;
        var id = net.minecraft.resources.Identifier.tryBuild(UnitIds1122.modernModId(name.getNamespace()),
                org.kylebeep.legacyconnector.core.Ids.normalizePath(name.getPath())); // as the keys of the mod's sounds.json ("aztec roar")
        if (id == null) return null;
        var registered = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getValue(id);
        m = registered != null ? registered : net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id);
        mcc$modern = m;
        if (getRegistryName() != null && (!getRegistryName().equals(soundName) || !id.getPath().equals(name.getPath()))) NAMED.put(m.location(), this);
        return m;
    }

    private static final java.util.Map<net.minecraft.resources.Identifier, SoundEvent> NAMED = new java.util.concurrent.ConcurrentHashMap<>();

    /** A mod's registered sound by the name it is played under, when that is not its registry name; else null. */
    public static SoundEvent mcc$named(net.minecraft.resources.Identifier played) {
        return NAMED.get(played);
    }
}
