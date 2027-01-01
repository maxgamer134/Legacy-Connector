#!/usr/bin/env python3
"""Builds the test mod of scenario throwfall1182: a Forge 1.18.2 jar, in SRG names, of our own code that makes two kinds of calls explosive mods make.

- ``lctestthrow:thrower``: an item whose use() throws a subclass of Snowball built with the (Level, LivingEntity) constructor (so the entity is a
  minecraft:snowball to the client): setOwner, setItem with the stack still in the hand, shootFromRotation, addFreshEntity, then the hand is emptied.
- ``LcThrow.blast(level, x, y, z)``: an Explosion with BlockInteraction.NONE, explode(), the states of getToBlow collected, each block removed, then one
  FallingBlockEntity subclass per state at the blast's position with random speed (its private blockState set by reflection, its own synced state and
  renderer), then a second explosion.

The class files are compiled against stand-ins of the game's and Forge's classes written here (names and descriptors only; they stay out of the jar).

    py -3 tools/dev/verify/gen_throw_mod.py <out dir>      (writes <out dir>/lctestthrow-1.0.jar; needs JDK 21's javac, JAVA_HOME or PATH)
"""
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile
import zlib


def stub(name, body="", kind="class", extends="", implements="", generics=""):
    """One stand-in source: name is a binary name such as net/minecraft/world/entity/Entity."""
    package, simple = name.rsplit("/", 1)
    head = "public %s %s%s" % (kind, simple, generics)
    if extends:
        head += " extends " + extends
    if implements:
        head += " implements " + implements
    return name + ".java", "package %s;\n%s {\n%s\n}\n" % (package.replace("/", "."), head, body)


N = "net.minecraft."
W = N + "world."
ENTITY, LEVEL, STACK, POS, STATE = W + "entity.Entity", W + "level.Level", W + "item.ItemStack", N + "core.BlockPos", W + "level.block.state.BlockState"
POSE, BUFFERS = "com.mojang.blaze3d.vertex.PoseStack", N + "client.renderer.MultiBufferSource"
ACCESSOR, SYNC = N + "network.syncher.EntityDataAccessor", N + "network.syncher.SynchedEntityData"

