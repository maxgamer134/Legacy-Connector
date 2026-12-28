package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Forge 1.18.2's missing mappings event is the 1.20.1 one seen per mod: its mappings act on the 1.20.1 mappings the snapshot step reads back. */
class MissingMappingsPost1182Test {
    private static Identifier rl(String s) {
        return Identifier.parse(s);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static MissingMappingsEvent event(MissingMappingsEvent.Mapping<?>... missed) {
        return new MissingMappingsEvent((ResourceKey) ResourceKey.createRegistryKey(rl("minecraft:block")), null, List.of(missed));
    }

    @Test
    void actionsTakenOnThe1182MappingsReachThe1201Ones() {
        MissingMappingsEvent.Mapping<Object> a = new MissingMappingsEvent.Mapping<>(null, null, rl("oldmod:ore"), 7);
        MissingMappingsEvent.Mapping<Object> b = new MissingMappingsEvent.Mapping<>(null, null, rl("oldmod:lamp"), 8);
        MissingMappingsEvent.Mapping<Object> c = new MissingMappingsEvent.Mapping<>(null, null, rl("othermod:pipe"), 9);
        MissingMappings1182<?> legacy = MissingMappings1182.of(event(a, b, c), String.class);

        assertSame(String.class, legacy.getGenericType());
        assertEquals(rl("minecraft:block"), legacy.getName());
        assertEquals(3, legacy.getAllMappings().size());
        List<? extends MissingMappings1182.Mapping<?>> own = legacy.getMappings("oldmod");
        assertEquals(2, own.size());
        assertEquals(rl("oldmod:ore"), own.get(0).key);
        assertEquals(7, own.get(0).id);

        own.get(0).ignore();
        own.get(1).fail();
        assertEquals(MissingMappingsEvent.Action.IGNORE, a.getAction());
        assertEquals(MissingMappingsEvent.Action.FAIL, b.getAction());
        assertEquals(MissingMappingsEvent.Action.DEFAULT, c.getAction());
        assertEquals(MissingMappings1182.Action.FAIL, own.get(1).getAction());
        // an action taken on the 1.20.1 side (a 1.20.1 mod's listener ran first) shows on the 1.18.2 view
        c.warn();
        assertEquals(MissingMappings1182.Action.WARN, legacy.getMappings("othermod").get(0).getAction());
    }

    @Test
    void aRegistryWithoutATypeGivesAnObjectEventAndNoMod() {
        MissingMappings1182<?> legacy = MissingMappings1182.of(event(), null);
        assertSame(Object.class, legacy.getGenericType());
        assertEquals(0, legacy.getAllMappings().size());
        assertEquals(0, legacy.getMappings((String) null).size());
    }
}
