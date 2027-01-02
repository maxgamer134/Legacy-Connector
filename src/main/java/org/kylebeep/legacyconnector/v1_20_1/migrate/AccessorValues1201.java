package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * What a mod's accessor or invoker reached of a member 1.21.1 no longer has, from what the game keeps the value in now (rows of the
 * {@code mc-calls.tsv} tables; without a row such a call answers null or an empty collection and a write does nothing).
 */
public final class AccessorValues1201 {
    /** {@code SkinManager.textureManager} (1.20.1 field): the game keeps one texture manager, which 1.21.1's skin manager no longer holds. */
    public static net.minecraft.client.renderer.texture.TextureManager skinTextureManager(net.minecraft.client.resources.SkinManager skins) {
        return net.minecraft.client.Minecraft.getInstance().getTextureManager();
    }

    @SuppressWarnings("unchecked")
    private static <T> T read(Class<?> owner, Object instance, String field) {
        try {
            return (T) net.neoforged.fml.util.ObfuscationReflectionHelper.findField(owner, field).get(instance);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private AccessorValues1201() {}

    /** 1.16's {@code ServerWorld.entitiesByUuid}: the level's entities by id (1.17 keeps them in its entity manager). Read only. */
    public static Map<UUID, Entity> entitiesByUuid(ServerLevel level) {
        return new AbstractMap<>() {
            @Override
            public Entity get(Object key) {
                return key instanceof UUID id ? level.getEntity(id) : null;
            }

            @Override
            public boolean containsKey(Object key) {
                return get(key) != null;
            }

            @Override
            public Set<Map.Entry<UUID, Entity>> entrySet() {
                Map<UUID, Entity> now = new LinkedHashMap<>();
                for (Entity e : level.getAllEntities()) now.put(e.getUUID(), e);
                return java.util.Collections.unmodifiableMap(now).entrySet();
            }
        };
    }

    /** {@code Llama.setSwag(color)}, up to 1.20.4: the carpet the llama wears is its body armour item now; no color takes it off. */
    public static void setSwag(Llama llama, DyeColor color) {
        llama.setBodyArmorItem(color == null ? ItemStack.EMPTY
                : new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(color.getName() + "_carpet"))));
    }

    /** {@code PlayerInfo.skinModel = "slim" | "default"}, up to 1.20.1: the skins the info answers have that model from now on. */
    public static void setSkinModel(PlayerInfo info, String model) {
        try {
            Field field = ObfuscationReflectionHelper.findField(PlayerInfo.class, "skinLookup");
            @SuppressWarnings("unchecked")
            Supplier<PlayerSkin> skins = (Supplier<PlayerSkin>) field.get(info);
            if (skins instanceof Modelled before) skins = before.skins();
            field.set(info, new Modelled(skins, PlayerSkin.Model.byName(model)));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Legacy Connector: the skin model of a player cannot be set", e);
        }
    }

    private record Modelled(Supplier<PlayerSkin> skins, PlayerSkin.Model model) implements Supplier<PlayerSkin> {
        @Override
        public PlayerSkin get() {
            PlayerSkin skin = skins.get();
            return skin.model() == model ? skin : new PlayerSkin(skin.texture(), skin.textureUrl(), skin.capeTexture(), skin.elytraTexture(), model, skin.secure());
        }
    }

    /**
     * 1.16's {@code RenderType$State.textureState}: a render type without one texture holds an empty shard of another class now, where 1.16 had a
     * texture shard without a texture.
     */
    public static RenderStateShard.TextureStateShard textureState(RenderType.CompositeState state) {
        try {
            Object shard = ObfuscationReflectionHelper.findField(RenderType.CompositeState.class, "textureState").get(state);
            return shard instanceof RenderStateShard.TextureStateShard texture ? texture : ClientNoTexture.SHARD;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Legacy Connector: the texture of a render type cannot be read", e);
        }
    }

    /** Of its own, so that a dedicated server, which calls other helpers of this class, never loads it. */
    private static final class ClientNoTexture {
        static final RenderStateShard.TextureStateShard SHARD = new RenderStateShard.TextureStateShard(MissingTextureAtlasSprite.getLocation(), false, false) {
            @Override
            protected Optional<ResourceLocation> cutoutTexture() {
                return Optional.empty();
            }
        };
    }
}