STUBS = dict([
    stub("net/minecraft/core/BlockPos"),
    stub("net/minecraft/resources/ResourceLocation", "public ResourceLocation(String a, String b) {}"),
    stub("net/minecraft/nbt/CompoundTag", "public void m_128379_(String k, boolean v) {}"),
    stub("net/minecraft/network/protocol/Packet", kind="interface", generics="<T>"),
    stub("net/minecraft/network/syncher/EntityDataSerializer", kind="interface", generics="<T>"),
    stub("net/minecraft/network/syncher/EntityDataSerializers", "public static final EntityDataSerializer<java.util.Optional<%s>> f_135034_ = null;" % STATE),
    stub("net/minecraft/network/syncher/EntityDataAccessor", generics="<T>"),
    stub("net/minecraft/network/syncher/SynchedEntityData",
         "public static <T> EntityDataAccessor<T> m_135353_(Class<? extends %s> c, EntityDataSerializer<T> s) { return null; }\n" % ENTITY
         + "public <T> void m_135372_(EntityDataAccessor<T> a, T v) {}\npublic <T> void m_135381_(EntityDataAccessor<T> a, T v) {}\n"
         + "public <T> T m_135370_(EntityDataAccessor<T> a) { return null; }"),
    stub("net/minecraft/world/phys/Vec2", "public float f_82470_, f_82471_;"),
    stub("net/minecraft/world/phys/Vec3", "public static final Vec3 f_82478_ = null;"),
    stub("net/minecraft/world/InteractionHand", "MAIN_HAND, OFF_HAND", kind="enum"),
    stub("net/minecraft/world/InteractionResultHolder", generics="<T>"),
    stub("net/minecraft/world/damagesource/DamageSource", "public static final DamageSource f_19318_ = null;"),
    stub("net/minecraft/world/entity/Entity",
         "public Entity(EntityType<?> t, %s l) {}\n" % LEVEL
         + "public final %s f_19804_ = null;\npublic boolean f_19850_;\npublic double f_19854_, f_19855_, f_19856_;\n" % SYNC
         + "public %s f_19853_;\n" % LEVEL
         + "public double m_20185_() { return 0; }\npublic double m_20186_() { return 0; }\npublic double m_20189_() { return 0; }\n"
         + "public float m_20206_() { return 0; }\npublic %sphys.Vec2 m_20155_() { return null; }\n" % W
         + "public %s m_142538_() { return null; }\npublic void m_6034_(double x, double y, double z) {}\n" % POS
         + "public void m_20256_(%sphys.Vec3 v) {}\npublic void m_20334_(double x, double y, double z) {}\n" % W
         + "protected void m_8097_() {}\npublic %sprotocol.Packet<?> m_5654_() { return null; }" % (N + "network.")),
    stub("net/minecraft/world/entity/LivingEntity",
         "public LivingEntity(EntityType<?> t, %s l) { super(t, l); }\n" % LEVEL
         + "public %s m_21120_(%sInteractionHand h) { return null; }\npublic void m_21008_(%sInteractionHand h, %s s) {}" % (STACK, W, W, STACK),
         extends="Entity"),
    stub("net/minecraft/world/entity/player/Player", "public Player() { super(null, null); }", extends=W + "entity.LivingEntity"),
    stub("net/minecraft/world/entity/MobCategory", "MISC", kind="enum"),
    stub("net/minecraft/world/entity/EntityType",
         "public static class Builder<T extends Entity> {\n"
         "public static <T extends Entity> Builder<T> m_20704_(EntityFactory<T> f, MobCategory c) { return null; }\n"
         "public Builder<T> m_20699_(float w, float h) { return this; }\npublic EntityType<T> m_20712_(String id) { return null; }\n}\n"
         "public interface EntityFactory<T extends Entity> { T m_20721_(EntityType<T> t, %s l); }" % LEVEL, generics="<T extends Entity>"),
    stub("net/minecraft/world/entity/projectile/Projectile",
         "public Projectile(%sentity.EntityType<?> t, %s l) { super(t, l); }\n" % (W, LEVEL)
         + "public void m_5602_(%s e) {}\npublic void m_37251_(%s e, float a, float b, float c, float d, float f) {}" % (ENTITY, ENTITY), extends=ENTITY),
    stub("net/minecraft/world/entity/projectile/ThrowableItemProjectile",
         "public ThrowableItemProjectile(%sentity.EntityType<?> t, %s l) { super(t, l); }\npublic void m_37446_(%s s) {}" % (W, LEVEL, STACK),
         extends="Projectile"),
    stub("net/minecraft/world/entity/projectile/Snowball",
         "public Snowball(%s l, %sentity.LivingEntity e) { super(null, l); }" % (LEVEL, W), extends="ThrowableItemProjectile"),
    stub("net/minecraft/world/entity/item/FallingBlockEntity",
         "public int f_31942_;\npublic FallingBlockEntity(%sentity.EntityType<?> t, %s l) { super(t, l); }\n" % (W, LEVEL)
         + "public %s m_31980_() { return null; }\npublic void m_31959_(%s p) {}" % (STATE, POS), extends=ENTITY),
    stub("net/minecraft/world/item/Item",
         "public static class Properties { public Properties m_41487_(int n) { return this; } }\npublic Item(Properties p) {}\n"
         "public %sInteractionResultHolder<ItemStack> m_7203_(%s l, %sentity.player.Player p, %sInteractionHand h) { return null; }" % (W, LEVEL, W, W)),
    stub("net/minecraft/world/item/ItemStack",
         "public static final ItemStack f_41583_ = null;\npublic %snbt.CompoundTag m_41784_() { return null; }" % N),
    stub("net/minecraft/world/level/Level",
         "public java.util.Random f_46441_;\npublic boolean f_46443_;\n"
         "public boolean m_7967_(%s e) { return true; }\npublic net.minecraft.world.level.block.state.BlockState m_8055_(%s p) { return null; }\n" % (ENTITY, POS)
         + "public boolean m_46597_(%s p, net.minecraft.world.level.block.state.BlockState s) { return true; }\n" % POS
         + "public Explosion m_46511_(%s e, double x, double y, double z, float r, Explosion.BlockInteraction i) { return null; }" % ENTITY),
    stub("net/minecraft/world/level/ExplosionDamageCalculator"),
    stub("net/minecraft/world/level/Explosion",
         "public enum BlockInteraction { NONE, BREAK, DESTROY }\n"
         "public Explosion(Level l, %s e, %sdamagesource.DamageSource s, ExplosionDamageCalculator c, double x, double y, double z, float r, boolean f, "
         "BlockInteraction i) {}\npublic void m_46061_() {}\npublic java.util.List<%s> m_46081_() { return null; }" % (ENTITY, W, POS)),
    stub("net/minecraft/world/level/block/Block", "public net.minecraft.world.level.block.state.BlockState m_49966_() { return null; }"),
    stub("net/minecraft/world/level/block/Blocks", "public static final Block f_50016_ = null;"),
    stub("net/minecraft/world/level/block/state/BlockState",
         "public %slevel.block.Block m_60734_() { return null; }\npublic void onBlockExploded(%s l, %s p, %slevel.Explosion e) {}" % (W, LEVEL, POS, W)),
    stub("com/mojang/blaze3d/vertex/PoseStack", "public void m_85836_() {}\npublic void m_85837_(double x, double y, double z) {}\npublic void m_85849_() {}"),
    stub("net/minecraft/client/renderer/MultiBufferSource", kind="interface"),
    stub("net/minecraft/client/renderer/texture/OverlayTexture", "public static int f_118083_;"),
    stub("net/minecraft/client/renderer/texture/TextureAtlas", "public static final %sresources.ResourceLocation f_118259_ = null;" % N),
    stub("net/minecraft/client/renderer/block/BlockRenderDispatcher",
         "public void renderSingleBlock(%s s, %s p, %s b, int l, int o, net.minecraftforge.client.model.data.IModelData d) {}" % (STATE, POSE, BUFFERS)),
    stub("net/minecraft/client/Minecraft",
         "public static Minecraft m_91087_() { return null; }\npublic net.minecraft.client.renderer.block.BlockRenderDispatcher m_91289_() { return null; }"),
    stub("net/minecraft/client/multiplayer/ClientLevel"),
    stub("net/minecraft/client/renderer/item/ItemPropertyFunction",
         "float m_141951_(%s s, %sclient.multiplayer.ClientLevel l, %sentity.LivingEntity e, int seed);" % (STACK, N, W), kind="interface"),
    stub("net/minecraft/client/renderer/item/ItemProperties",
         "public static void register(%sitem.Item i, %sresources.ResourceLocation n, ItemPropertyFunction f) {}" % (W, N)),
    stub("net/minecraft/client/renderer/entity/EntityRendererProvider",
         "public static class Context {}\n%sclient.renderer.entity.EntityRenderer<T> m_174009_(Context c);" % N,
         kind="interface", generics="<T extends %s>" % ENTITY),
    stub("net/minecraft/client/renderer/entity/EntityRenderer",
         "protected EntityRenderer(EntityRendererProvider.Context c) {}\npublic void m_7392_(T e, float y, float t, %s p, %s b, int l) {}\n" % (POSE, BUFFERS)
         + "public %sresources.ResourceLocation m_5478_(T e) { return null; }" % N, kind="abstract class", generics="<T extends %s>" % ENTITY),
    stub("net/minecraft/client/renderer/entity/EntityRenderers",
         "public static <T extends %s> void m_174036_(%sentity.EntityType<? extends T> t, EntityRendererProvider<T> p) {}" % (ENTITY, W)),
    stub("net/minecraftforge/client/model/data/IModelData", kind="interface"),
    stub("net/minecraftforge/client/model/data/EmptyModelData", "INSTANCE;", kind="enum", implements="IModelData"),
    stub("net/minecraftforge/event/ForgeEventFactory",
         "public static boolean onExplosionStart(%s l, %slevel.Explosion e) { return false; }" % (LEVEL, W)),
    stub("net/minecraftforge/network/NetworkHooks", "public static %snetwork.protocol.Packet<?> getEntitySpawningPacket(%s e) { return null; }" % (N, ENTITY)),
    stub("net/minecraftforge/eventbus/api/IEventBus", "<T> void addListener(java.util.function.Consumer<T> c);", kind="interface"),
    stub("net/minecraftforge/fml/event/lifecycle/FMLClientSetupEvent"),
    stub("net/minecraftforge/fml/javafmlmod/FMLJavaModLoadingContext",
         "public static FMLJavaModLoadingContext get() { return null; }\npublic net.minecraftforge.eventbus.api.IEventBus getModEventBus() { return null; }"),
    stub("net/minecraftforge/registries/RegistryObject", "public T get() { return null; }", generics="<T>"),
    stub("net/minecraftforge/registries/IForgeRegistry", kind="interface", generics="<V>"),
    stub("net/minecraftforge/registries/ForgeRegistries",
         "public static final IForgeRegistry<%sitem.Item> ITEMS = null;\npublic static final IForgeRegistry<%sentity.EntityType<?>> ENTITIES = null;" % (W, W)),
    stub("net/minecraftforge/registries/DeferredRegister",
         "public static <B> DeferredRegister<B> create(IForgeRegistry<B> r, String id) { return null; }\n"
         "public <I extends T> RegistryObject<I> register(String n, java.util.function.Supplier<? extends I> s) { return null; }\n"
         "public void register(net.minecraftforge.eventbus.api.IEventBus bus) {}", generics="<T>"),
    stub("net/minecraftforge/fml/common/Mod", "String value();", kind="@interface"),
])
STUBS["net/minecraftforge/fml/common/Mod.java"] = (
    "package net.minecraftforge.fml.common;\n@java.lang.annotation.Retention(java.lang.annotation.RetentionPolicy.RUNTIME)\n"
    "public @interface Mod { String value(); }\n")

