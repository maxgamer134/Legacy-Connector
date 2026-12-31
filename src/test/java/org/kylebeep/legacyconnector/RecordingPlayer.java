package org.kylebeep.legacyconnector;

import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;

/** A server player without a server that notes what the game is asked to do with him, for calls an old mod makes on its player. */
public final class RecordingPlayer extends ServerPlayer implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
    private Object view;
    public List<Entity> attacked, used;
    public CompoundTag left;
    /** Who is asked when he lies down. */
    public IEventBus sleep;

    private RecordingPlayer() {
        super(null, null, null, null);
    }

    public static RecordingPlayer in(Level level, Vec3 at) throws ReflectiveOperationException {
        var player = Allocated.of(RecordingPlayer.class);
        player.attacked = new ArrayList<>();
        player.used = new ArrayList<>();
        player.left = new CompoundTag();
        Allocated.set(player, Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(player));
        Allocated.set(player, Entity.class, "level", level);
        Allocated.set(player, Entity.class, "position", at);
        return player;
    }

    @Override
    public void attack(Entity target) {
        attacked.add(target);
    }

    @Override
    public InteractionResult interactOn(Entity target, InteractionHand hand) {
        used.add(target);
        return InteractionResult.SUCCESS;
    }

    @Override
    public CompoundTag getShoulderEntityLeft() {
        return left;
    }

    @Override
    public void setShoulderEntityLeft(CompoundTag tag) {
        left = tag;
    }

    /** As the game does at a block without a direction: only the event is asked. */
    @Override
    public Either<Player.BedSleepingProblem, Unit> startSleepInBed(BlockPos at) {
        var problem = sleep.post(new CanPlayerSleepEvent(this, at, null)).getProblem();
        return problem == null ? Either.right(Unit.INSTANCE) : Either.left(problem);
    }

    @Override
    public boolean isSleeping() {
        return false;
    }

    @Override
    public boolean isAlive() {
        return true;
    }

    @Override
    public boolean isCreative() {
        return false;
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public Object legacyconnector$slot1710() {
        return view;
    }

    @Override
    public void legacyconnector$setSlot1710(Object value) {
        view = value;
    }
}
