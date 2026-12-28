package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.net.InetAddress;
import javax.annotation.Nullable;

/** Authlib calls of 1.19.2-1.20.1 mods (stage D rows): authlib 5 (1.20.2) identifies the player by id where it took the whole profile. */
public final class AuthCalls1201 {
    private AuthCalls1201() {
    }

    /** {@code joinServer(profile, accessToken, serverId)}: the profile's id. */
    public static void joinServer(MinecraftSessionService service, GameProfile profile, String accessToken, String serverId) throws AuthenticationException {
        service.joinServer(profile.id(), accessToken, serverId);
    }

    /** {@code hasJoinedServer(profile, serverId, address)}: the profile's name; the joined profile, or null. */
    @Nullable
    public static GameProfile hasJoinedServer(MinecraftSessionService service, GameProfile profile, String serverId, @Nullable InetAddress address)
            throws AuthenticationUnavailableException {
        ProfileResult result = service.hasJoinedServer(profile.name(), serverId, address);
        return result == null ? null : result.profile();
    }
}
