package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A skull whose owner is known by name only is drawn with the owner's skin: 1.7.10 and 1.12.2 looked it up when the owner was set. */
class SkullOwnerSkinTest {
    private Object before;
    private int lookups;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static java.lang.reflect.Field names() throws ReflectiveOperationException {
        var f = SkullBlockEntity.class.getDeclaredField("profileCacheByName");
        f.setAccessible(true);
        return f;
    }

    @BeforeEach
    void sessionServer() throws ReflectiveOperationException {
        before = names().get(null);
        names().set(null, CacheBuilder.newBuilder().maximumSize(0).build(new CacheLoader<String, CompletableFuture<Optional<GameProfile>>>() {
            @Override
            public CompletableFuture<Optional<GameProfile>> load(String name) {
                lookups++;
                if (!name.equals("Somebody")) return CompletableFuture.completedFuture(Optional.empty());
                GameProfile found = new GameProfile(new UUID(1, 2), name);
                found.getProperties().put("textures", new Property("textures", "a skin"));
                return CompletableFuture.completedFuture(Optional.of(found));
            }
        }));
    }

    @AfterEach
    void after() throws ReflectiveOperationException {
        names().set(null, before);
    }

    private static GameProfile named(String name) {
        return org.kylebeep.legacyconnector.compat.jdk.GameProfileCompat.named(name);
    }

    private static void hasSkin(GameProfile profile) {
        assertEquals("Somebody", profile.getName());
        assertTrue(profile.getProperties().containsKey("textures"), "the skin");
    }

    @Test
    void in1710() {
        var skull = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull();
        skull.func_152106_a(named("Somebody"));
        hasSkin(skull.func_152108_a());
        skull.func_152106_a(null);
        assertNull(skull.func_152108_a());
        assertNull(skull.mcc$drawnProfile());

        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tag.setByte("SkullType", (byte) 3);
        tag.setString("ExtraType", "Somebody");
        var saved = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull();
        saved.readFromNBT(tag);
        hasSkin(saved.func_152108_a());
    }

    /** A client that was told the owner while the server was still asking. */
    @Test
    void theDrawnProfileIsCompletedOnce() {
        var owner = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        owner.setString("Name", "Somebody");
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tag.setByte("SkullType", (byte) 3);
        tag.setTag("Owner", owner);
        var skull = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySkull();
        skull.readFromNBT(tag);
        hasSkin(skull.mcc$drawnProfile());

        owner.setString("Name", "Nobody");
        skull.readFromNBT(tag);
        int asked = lookups;
        for (int frame = 0; frame < 5; frame++) assertEquals("Nobody", skull.mcc$drawnProfile().getName());
        assertEquals(asked + 1, lookups, "asked once, not in every frame");

        var old = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        var oldOwner = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        oldOwner.setString("Name", "Somebody");
        old.setByte("SkullType", (byte) 3);
        old.setTag("Owner", oldOwner);
        var late = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull();
        late.readFromNBT(old);
        hasSkin(late.mcc$drawnProfile());
    }
}
