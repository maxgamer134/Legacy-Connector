package org.kylebeep.legacyconnector.core.host;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * One hit box of a hosted multi-part legacy entity ({@code Entity.getParts()}), as a NeoForge part of its host. Legacy chunks added the parts
 * to every "entities in this box" answer, so the crosshair, arrows and area damage hit them; some mobs can only be hit through their parts.
 * The legacy part keeps its own place and box, which this one follows; damage goes to the legacy part, which passes it to its owner.
 */
public final class LegacyPartEntity extends PartEntity<Entity> {
    /** What the part asks of its legacy object. */
    public interface Face {
        Object legacy();

        /** The legacy part's box, or null while it has none. */
        AABB box();

        boolean stands();

        boolean pickable();

        /** The margin the crosshair finds the part in around its box: the old getCollisionBorderSize. */
        float border();

        boolean hurt(DamageSource source, float amount);

        /** A right click on the part; the old games called the part's own method. */
        net.minecraft.world.InteractionResult interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand);

        /** A right click on a point of the part, asked before {@link #interact}. */
        default net.minecraft.world.InteractionResult interactAt(net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.Vec3 at,
                net.minecraft.world.InteractionHand hand) {
            return net.minecraft.world.InteractionResult.PASS;
        }

        /** Places a rider that sits on the part. */
        void place(Entity rider);
    }

    /** The parts of one host: made on first request (when the level starts tracking it), the same ones until it is gone. */
    public static final class Parts {
        private static final PartEntity<?>[] NONE = new PartEntity<?>[0];
        private PartEntity<?>[] parts;

        public PartEntity<?>[] get(Entity host, Supplier<List<Face>> faces) {
            if (parts != null) return parts;
            List<Face> found = null;
            try {
                found = faces.get();
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Entities").warn("Asking {} for its parts failed: {}", host, e.toString());
            }
            if (found == null || found.isEmpty()) return parts = NONE;
            PartEntity<?>[] made = new PartEntity<?>[Math.min(found.size(), MAX_PARTS)];
            for (int i = 0; i < made.length; i++) {
                LegacyPartEntity part = new LegacyPartEntity(host, found.get(i));
                part.setId(partId(host.getId(), i));
                part.follow();
                made[i] = part;
            }
            return parts = made;
        }

        /** After the host's tick: the parts are where the legacy code put them. */
        public void follow() {
            if (parts != null) for (PartEntity<?> p : parts) ((LegacyPartEntity) p).follow();
        }
    }

    static final int MAX_PARTS = 64;

    /**
     * The id both sides give a part: an attack names the part by id and the client is never sent one. From the bottom of the negative ids, which
     * neither the game's counter nor the client-only entities (from -1,000,000 down) reach.
     */
    public static int partId(int host, int index) {
        return Integer.MIN_VALUE + Math.floorMod(host, 1 << 24) * MAX_PARTS + index;
    }

    /** The hit box with that number of a hosted entity, which the game hits and uses in place of the legacy part; null when there is none. */
    public static Entity of(Entity host, int index) {
        PartEntity<?>[] parts = host == null ? null : host.getParts();
        return parts != null && index >= 0 && index < parts.length ? parts[index] : null;
    }

    static {
        PartRiding.register();
    }

    private final Face face;

    private LegacyPartEntity(Entity host, Face face) {
        super(host);
        this.face = face;
        this.noPhysics = true;
    }

    /** The legacy part; null while this one is being constructed (the base constructor already posts events about it). */
    public Object legacy() {
        return face == null ? null : face.legacy();
    }

    /** Whether the part stands in for its legacy object: not once the mod put that into the level as an entity of its own. */
    public boolean stands() {
        return face != null && face.stands();
    }

    private void follow() {
        try {
            AABB box = face.box();
            if (box == null) return;
            setOldPosAndRot();
            setPos((box.minX + box.maxX) / 2.0D, box.minY, (box.minZ + box.maxZ) / 2.0D);
            setBoundingBox(box);
        } catch (RuntimeException | LinkageError e) {
            // keeps its last place
        }
    }

    @Override
    public boolean isPickable() {
        try {
            return !getParent().isRemoved() && face.stands() && face.pickable();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    public float getPickRadius() {
        try {
            return face.border();
        } catch (RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !getParent().isRemoved() && face.stands() && face.hurt(source, amount);
    }

    @Override
    public net.minecraft.world.InteractionResult interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (getParent().isRemoved() || !face.stands()) return net.minecraft.world.InteractionResult.PASS;
        return face.interact(player, hand);
    }

    @Override
    public net.minecraft.world.InteractionResult interactAt(net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.Vec3 at,
            net.minecraft.world.InteractionHand hand) {
        if (getParent().isRemoved() || !face.stands()) return net.minecraft.world.InteractionResult.PASS;
        return face.interactAt(player, at, hand);
    }

    void place(Entity rider) {
        face.place(rider);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
