package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Calls of 1.20.1 mods whose answer differs from today's method of nearly the same name; expected values from the 1.20.1 client's and Forge 47.4.0's bytecode. */
class OwnHooks1201Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void aHeadIsLookedUpByItsOwnersName() {
        List<Runnable> gameThread = new ArrayList<>();
        List<String> asked = new ArrayList<>();
        List<GameProfile> got = new ArrayList<>();
        var answer = new CompletableFuture<Optional<GameProfile>>();
        GameProfile byName = Round6Compat.newGameProfile(null, "Someone");
        RoundCompat.updateGameprofile(byName, got::add, name -> {
            asked.add(name);
            return answer;
        }, gameThread::add);
        assertEquals(List.of("Someone"), asked);
        GameProfile full = skinned(new GameProfile(new UUID(1, 2), "Someone"));
        answer.complete(Optional.of(full));
        assertEquals(List.of(), got, "not on the thread that looked it up");
        gameThread.forEach(Runnable::run);
        assertEquals(List.of(full), got);
    }

    @Test
    void aProfileWithoutANameOrWithItsSkinComesBackAsItIs() {
        GameProfile nameless = new GameProfile(new UUID(1, 2), "");
        GameProfile full = skinned(new GameProfile(new UUID(1, 2), "Someone"));
        GameProfile unknown = new GameProfile(new UUID(3, 4), "Nobody");
        for (GameProfile profile : new GameProfile[] {null, nameless, full}) {
            GameProfile[] got = {unknown};
            RoundCompat.updateGameprofile(profile, p -> got[0] = p, name -> {
                throw new AssertionError("asked for " + name);
            }, Runnable::run);
            assertSame(profile, got[0]);
        }
        GameProfile[] got = {null};
        RoundCompat.updateGameprofile(unknown, p -> got[0] = p, name -> CompletableFuture.completedFuture(Optional.empty()), task -> {});
        assertSame(unknown, got[0]);
        got[0] = null;
        RoundCompat.updateGameprofile(unknown, p -> got[0] = p, name -> CompletableFuture.failedFuture(new IllegalStateException()), Runnable::run);
        assertSame(unknown, got[0]);
    }

    private static GameProfile skinned(GameProfile profile) {
        profile.getProperties().put("textures", new Property("textures", "x"));
        return profile;
    }

    @Test
    void onlyTheEntitysPartOfAStacksTagIsTheEntitys() {
        CompoundTag stack = new CompoundTag();
        stack.putInt("Damage", 3);
        assertNull(RoundCompat.entityTag(stack));
        assertNull(RoundCompat.entityTag(null));
        stack.putString("EntityTag", "no compound");
        assertNull(RoundCompat.entityTag(stack));
        CompoundTag entity = new CompoundTag();
        entity.putBoolean("Small", true);
        stack.put("EntityTag", entity);
        assertEquals(entity, RoundCompat.entityTag(stack));
    }

    @Test
    void aLongPotionHasTheNameOfItsKind() {
        assertEquals("item.minecraft.potion.effect.swiftness", MiddleCompat.potionName(Potions.LONG_SWIFTNESS.value(), "item.minecraft.potion.effect."));
        assertEquals("p.swiftness", MiddleCompat.potionName(Potions.STRONG_SWIFTNESS.value(), "p."));
        assertEquals("p.awkward", MiddleCompat.potionName(Potions.AWKWARD.value(), "p."));
    }

    @Test
    void aMobOnALeadIsNotLeashedAgain() throws ReflectiveOperationException {
        Mob cow = mob(EntityType.COW);
        Mob dolphin = mob(EntityType.DOLPHIN);
        for (Mob mob : new Mob[] {cow, dolphin}) {
            assertTrue(OverrideHooks1201.canBeLeashed(mob, null));
            assertTrue(OverrideHooks1201.superCanBeLeashed(mob, null));
            mob.setLeashedTo(mob(EntityType.PIG), false);
            assertTrue(mob.isLeashed());
        }
        assertFalse(OverrideHooks1201.canBeLeashed(cow, null));
        assertFalse(OverrideHooks1201.superCanBeLeashed(cow, null));
        assertTrue(OverrideHooks1201.canBeLeashed(dolphin, null));
        assertTrue(OverrideHooks1201.superCanBeLeashed(dolphin, null));
    }

    private static Mob mob(EntityType<? extends Mob> type) throws ReflectiveOperationException {
        return type.create(BlocksLevel.of(Map.of()).withWorldData());
    }
}
