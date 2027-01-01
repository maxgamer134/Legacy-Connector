package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.culling.ICamera;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyEntityRenderer1122;
import org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122;

/**
 * 1.12.2 {@code RenderManager}: the legacy entity renderers by entity class. Mod renderers come from the factories registered with
 * {@code RenderingRegistry} (created on first use, as Forge created them when the manager was built); entities without a legacy
 * renderer that stand for modern entities (vanilla mobs, a mod's {@code new EntityItem(...)} drawn on a pedestal) are drawn by the
 * modern entity renderer at the legacy matrix. The view fields (camera position and angles, viewer, world) are refreshed from the
 * modern camera before legacy renderers run.
 */
public class RenderManager {
    private static RenderManager instance;

    static {
        // the world was left: until the next frame in a world nothing of it is held
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            RenderManager manager = instance;
            if (manager == null) return;
            manager.world = null;
            manager.renderViewEntity = null;
            manager.pointedEntity = null;
        });
    }

    public final Map<Class<? extends Entity>, Render<? extends Entity>> entityRenderMap = new RenderMap();

    /**
     * The renderer map mods read: a vanilla class without a registered renderer answers the layer's port of the vanilla renderer of that class
     * or its closest vanilla superclass, as 1.12's map held every vanilla renderer ({@code entityRenderMap.get(EntityWolf.class).addLayer(...)}:
     * Wolf Armor and Storage; {@code entityRenderMap.get(deadMob.getClass())}: Techguns' gore binds the mob's texture and copies its model).
     * A mod that goes through the map finds every vanilla renderer in it ({@link #mcc$fill}). Views of vanilla entities are still drawn by the modern
     * renderer ({@link #getEntityRenderObject}), unless a mod put its own in the place of the port ({@link #mcc$replacement}).
     */
    private final class RenderMap extends HashMap<Class<? extends Entity>, Render<? extends Entity>> {
        @Override
        public Render<? extends Entity> get(Object key) {
            mcc$loadFactories();
            Render<? extends Entity> r = super.get(key);
            if (r == null && key instanceof Class<?> c && !super.containsKey(c)) {
                r = mcc$vanillaExact(c);
                if (r == null && c.getName().startsWith("legacyconnector.v1_12_2.net.minecraft.")) r = mcc$vanilla(c);
            }
            return r;
        }

        // Forge's manager populated factory renderers before mods could enumerate its map.
        // Populate before handing out a live view, not from the getter during its iteration.
        @Override public Set<Class<? extends Entity>> keySet() { mcc$fill(); return super.keySet(); }
        @Override public java.util.Collection<Render<? extends Entity>> values() { mcc$fill(); return super.values(); }
        // an entry's value may be set through it, which the map does not see: from now on the entries are compared when a mob is drawn
        @Override public Set<Map.Entry<Class<? extends Entity>, Render<? extends Entity>>> entrySet() { mcc$fill(); mcc$changed = true; return super.entrySet(); }
        @Override public boolean containsKey(Object key) { mcc$fill(); return super.containsKey(key); }
        @Override public int size() { mcc$fill(); return super.size(); }
        @Override public boolean isEmpty() { mcc$fill(); return super.isEmpty(); }
        @Override public boolean containsValue(Object value) { mcc$fill(); return super.containsValue(value); }
        @Override public void forEach(java.util.function.BiConsumer<? super Class<? extends Entity>, ? super Render<? extends Entity>> with) {
            mcc$fill();
            super.forEach(with);
        }

        /** Factories first: 1.12.2 had asked them when the map was made, so what a mod puts in itself comes after them. */
        @Override public Render<? extends Entity> put(Class<? extends Entity> key, Render<? extends Entity> value) {
            Render<? extends Entity> before = get(key);
            keep(key, value);
            return before;
        }
        @Override public void putAll(Map<? extends Class<? extends Entity>, ? extends Render<? extends Entity>> all) { all.forEach(this::put); }
        @Override public Render<? extends Entity> putIfAbsent(Class<? extends Entity> key, Render<? extends Entity> value) {
            Render<? extends Entity> before = get(key);
            if (before == null) keep(key, value);
            return before;
        }
        @Override public Render<? extends Entity> replace(Class<? extends Entity> key, Render<? extends Entity> value) {
            return containsKey(key) ? put(key, value) : null;
        }
        @Override public void replaceAll(java.util.function.BiFunction<? super Class<? extends Entity>, ? super Render<? extends Entity>, ? extends Render<? extends Entity>> by) {
            mcc$fill();
            mcc$changed = true;
            super.replaceAll(by);
        }

        /** Stores without looking anything up. */
        void keep(Class<? extends Entity> key, Render<? extends Entity> value) {
            super.put(key, value);
            if (org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122.isVanilla(key)) mcc$changed = true;
        }

        void port(Class<? extends Entity> key, Render<? extends Entity> value) {
            super.putIfAbsent(key, value);
        }

        Render<? extends Entity> raw(Object key) {
            return super.get(key);
        }
    }

    /** Whether a mod may have put a renderer of its own in the place of a vanilla mob's; until then drawing asks nothing. */
    private static volatile boolean mcc$changed;
    /** The layer's ports of the vanilla renderers: an entry holding one of these is no mod's. */
    private Set<Object> mcc$ports;
    private boolean mcc$filled;

    /** Every renderer 1.12.2's constructor put into the map, before a mod goes through it; what a mod put there already stays. */
    @SuppressWarnings("unchecked")
    private void mcc$fill() {
        mcc$loadFactories();
        if (mcc$filled) return;
        mcc$filled = true;
        RenderMap map = (RenderMap) entityRenderMap;
        mcc$vanilla(Entity.class);
        mcc$vanillaRenderers.forEach((cls, render) -> {
            // the port of the skeletons' common class serves the subclasses mods make; the map had the skeleton itself
            if (cls != legacyconnector.v1_12_2.net.minecraft.entity.monster.AbstractSkeleton.class) map.port((Class<? extends Entity>) cls, render);
        });
        map.port(Entity.class, mcc$placeholder);
    }

    /** Whether any vanilla mob's renderer can have been replaced. */
    public static boolean mcc$mayReplace() {
        return mcc$changed;
    }

    /** The renderer a mod put in the place of the vanilla one of exactly this vanilla class, or null. */
    public Render<? extends Entity> mcc$replacement(Class<?> vanillaClass) {
        if (vanillaClass == null) return null;
        mcc$loadFactories();
        Render<? extends Entity> render = ((RenderMap) entityRenderMap).raw(vanillaClass);
        return render == null || mcc$isPort(render) ? null : render;
    }

    private boolean mcc$isPort(Render<? extends Entity> render) {
        return render == mcc$item || render == mcc$placeholder || mcc$ports != null && mcc$ports.contains(render);
    }

    private final Map<String, RenderPlayer> skinMap = new HashMap<>();
    /** The players' renderers the constructor made ({@link #mcc$ownPlayerRenderer}). */
    private final Set<Object> mcc$ownPlayers = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final Render<? extends Entity> mcc$item;
    private final RenderPlayer playerRenderer;
    private FontRenderer textRenderer;
    public double renderPosX;
    public double renderPosY;
    public double renderPosZ;
    public TextureManager renderEngine;
    public World world;
    public Entity renderViewEntity;
    public Entity pointedEntity;
    public float playerViewY;
    public float playerViewX;
    public GameSettings options;
    public double viewerPosX;
    public double viewerPosY;
    public double viewerPosZ;
    private boolean renderOutlines;
    private boolean renderShadow = true;
    private boolean debugBoundingBox;
    private final Set<Class<?>> mcc$loaded = new HashSet<>();
    private int mcc$loadedCount = -1;
    private final Render<Entity> mcc$modern = new ModernRender(this);
    private final Render<Entity> mcc$placeholder;

    public RenderManager(TextureManager renderEngineIn, RenderItem itemRendererIn) {
        this.renderEngine = renderEngineIn;
        this.textRenderer = FontRenderer.mcc$INSTANCE;
        this.mcc$placeholder = new RenderEntity(this);
        this.playerRenderer = new RenderPlayer(this);
        skinMap.put("default", playerRenderer);
        skinMap.put("slim", new RenderPlayer(this, true));
        mcc$ownPlayers.addAll(skinMap.values());
        // vanilla's own renderer of dropped items: mods wrap it (CodeChickenLib replaces the entry with its item entity renderer)
        this.mcc$item = new RenderEntityItem(this, itemRendererIn);
        ((RenderMap) entityRenderMap).port(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class, mcc$item);
    }

    /** Whether this is the game's own renderer of a skin, not one a mod put in its place. */
    public boolean mcc$ownPlayerRenderer(RenderPlayer renderer) {
        return mcc$ownPlayers.contains(renderer);
    }

    /** The game's manager if anything asked for it yet, else null. */
    public static RenderManager mcc$made() {
        return instance;
    }

    /** The game's manager ({@code Minecraft.getRenderManager()}). */
    public static synchronized RenderManager mcc$instance() {
        if (instance == null) {
            instance = new RenderManager(TextureManager.mcc$instance(), RenderItem.mcc$instance());
            instance.options = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$gameSettings(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft());
        }
        return instance;
    }

    public Map<String, RenderPlayer> getSkinMap() {
        return skinMap;
    }

    public void setRenderPosition(double renderPosXIn, double renderPosYIn, double renderPosZIn) {
        this.renderPosX = renderPosXIn;
        this.renderPosY = renderPosYIn;
        this.renderPosZ = renderPosZIn;
    }

    /** A factory failed before the block atlas was stitched and is asked again after that. */
    private boolean mcc$askAgain;

    /**
     * Creates the renderers of factories registered since the last look (RenderingRegistry.registerEntityRenderingHandler). FML asked the factories when
     * the atlas was stitched, and one may read a sprite's pixels (Primitive Mobs' lava skin); here the first look can come before that.
     */
    private void mcc$loadFactories() {
        int count = ClientRegistrations1122.entityRendererCount();
        if (count == mcc$loadedCount && !mcc$askAgain) return;
        boolean stitched = org.kylebeep.legacyconnector.core.client.StitchedAtlases.blocks() != null;
        if (count == mcc$loadedCount && !stitched) return;
        mcc$loadedCount = count;
        mcc$askAgain = false;
        for (var e : ClientRegistrations1122.entityRenderers().entrySet()) {
            if (!mcc$loaded.add(e.getKey())) continue;
            Render<?> render = mcc$create(e.getValue(), stitched);
            if (render == null) {
                if (!stitched) {
                    mcc$loaded.remove(e.getKey());
                    mcc$askAgain = true;
                }
                continue;
            }
            @SuppressWarnings("unchecked")
            Class<? extends Entity> cls = (Class<? extends Entity>) e.getKey();
            ((RenderMap) entityRenderMap).keep(cls, render);
        }
    }

    /** A registered renderer: an IRenderFactory (called with this manager) or, through the deprecated overload, the renderer itself. */
    private Render<?> mcc$create(Object factory, boolean stitched) {
        if (factory instanceof Render<?> r) return r;
        try {
            // the factory's own method: IRenderFactory may be only synthesized, without the method (no renderer was ever created)
            for (var m : Declared.publicMethods(factory.getClass())) {
                if (m.getName().equals("createRenderFor") && m.getParameterCount() == 1 && !m.isBridge()) {
                    m.setAccessible(true);
                    Object r = m.invoke(factory, this);
                    if (r instanceof Render<?> render) return render;
                }
            }
            for (Class<?> c = factory.getClass(); c != null; c = c.getSuperclass()) {
                for (Class<?> i : c.getInterfaces()) {
                    for (var m : i.getMethods()) {
                        if (m.getName().equals("createRenderFor") && m.getParameterCount() == 1) {
                            m.setAccessible(true);
                            return (Render<?>) m.invoke(factory, this);
                        }
                    }
                }
            }
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (stitched) RenderErrors1122.report("creating the entity renderer of " + factory.getClass().getName(), e.getCause() == null ? e : e.getCause());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (stitched) RenderErrors1122.report("creating the entity renderer of " + factory.getClass().getName(), e);
        }
        return null;
    }

    /** The renderer of a class or its closest superclass: registered ones, then (for 1.12's map) the vanilla ports. */
    public <T extends Entity> Render<T> getEntityClassRenderObject(Class<? extends Entity> entityClass) {
        Render<T> render = mcc$registered(entityClass);
        if (render != null) return render;
        @SuppressWarnings("unchecked")
        Render<T> vanilla = entityClass == null ? null : (Render<T>) mcc$vanilla(entityClass);
        return vanilla;
    }

    /**
     * The renderer 1.12.2 had for this entity, whichever draws it now: a player's by its skin model, which no class map holds. Null when the shim has no port
     * of it ({@link #getEntityRenderObject} answers a stand-in then, or the one that hands over to the modern game's renderer).
     */
    public Render<? extends Entity> mcc$rendererOf(Entity entity) {
        if (entity == null) return null;
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer) return getEntityRenderObject(entity);
        Render<? extends Entity> render = getEntityClassRenderObject(entity.getClass());
        return render == mcc$bipedFallback ? null : render;
    }

    /** The registered renderer of a class or its closest superclass (mods' renderers; vanilla ports are not looked at). */
    @SuppressWarnings("unchecked")
    private <T extends Entity> Render<T> mcc$registered(Class<? extends Entity> entityClass) {
        mcc$loadFactories();
        RenderMap map = (RenderMap) entityRenderMap;
        Render<? extends Entity> render = map.raw(entityClass);
        if (render == null && entityClass != null && entityClass != Entity.class) {
            Class<?> found = null;
            for (Class<?> c = entityClass.getSuperclass(); c != null && c != Object.class && render == null; c = c.getSuperclass()) {
                render = map.raw(c);
                found = c;
            }
            if (render == null) return null;
            // a vanilla renderer closer to the class than a mod's was the one 1.12.2's walk found
            if (!mcc$isPort(render)) {
                mcc$vanilla(entityClass);
                Class<?> port = mcc$portClass(entityClass);
                if (port != null && port != found && found.isAssignableFrom(port)) return null;
            }
            if (render == mcc$item || !mcc$isPort(render)) map.keep(entityClass, render);
        }
        // the ports are not a mod's: whoever asks decides between them and the modern renderer
        return render == mcc$item || render == null || !mcc$isPort(render) ? (Render<T>) render : null;
    }

    @SuppressWarnings("unchecked")
    public <T extends Entity> Render<T> getEntityRenderObject(Entity entityIn) {
        if (entityIn == null) return null;
        if (entityIn instanceof legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer player) {
            RenderPlayer render = skinMap.get(player.getSkinType());
            return (Render<T>) (render != null ? render : playerRenderer);
        }
        Render<T> render = mcc$registered(entityIn.getClass());
        if (render != null) return render;
        // a view of a modern entity: the modern renderer draws it; a mod entity without a renderer was a white box in 1.12
        // (nor is an entity made without a world a view: a tile entity renderer may keep an EntityItem made before a world was open to draw its item)
        boolean hosted = entityIn.mcc$entity == null || entityIn.mcc$entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
        if (!hosted) return (Render<T>) mcc$modern;
        // a mod entity extending a vanilla mob without a renderer of its own: 1.12 drew it with the vanilla renderer
        Render<? extends Entity> vanilla = mcc$vanilla(entityIn.getClass());
        // a vanilla entity made without a world, only to be drawn, whose renderer has no port: the game's renderer draws one that shows the same
        if (entityIn.mcc$entity == null && org.kylebeep.legacyconnector.v1_12_2.client.DrawOnly1122.betterThanPort(entityIn.getClass(), mcc$portClass(entityIn.getClass()))
                && net.minecraft.client.Minecraft.getInstance().level != null) {
            return (Render<T>) mcc$modern;
        }
        // 1.12 never sent a class no mod registered: its client got the game's own entity for it, or nothing
        if (vanilla == null && entityIn.mcc$entity != null
                && org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.isFallback(entityIn.mcc$entity.getType())) {
            if (entityIn instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFireball) {
                vanilla = mcc$vanilla(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLargeFireball.class);
            } else if (entityIn instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable) {
                return (Render<T>) mcc$unsent();
            }
        }
        return (Render<T>) (vanilla != null ? vanilla : mcc$placeholder);
    }

    private Render<Entity> mcc$unsent;

    /** Draws nothing at all. Not null: a mod may call {@code doRender} on what it is given. */
    private Render<Entity> mcc$unsent() {
        if (mcc$unsent == null) mcc$unsent = new Unsent(this);
        return mcc$unsent;
    }

    private static final class Unsent extends Render<Entity> {
        Unsent(RenderManager manager) {
            super(manager);
        }

        @Override
        public boolean shouldRender(Entity entity, ICamera camera, double camX, double camY, double camZ) {
            return false;
        }

        @Override
        public void doRender(Entity entity, double x, double y, double z, float entityYaw, float partialTicks) {}

        @Override
        public void doRenderShadowAndFire(Entity entity, double x, double y, double z, float yaw, float partialTicks) {}

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getEntityTexture(Entity entity) {
            return null;
        }
    }

    private Map<Class<?>, Render<? extends Entity>> mcc$vanillaRenderers;

    /** The closest class of {@code cls} and its superclasses with a port of its own (after {@link #mcc$vanilla}), or null. */
    private Class<?> mcc$portClass(Class<?> cls) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) if (mcc$vanillaRenderers.containsKey(c)) return c;
        return null;
    }

    /** The port of the vanilla renderer of exactly this vanilla class, or null. */
    public Render<? extends Entity> mcc$vanillaExact(Class<?> cls) {
        if (cls == null || !cls.getName().startsWith("legacyconnector.")) return null;
        Render<? extends Entity> r = mcc$vanilla(cls);
        return r != null && mcc$vanillaRenderers.get(cls) == r ? r : null;
    }

    /** The vanilla renderer of the closest vanilla superclass that has one in the shim. */
    private Render<? extends Entity> mcc$vanilla(Class<?> cls) {
        if (mcc$vanillaRenderers == null) {
            Map<Class<?>, Render<? extends Entity>> m = new HashMap<>();
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySlime.class, new RenderSlime(this));
            RenderSkeleton skeleton = new RenderSkeleton(this);
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.AbstractSkeleton.class, skeleton);
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySkeleton.class, skeleton);
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class, new RenderZombie(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCreeper.class, new RenderCreeper(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager.class, new RenderVillager(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig.class, new RenderPig(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow.class, new RenderCow(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityChicken.class, new RenderChicken(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityTNTPrimed.class, new RenderTNTPrimed(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityWolf.class, new RenderWolf(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityOcelot.class, new RenderOcelot(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityIronGolem.class, new RenderIronGolem(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityPolarBear.class, new RenderPolarBear(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityParrot.class, new RenderParrot(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityArmorStand.class, new RenderArmorStand(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecart.class, new RenderMinecart<>(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting.class, new RenderPainting(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityGhast.class, new RenderGhast(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySnowman.class, new RenderSnowMan(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitch.class, new RenderWitch(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVindicator.class, new RenderVindicator(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEvoker.class, new RenderEvoker(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse.class, new RenderHorse(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityLlama.class, new RenderLlama(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityWither.class, new RenderWither(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityBlaze.class, new RenderBlaze(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityBat.class, new RenderBat(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySpider.class, new RenderSpider<>(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityCaveSpider.class, new RenderCaveSpider(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEnderman.class, new RenderEnderman(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityShulker.class, new RenderShulker(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySheep.class, new RenderSheep(this));
            // a mod arrow subclass nobody registered (Cavern's) went to the client as a plain arrow in 1.12
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow.class, new RenderTippedArrow(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItemFrame.class, new RenderItemFrame(this, null));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityBoat.class, new RenderBoat(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class, mcc$item);
            var items = legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem.mcc$instance();
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityMooshroom.class, new RenderMooshroom(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityRabbit.class, new RenderRabbit(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySquid.class, new RenderSquid(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntitySilverfish.class, new RenderSilverfish(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEndermite.class, new RenderEndermite(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitherSkeleton.class, new RenderWitherSkeleton(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityStray.class, new RenderStray(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityPigZombie.class, new RenderPigZombie(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager.class, new RenderZombieVillager(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityHusk.class, new RenderHusk(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMagmaCube.class, new RenderMagmaCube(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityGuardian.class, new RenderGuardian(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityElderGuardian.class, new RenderElderGuardian(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityVex.class, new RenderVex(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityIllusionIllager.class, new RenderIllusionIllager(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon.class, new RenderDragon(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityGiantZombie.class, new RenderGiantZombie(this, 6.0F));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntitySkeletonHorse.class, new RenderAbstractHorse(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityZombieHorse.class, new RenderAbstractHorse(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityMule.class, new RenderAbstractHorse(this, 0.92F));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityDonkey.class, new RenderAbstractHorse(this, 0.87F));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.EntityLeashKnot.class, new RenderLeashKnot(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal.class, new RenderEnderCrystal(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntitySpectralArrow.class, new RenderSpectralArrow(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntitySnowball.class, new RenderSnowball<>(this, legacyconnector.v1_12_2.net.minecraft.init.Items.SNOWBALL, items));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderPearl.class, new RenderSnowball<>(this, legacyconnector.v1_12_2.net.minecraft.init.Items.ENDER_PEARL, items));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderEye.class, new RenderSnowball<>(this, legacyconnector.v1_12_2.net.minecraft.init.Items.ENDER_EYE, items));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityEgg.class, new RenderSnowball<>(this, legacyconnector.v1_12_2.net.minecraft.init.Items.EGG, items));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityExpBottle.class, new RenderSnowball<>(this, legacyconnector.v1_12_2.net.minecraft.init.Items.EXPERIENCE_BOTTLE, items));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFireworkRocket.class, new RenderSnowball<>(this, legacyconnector.v1_12_2.net.minecraft.init.Items.FIREWORKS, items));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityPotion.class, new RenderPotion(this, items));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLargeFireball.class, new RenderFireball(this, 2.0F));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntitySmallFireball.class, new RenderFireball(this, 0.5F));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityDragonFireball.class, new RenderDragonFireball(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityWitherSkull.class, new RenderWitherSkull(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityShulkerBullet.class, new RenderShulkerBullet(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb.class, new RenderXPOrb(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFallingBlock.class, new RenderFallingBlock(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityEvokerFangs.class, new RenderEvokerFangs(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartMobSpawner.class, new RenderMinecartMobSpawner(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.EntityAreaEffectCloud.class, new RenderAreaEffectCloud(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityLlamaSpit.class, new RenderLlamaSpit(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt.class, new RenderLightningBolt(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartTNT.class, new RenderTntMinecart(this));
            m.put(legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook.class, new RenderFish(this));
            // what mods add to these renderers from now on is drawn over the modern entities too (LegacyMobLayer1122)
            for (var r : m.values()) if (r instanceof RenderLivingBase<?> living) living.mcc$markBuiltIn();
            mcc$ports = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            mcc$ports.addAll(m.values());
            mcc$vanillaRenderers = m;
        }
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            Render<? extends Entity> r = mcc$vanillaRenderers.get(c);
            if (r != null) return r;
        }
        // 1.12 had a renderer for every vanilla mob; one without a port here answers a biped renderer, so mods
        // adding layers to every vanilla mob renderer get a renderer, not null
        if (cls != null && cls.getName().startsWith("legacyconnector.v1_12_2.net.minecraft.")
                && legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class.isAssignableFrom(cls)) {
            if (mcc$bipedFallback == null) {
                RenderBiped<legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving> biped =
                        new RenderBiped<>(this, new legacyconnector.v1_12_2.net.minecraft.client.model.ModelBiped(), 0.5F);
                biped.mcc$markBuiltIn();
                mcc$bipedFallback = biped;
            }
            return mcc$bipedFallback;
        }
        return null;
    }

    private Render<? extends Entity> mcc$bipedFallback;

    public void cacheActiveRenderInfo(World worldIn, FontRenderer textRendererIn, Entity livingPlayerIn, Entity pointedEntityIn, GameSettings optionsIn, float partialTicks) {
        this.world = worldIn;
        this.options = optionsIn;
        this.renderViewEntity = livingPlayerIn;
        this.pointedEntity = pointedEntityIn;
        this.textRenderer = textRendererIn;
        if (livingPlayerIn == null) return;
        this.playerViewY = Entity.mcc$get$prevRotationYaw(livingPlayerIn) + (Entity.mcc$get$rotationYaw(livingPlayerIn) - Entity.mcc$get$prevRotationYaw(livingPlayerIn)) * partialTicks;
        this.playerViewX = Entity.mcc$get$prevRotationPitch(livingPlayerIn) + (Entity.mcc$get$rotationPitch(livingPlayerIn) - Entity.mcc$get$prevRotationPitch(livingPlayerIn)) * partialTicks;
        if (optionsIn != null && GameSettings.mcc$get$thirdPersonView(optionsIn) == 2) this.playerViewY += 180.0F;
        this.viewerPosX = Entity.mcc$get$lastTickPosX(livingPlayerIn) + (Entity.mcc$get$posX(livingPlayerIn) - Entity.mcc$get$lastTickPosX(livingPlayerIn)) * partialTicks;
        this.viewerPosY = Entity.mcc$get$lastTickPosY(livingPlayerIn) + (Entity.mcc$get$posY(livingPlayerIn) - Entity.mcc$get$lastTickPosY(livingPlayerIn)) * partialTicks;
        this.viewerPosZ = Entity.mcc$get$lastTickPosZ(livingPlayerIn) + (Entity.mcc$get$posZ(livingPlayerIn) - Entity.mcc$get$lastTickPosZ(livingPlayerIn)) * partialTicks;
    }

    public void setPlayerViewY(float playerViewYIn) {
        this.playerViewY = playerViewYIn;
    }

    public boolean isRenderShadow() {
        return renderShadow;
    }

    public void setRenderShadow(boolean renderShadowIn) {
        this.renderShadow = renderShadowIn;
    }

    public void setDebugBoundingBox(boolean debugBoundingBoxIn) {
        this.debugBoundingBox = debugBoundingBoxIn;
    }

    public boolean isDebugBoundingBox() {
        return debugBoundingBox;
    }

    public boolean isRenderMultipass(Entity entityIn) {
        Render<Entity> render = getEntityRenderObject(entityIn);
        return render != null && render.isMultipass();
    }

    public boolean shouldRender(Entity entityIn, ICamera camera, double camX, double camY, double camZ) {
        Render<Entity> render = getEntityRenderObject(entityIn);
        return render != null && render.shouldRender(entityIn, camera, camX, camY, camZ);
    }

    /** Draws an entity at its interpolated position (relative to the render position), with its own light. */
    public void renderEntityStatic(Entity entityIn, float partialTicks, boolean hideDebugBox) {
        if (Entity.mcc$get$ticksExisted(entityIn) == 0) {
            Entity.mcc$set$lastTickPosX(entityIn, Entity.mcc$get$posX(entityIn));
            Entity.mcc$set$lastTickPosY(entityIn, Entity.mcc$get$posY(entityIn));
            Entity.mcc$set$lastTickPosZ(entityIn, Entity.mcc$get$posZ(entityIn));
        }
        double x = Entity.mcc$get$lastTickPosX(entityIn) + (Entity.mcc$get$posX(entityIn) - Entity.mcc$get$lastTickPosX(entityIn)) * partialTicks;
        double y = Entity.mcc$get$lastTickPosY(entityIn) + (Entity.mcc$get$posY(entityIn) - Entity.mcc$get$lastTickPosY(entityIn)) * partialTicks;
        double z = Entity.mcc$get$lastTickPosZ(entityIn) + (Entity.mcc$get$posZ(entityIn) - Entity.mcc$get$lastTickPosZ(entityIn)) * partialTicks;
        float yaw = Entity.mcc$get$prevRotationYaw(entityIn) + (Entity.mcc$get$rotationYaw(entityIn) - Entity.mcc$get$prevRotationYaw(entityIn)) * partialTicks;
        int light = entityIn.isBurning() ? 15728880 : entityIn.getBrightnessForRender();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) (light % 65536), (float) (light / 65536));
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        renderEntity(entityIn, x - renderPosX, y - renderPosY, z - renderPosZ, yaw, partialTicks, hideDebugBox);
    }

    /** 1.8: draws an entity at a position (a tile entity renderer drawing a fish in a tank); true when it was drawn. */
    public boolean renderEntityWithPosYaw(Entity entityIn, double x, double y, double z, float yaw, float partialTicks) {
        if (entityIn == null || getEntityRenderObject(entityIn) == null) return false;
        renderEntity(entityIn, x, y, z, yaw, partialTicks, false);
        return true;
    }

    public void renderEntity(Entity entityIn, double x, double y, double z, float yaw, float partialTicks, boolean hideDebugBox) {
        var drawSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.ENTITY_DRAW; // coremod hook site (no-op unless listed)
        if (drawSite.listed() && drawSite.active() && entityIn != null) drawSite.fire(entityIn);
        Render<Entity> render = getEntityRenderObject(entityIn);
        if (render == null) return;
        double[] shift = legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$shift();
        try {
            render.setRenderOutlines(renderOutlines);
            // the modern dispatcher, which a renderer may draw this entity through, must not announce it to the hooks again
            var announced = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.announcedEntity;
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.announcedEntity = entityIn.mcc$entity;
            boolean asked = LegacyEntityRenderer1122.managerAsks(true);
            try {
                render.doRender(entityIn, x, y, z, yaw, partialTicks);
            } finally {
                LegacyEntityRenderer1122.managerAsks(asked);
                org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.announcedEntity = announced;
            }
            var drawnSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.ENTITY_DRAWN; // coremod hook site (no-op unless listed)
            if (drawnSite.listed() && drawnSite.active()) drawnSite.fire(render, x, y, z, entityIn, partialTicks);
            if (!renderOutlines) render.doRenderShadowAndFire(entityIn, x, y, z, yaw, partialTicks);
        } catch (RuntimeException | LinkageError e) {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$takeBack(shift);
            RenderErrors1122.report("rendering the entity " + entityIn.getClass().getName() + " with " + render.getClass().getName(), e);
        }
    }

    public void renderMultipass(Entity entityIn, float partialTicks) {
        double x = Entity.mcc$get$lastTickPosX(entityIn) + (Entity.mcc$get$posX(entityIn) - Entity.mcc$get$lastTickPosX(entityIn)) * partialTicks;
        double y = Entity.mcc$get$lastTickPosY(entityIn) + (Entity.mcc$get$posY(entityIn) - Entity.mcc$get$lastTickPosY(entityIn)) * partialTicks;
        double z = Entity.mcc$get$lastTickPosZ(entityIn) + (Entity.mcc$get$posZ(entityIn) - Entity.mcc$get$lastTickPosZ(entityIn)) * partialTicks;
        float yaw = Entity.mcc$get$prevRotationYaw(entityIn) + (Entity.mcc$get$rotationYaw(entityIn) - Entity.mcc$get$prevRotationYaw(entityIn)) * partialTicks;
        int light = entityIn.isBurning() ? 15728880 : entityIn.getBrightnessForRender();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) (light % 65536), (float) (light / 65536));
        Render<Entity> render = getEntityRenderObject(entityIn);
        if (render != null) render.renderMultipass(entityIn, x - renderPosX, y - renderPosY, z - renderPosZ, yaw, partialTicks);
    }

    public void setWorld(World worldIn) {
        this.world = worldIn;
        if (worldIn == null) this.renderViewEntity = null;
    }

    public double getDistanceToCamera(double x, double y, double z) {
        double dx = x - viewerPosX, dy = y - viewerPosY, dz = z - viewerPosZ;
        return dx * dx + dy * dy + dz * dz;
    }

    public FontRenderer getFontRenderer() {
        return textRenderer;
    }

    public void setRenderOutlines(boolean renderOutlinesIn) {
        this.renderOutlines = renderOutlinesIn;
    }

    /** Draws a view of a modern entity with the modern entity renderer (vanilla entities, items a mod draws as an EntityItem). */
    private static final class ModernRender extends Render<Entity> {
        ModernRender(RenderManager manager) {
            super(manager);
        }

        @Override
        public void doRender(Entity entity, double x, double y, double z, float entityYaw, float partialTicks) {
            var modern = entity.mcc$entity != null ? entity.mcc$entity : org.kylebeep.legacyconnector.v1_12_2.client.DrawOnly1122.of(entity);
            if (modern != null) LegacyEntityRenderer1122.drawModern(modern, x, y, z, entityYaw, partialTicks);
        }

        /**
         * The texture the modern renderer draws the entity with, as 1.12's renderer for it answered (map and radar mods draw mob icons
         * from it, and found no texture for any vanilla mob).
         */
        @Override
        protected legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getEntityTexture(Entity entity) {
            net.minecraft.world.entity.Entity modern = entity == null ? null : entity.mcc$entity;
            if (modern == null) return null;
            try {
                net.minecraft.client.renderer.entity.EntityRenderer<? super net.minecraft.world.entity.Entity> renderer =
                        net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(modern);
                net.minecraft.resources.ResourceLocation id = renderer == null ? null : renderer.getTextureLocation(modern);
                return id == null ? null : new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath());
            } catch (RuntimeException e) {
                return null;
            }
        }
    }
}