SOURCES = {
    "lctest/throwing/LcThrow.java": """package lctest.throwing;

import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@net.minecraftforge.fml.common.Mod("lctestthrow")
public class LcThrow {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "lctestthrow");
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITIES, "lctestthrow");
    public static final RegistryObject<Item> THROWER = ITEMS.register("thrower", () -> new LcThrowerItem(new Item.Properties().m_41487_(1), 1.0F));
    public static final RegistryObject<Item> LOB = ITEMS.register("lob", () -> new LcThrowerItem(new Item.Properties().m_41487_(1), 0.4F));
    public static final RegistryObject<EntityType<LcFalling>> FALLING = ENTITIES.register("falling",
            () -> EntityType.Builder.<LcFalling>m_20704_(LcFalling::new, MobCategory.MISC).m_20699_(0.98F, 0.98F).m_20712_("lctestthrow:falling"));

    /** What the last blast did, for the scenario. */
    public static volatile String report = "none";

    public LcThrow() {
        ITEMS.register(FMLJavaModLoadingContext.get().getModEventBus());
        ENTITIES.register(FMLJavaModLoadingContext.get().getModEventBus());
        FMLJavaModLoadingContext.get().getModEventBus().addListener(this::client);
    }

    private void client(FMLClientSetupEvent event) {
        EntityRenderers.m_174036_(FALLING.get(), LcFallingRenderer::new);
        ItemProperties.register(THROWER.get(), new ResourceLocation("lctestthrow", "open"), new LcOpen());
    }

    public static void blast(Level level, double x, double y, double z) {
        java.util.List<BlockState> states = new java.util.ArrayList<>();
        Explosion explosion = new Explosion(level, null, DamageSource.f_19318_, null, x, y, z, 5.0F, false, Explosion.BlockInteraction.NONE);
        if (ForgeEventFactory.onExplosionStart(level, explosion)) {
            report = "cancelled";
            return;
        }
        explosion.m_46061_();
        for (int i = 0; i < explosion.m_46081_().size(); i++) {
            BlockPos at = explosion.m_46081_().get(i);
            states.add(level.m_8055_(at));
            level.m_8055_(at).onBlockExploded(level, at, explosion);
            level.m_46597_(at, Blocks.f_50016_.m_49966_());
        }
        int thrown = 0;
        for (int i = 0; i < states.size(); i++) {
            BlockState state = states.get(i);
            if (state.m_60734_() == Blocks.f_50016_) continue;
            LcFalling falling = new LcFalling(level, x, y, z, state);
            falling.f_31942_ = -190;
            float vx = level.f_46441_.nextFloat() * (level.f_46441_.nextBoolean() ? 1 : -1);
            float vy = level.f_46441_.nextFloat();
            float vz = level.f_46441_.nextFloat() * (level.f_46441_.nextBoolean() ? 1 : -1);
            falling.m_20334_(vx, vy, vz);
            level.m_7967_(falling);
            thrown++;
        }
        level.m_46511_(null, x, y + 0.0625D, z, 5.0F, Explosion.BlockInteraction.NONE);
        report = "blown " + states.size() + " thrown " + thrown;
    }
}
""",
    "lctest/throwing/LcThrowerItem.java": """package lctest.throwing;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class LcThrowerItem extends Item {
    private final float speed;

    public LcThrowerItem(Item.Properties properties, float speed) {
        super(properties);
        this.speed = speed;
    }

    public InteractionResultHolder<ItemStack> m_7203_(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.m_21120_(hand);
        stack.m_41784_().m_128379_("pulled", true);
        if (!level.f_46443_) {
            LcBall ball = new LcBall(level, player);
            ball.m_5602_(player);
            ball.m_37446_(stack);
            ball.m_37251_(player, player.m_20155_().f_82470_, player.m_20155_().f_82471_, 0.0F, speed, 0.0F);
            level.m_7967_(ball);
        }
        player.m_21008_(hand, ItemStack.f_41583_);
        return super.m_7203_(level, player, hand);
    }
}
""",
    "lctest/throwing/LcBall.java": """package lctest.throwing;

public class LcBall extends net.minecraft.world.entity.projectile.Snowball {
    public LcBall(net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity thrower) {
        super(level, thrower);
    }
}
""",
    "lctest/throwing/LcOpen.java": """package lctest.throwing;

public class LcOpen implements net.minecraft.client.renderer.item.ItemPropertyFunction {
    public float m_141951_(net.minecraft.world.item.ItemStack stack, net.minecraft.client.multiplayer.ClientLevel level,
            net.minecraft.world.entity.LivingEntity holder, int seed) {
        return 1.0F;
    }
}
""",
    "lctest/throwing/LcFalling.java": """package lctest.throwing;

import java.util.Optional;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

public class LcFalling extends FallingBlockEntity {
    private static final EntityDataAccessor<Optional<BlockState>> STATE = SynchedEntityData.m_135353_(LcFalling.class, EntityDataSerializers.f_135034_);

    public LcFalling(EntityType<LcFalling> type, Level level) {
        super(type, level);
    }

    public LcFalling(Level level, double x, double y, double z, BlockState state) {
        this(LcThrow.FALLING.get(), level);
        try {
            java.lang.reflect.Field field = FallingBlockEntity.class.getDeclaredFields()[1];
            field.setAccessible(true);
            field.set(this, state);
        } catch (Exception e) {
            e.printStackTrace();
        }
        f_19804_.m_135381_(STATE, Optional.ofNullable(state));
        f_19850_ = true;
        m_6034_(x, y + (1.0F - m_20206_()) / 2.0F, z);
        m_20256_(Vec3.f_82478_);
        f_19854_ = x;
        f_19855_ = y;
        f_19856_ = z;
        m_31959_(m_142538_());
    }

    protected void m_8097_() {
        super.m_8097_();
        f_19804_.m_135372_(STATE, Optional.empty());
    }

    public BlockState m_31980_() {
        return f_19804_.m_135370_(STATE).orElse(null);
    }

    public Packet<?> m_5654_() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
""",
    "lctest/throwing/LcFallingRenderer.java": """package lctest.throwing;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.EmptyModelData;

public class LcFallingRenderer extends EntityRenderer<LcFalling> {
    public LcFallingRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    public void m_7392_(LcFalling entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockState state = entity.m_31980_();
        if (state != null) {
            pose.m_85836_();
            pose.m_85837_(-0.5D, 0.0D, -0.5D);
            Minecraft.m_91087_().m_91289_().renderSingleBlock(state, pose, buffers, light, OverlayTexture.f_118083_, EmptyModelData.INSTANCE);
            pose.m_85849_();
        }
        super.m_7392_(entity, yaw, partial, pose, buffers, light);
    }

    public ResourceLocation m_5478_(LcFalling entity) {
        return TextureAtlas.f_118259_;
    }
}
""",
}

