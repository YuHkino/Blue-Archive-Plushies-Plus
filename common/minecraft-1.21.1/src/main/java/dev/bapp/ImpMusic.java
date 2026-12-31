package dev.bapp;

import dev.bapp.core.MusicSources;
import java.lang.reflect.Method;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Bind only public IMP interfaces. No native player, client classes or audio data. */
final class ImpMusic implements ExternalMusic.Provider {
    private final Method instance, ringers, level, playing, position;

    ImpMusic() throws ReflectiveOperationException {
        var api =
                Class.forName(
                        "dev.felnull.imp.api.IamMusicPlayerAPI",
                        false,
                        getClass().getClassLoader());
        var source =
                Class.forName(
                        "dev.felnull.imp.api.MusicRingerAccess",
                        false,
                        getClass().getClassLoader());
        instance = api.getMethod("getInstance");
        // The level overload in 3.24.4 dereferences a missing ring in worlds with no players.
        ringers = api.getMethod("getRingers");
        level = source.getMethod("getServerLevel");
        playing = source.getMethod("isPlaying");
        position = source.getMethod("getSpatialPosition");
    }

    @Override
    public void sample(
            ServerLevel world,
            BlockPos pos,
            MusicSources sources,
            Set<Long> checked,
            boolean refresh)
            throws ReflectiveOperationException {
        if (!refresh) {
            return;
        }
        for (Object ringer : (Collection<?>) ringers.invoke(instance.invoke(null))) {
            if (ringer == null
                    || level.invoke(ringer) != world
                    || !Boolean.TRUE.equals(playing.invoke(ringer))) {
                continue;
            }
            if (position.invoke(ringer) instanceof Vec3 at
                    && world.hasChunkAt(BlockPos.containing(at))) {
                sources.playing(ringer, at.x, at.y, at.z, MusicSources.RANGE);
            }
        }
    }
}
