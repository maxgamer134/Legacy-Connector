package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.serialization.MapCodec;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Names 1.20.1 kept in the object and 1.21.1 only in the registry. The expected ones are the constants in the original's classes. */
class Names1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aGameEventSaysItsName() {
        assertEquals("entity_place", GameObjectCompat.gameEventName(GameEvent.ENTITY_PLACE.value()));
        assertEquals("", GameObjectCompat.gameEventName(new GameEvent(7)));
    }

    /** A condition of a mod, which has the old method. */
    public record Own(ResourceLocation id) implements ICondition {
        public ResourceLocation getID() {
            return id;
        }

        @Override
        public boolean test(IContext context) {
            return true;
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            throw new AssertionError("asked for the codec");
        }
    }

    @Test
    void aConditionSaysItsId() {
        var key = ResourceLocation.fromNamespaceAndPath("neoforge", "mod_loaded");
        if (!NeoForgeRegistries.CONDITION_SERIALIZERS.containsKey(key)) CraftingHelper.registerConditionCodec(key, ModLoadedCondition.CODEC);
        assertEquals("forge:mod_loaded", String.valueOf(GameObjectCompat.conditionId(new ModLoadedCondition("a"))));
        var own = ResourceLocation.fromNamespaceAndPath("lctest", "own");
        assertEquals(own, GameObjectCompat.conditionId(new Own(own)));
    }
}