MODS_TOML = """modLoader="javafml"
loaderVersion="[40,)"
license="MIT"
[[mods]]
modId="lctestthrow"
version="1.0"
displayName="LC test: throws and blasts"
[[dependencies.lctestthrow]]
modId="minecraft"
mandatory=true
versionRange="[1.18.2,1.19)"
ordering="NONE"
side="BOTH"
"""


def png(r, g, b):
    rows = b"".join(b"\x00" + bytes((r, g, b, 255)) * 16 for _ in range(16))

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)

    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b"")


def model(texture, extra=""):
    return '{"parent": "minecraft:item/generated", "textures": {"layer0": "lctestthrow:items/%s"}%s}' % (texture, extra)


RESOURCES = {
    "META-INF/mods.toml": MODS_TOML.encode(),
    "pack.mcmeta": b'{"pack": {"pack_format": 8, "description": "lctestthrow"}}',
    # the thrower's override (a property of the mod's own) turns it from magenta to yellow; the lob stays cyan. Textures in items/, as older mods have them
    "assets/lctestthrow/models/item/thrower.json": model("magenta", ', "overrides": [{"predicate": {"lctestthrow:open": 1}, "model": "lctestthrow:item/thrower_open"}]').encode(),
    "assets/lctestthrow/models/item/thrower_open.json": model("yellow").encode(),
    "assets/lctestthrow/models/item/lob.json": model("cyan").encode(),
    "assets/lctestthrow/textures/items/magenta.png": png(255, 0, 255),
    "assets/lctestthrow/textures/items/yellow.png": png(255, 255, 0),
    "assets/lctestthrow/textures/items/cyan.png": png(0, 255, 255),
}


