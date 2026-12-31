package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The music disc of 1.16.5 to 1.20.1: what its constructor and {@code useOn} were. */
class LegacyRecordItem1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static LegacyRecordItem disc(Item.Properties properties) throws ReflectiveOperationException {
        Field frozen = MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        Field intrusive = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
        boolean wasFrozen = frozen.getBoolean(BuiltInRegistries.ITEM);
        Object before = intrusive.get(BuiltInRegistries.ITEM);
        frozen.setBoolean(BuiltInRegistries.ITEM, false);
        intrusive.set(BuiltInRegistries.ITEM, new IdentityHashMap<>());
        try {
            return new LegacyRecordItem(5, SoundEvents.ANVIL_LAND, properties, 10);
        } finally {
            intrusive.set(BuiltInRegistries.ITEM, before);
            frozen.setBoolean(BuiltInRegistries.ITEM, wasFrozen);
        }
    }

    /** 1.20.1's constructor hands the mod's properties on as they are; its own discs asked for a stack of one themselves. */
    @Test
    void theStackSizeIsTheMods() throws Exception {
        assertEquals(64, disc(new Item.Properties()).getDefaultMaxStackSize());
        assertEquals(16, disc(new Item.Properties().stacksTo(16)).getDefaultMaxStackSize());
        assertEquals(1, disc(new Item.Properties().stacksTo(1)).getDefaultMaxStackSize());
    }

    /** Mods override it and hook it: it has to be the disc's own method, with the disc in charge of the jukebox. */
    @Test
    void theDiscPutsItselfIntoTheJukebox() throws Exception {
        assertEquals(LegacyRecordItem.class, LegacyRecordItem.class.getMethod("useOn", UseOnContext.class).getDeclaringClass());
    }

    /** The game's own disc, a plain item, as the disc a mod's hook expects: its song's values, the item's name, and the very method that takes the hook. */
    @Test
    void theGamesOwnDiscAnswersAsOne() throws Exception {
        var item = net.minecraft.world.item.Items.MUSIC_DISC_13;
        assertEquals(Item.class, item.getClass(), "still a plain item");
        var song = new net.minecraft.world.item.JukeboxSong(SoundEvents.MUSIC_DISC_13, net.minecraft.network.chat.Component.literal("C418 - 13"), 178, 1);
        LegacyRecordItem disc = GameDisc1201.of(item, song);
        assertEquals(SoundEvents.MUSIC_DISC_13.value(), disc.getSound());
        assertEquals(178 * 20, disc.getLengthInTicks());
        assertEquals(1, disc.getAnalogOutput());
        assertEquals("C418 - 13", disc.getDisplayName().getString());
        assertEquals(item, disc.asItem());
        assertEquals(item.getDescriptionId(), disc.getDescriptionId());
        assertEquals(1, disc.components().get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE));
        assertEquals(LegacyRecordItem.class, GameDisc1201.class.getMethod("useOn", UseOnContext.class).getDeclaringClass());
    }
}
