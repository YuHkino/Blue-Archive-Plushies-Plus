package dev.bapp;

import dev.bapp.core.MusicSources;
import java.lang.reflect.Method;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * No mixins or device registry. Query existing block entities near listeners, never load chunks.
 */
final class NetMusicSource implements ExternalMusic.Provider {
    private final Class<?> player;
    private final Method playing, remaining;
    private final Method broadcasting, range;

    NetMusicSource() throws ReflectiveOperationException {
        String pkg = "com.github.tartaricacid.netmusic.tileentity.TileEntity";
        var loader = getClass().getClassLoader();
        player = Class.forName(pkg + "MusicPlayer", false, loader);
        playing = player.getMethod("isPlay");
        remaining = player.getMethod("getCurrentTime");
        Method active = null, radius = null;
        try {
            var speaker = Class.forName(pkg + "BigMegaphone", false, loader);
            radius = speaker.getMethod("getMaxRange");
            active = speaker.getMethod("isBroadcasting");
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError ignored) {
            // Older releases have only a music player.
        }
        broadcasting = active;
        range = radius;
    }

    @Override
    public void sample(
            ServerLevel world,
            BlockPos pos,
            MusicSources sources,
            Set<Long> checked,
            boolean refresh)
            throws ReflectiveOperationException {
        int x = pos.getX() >> 4, z = pos.getZ() >> 4;
        for (int cx = x - 1; cx <= x + 1; cx++) {
            for (int cz = z - 1; cz <= z + 1; cz++) {
                if (!checked.add(ChunkPos.asLong(cx, cz))) {
                    continue;
                }
                var chunk = world.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (var device : chunk.getBlockEntities().values()) {
                    if (device.isRemoved()) {
                        continue;
                    }
                    int radius;
                    if (player.isInstance(device)) {
                        if (!Boolean.TRUE.equals(playing.invoke(device))
                                || (int) remaining.invoke(device) <= 0) {
                            continue;
                        }
                        radius = MusicSources.RANGE;
                    } else if (broadcasting != null
                            && broadcasting.getDeclaringClass().isInstance(device)
                            && Boolean.TRUE.equals(broadcasting.invoke(device))) {
                        radius = (int) range.invoke(device);
                    } else {
                        continue;
                    }
                    var at = device.getBlockPos();
                    sources.playing(device, at.getX() + .5, at.getY() + .5, at.getZ() + .5, radius);
                }
            }
        }
    }
}