def javac():
    home = os.environ.get("JAVA_HOME")
    if home:
        for name in ("javac.exe", "javac"):
            path = os.path.join(home, "bin", name)
            if os.path.isfile(path):
                return path
    path = shutil.which("javac")
    if not path:
        sys.exit("javac not found: set JAVA_HOME to JDK 21")
    return path


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = os.path.abspath(sys.argv[1])
    work = tempfile.mkdtemp(prefix="lctestthrow-")
    try:
        src, classes = os.path.join(work, "src"), os.path.join(work, "classes")
        sources = dict(STUBS)
        sources.update(SOURCES)
        for rel, text in sources.items():
            path = os.path.join(src, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        subprocess.run([javac(), "--release", "17", "-proc:none", "-nowarn", "-d", classes] + [os.path.join(src, rel) for rel in sources], check=True)
        os.makedirs(out, exist_ok=True)
        jar = os.path.join(out, "lctestthrow-1.0.jar")
        with zipfile.ZipFile(jar, "w") as z:
            for name, data in RESOURCES.items():
                z.writestr(name, data)
            folder = os.path.join(classes, "lctest", "throwing")
            for name in sorted(os.listdir(folder)):  # the stand-ins stay out: the game has these classes
                z.write(os.path.join(folder, name), "lctest/throwing/" + name)
        print(jar)
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main()
