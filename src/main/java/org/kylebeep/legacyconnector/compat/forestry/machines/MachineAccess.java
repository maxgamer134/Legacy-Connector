package org.kylebeep.legacyconnector.compat.forestry.machines;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Forestry 4's lock on a machine ({@code AccessHandler}): it belongs to who placed it, who alone can switch it between shared, restricted (others look into
 * it) and private. An operator may do everything but switch it. Pipes reach only a shared one.
 */
final class MachineAccess {
    static final int SHARED = 0, VIEWABLE = 1, PRIVATE = 2;
    private static final UUID NOBODY = new UUID(0, 0);

    private GameProfile owner;
    private int access;

    GameProfile owner() {
        return owner;
    }

    void owner(GameProfile now) {
        owner = now;
    }

    int access() {
        return access;
    }

    boolean allowsPipes() {
        return access == SHARED;
    }

    /** Breaking it, and whatever changes what is in it. */
    boolean allowsAlteration(EntityPlayer player) {
        return allowsAlteration(player.getGameProfile(), isOp(player));
    }

    boolean allowsViewing(EntityPlayer player) {
        return allowsViewing(player.getGameProfile(), isOp(player));
    }

    boolean allowsAlteration(GameProfile player, boolean op) {
        return access == SHARED || owner == null || same(owner, player) || op;
    }

    boolean allowsViewing(GameProfile player, boolean op) {
        return access == VIEWABLE || allowsAlteration(player, op);
    }

    boolean isOwner(GameProfile player) {
        return same(owner, player);
    }

    /** The next of the three, for the owner; whether it was switched. */
    boolean change(GameProfile player) {
        if (!isOwner(player)) return false;
        access = (access + 1) % 3;
        return true;
    }

    /** A client of another computer does not know who is an operator: there the server's answer counts. */
    private static boolean isOp(EntityPlayer player) {
        var server = ServerLifecycleHooks.getCurrentServer();
        return server != null && player.getGameProfile() != null && server.getPlayerList().isOp(player.getGameProfile());
    }

    /** {@code PlayerUtil.isSameGameProfile}: by the id, or by the name where one of them has none. */
    static boolean same(GameProfile a, GameProfile b) {
        if (a == null || b == null) return false;
        UUID x = a.getId(), y = b.getId();
        if (x != null && y != null && !x.equals(NOBODY) && !y.equals(NOBODY)) return x.equals(y);
        return a.getName() != null && a.getName().equals(b.getName());
    }

    void read(NBTTagCompound tag) {
        int saved = tag.getInteger("Access");
        access = saved >= SHARED && saved <= PRIVATE ? saved : SHARED;
        if (!tag.hasKey("owner")) return;
        NBTTagCompound saver = tag.getCompoundTag("owner");
        UUID id = null;
        try {
            if (saver.hasKey("Id")) id = UUID.fromString(saver.getString("Id"));
        } catch (IllegalArgumentException e) {
            // the name is left
        }
        String name = saver.getString("Name");
        owner = id == null && name.isEmpty() ? null : new GameProfile(id == null ? NOBODY : id, name);
    }

    void write(NBTTagCompound tag) {
        tag.setInteger("Access", access);
        if (owner == null) return;
        NBTTagCompound saver = new NBTTagCompound();
        if (!owner.getName().isEmpty()) saver.setString("Name", owner.getName());
        if (!owner.getId().equals(NOBODY)) saver.setString("Id", owner.getId().toString());
        tag.setTag("owner", saver);
    }
}
