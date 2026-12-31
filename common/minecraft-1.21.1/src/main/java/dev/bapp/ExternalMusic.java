package dev.bapp;

import com.mojang.logging.LogUtils;
import dev.bapp.core.Dance;
import dev.bapp.core.MusicSources;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Server thread only. Optional mods need no compile-time dependency or client hooks. */
final class ExternalMusic {
    private static final Map<ServerLevel, ExternalMusic> worlds = new WeakHashMap<>();
    private final Map<Provider, Long> retryAt = new HashMap<>();
    private final MusicSources sources = new MusicSources();
    private final LongOpenHashSet checked = new LongOpenHashSet();
    private final LongOpenHashSet listeners = new LongOpenHashSet();

    interface Provider {
        void sample(
                ServerLevel world,
                BlockPos pos,
                MusicSources sources,
                Set<Long> checked,
                boolean refresh)
                throws ReflectiveOperationException;
    }

    private static final List<Provider> providers = new ArrayList<>();

    interface Factory {
        Provider create() throws ReflectiveOperationException;
    }

    private static void optional(String id, Factory factory) {
        try {
            providers.add(factory.create());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            LogUtils.getLogger().warn("BAPP could not bind music mod {}", id, ex);
        }
    }

    static void register(Predicate<String> loaded) {
        providers.clear();
        if (loaded.test("iammusicplayer")) {
            optional("iammusicplayer", ImpMusic::new);
        }
        if (loaded.test("netmusic")) {
            optional("netmusic", NetMusicSource::new);
        }
    }

    static Dance at(ServerLevel world, BlockPos pos) {
        if (providers.isEmpty()) {
            return Dance.IDLE;
        }
        var state = worlds.computeIfAbsent(world, k -> new ExternalMusic());
        return state.sample(world, pos, world.getGameTime());
    }

    Dance sample(ServerLevel world, BlockPos pos, long now) {
        boolean refresh = sources.refresh(now);
        if (refresh) {
            checked.clear();
            listeners.clear();
        }
        if (!listeners.add(ChunkPos.asLong(pos))) {
            return sources.at(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        }
        for (var provider : providers) {
            Long retry = retryAt.get(provider);
            if (retry != null && (now < retry || !refresh)) {
                continue;
            }
            try {
                provider.sample(world, pos, sources, checked, refresh);
                if (retry != null) {
                    retryAt.remove(provider);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                if (retry == null) {
                    LogUtils.getLogger()
                            .warn(
                                    "BAPP paused music provider {}",
                                    provider.getClass().getSimpleName(),
                                    ex);
                }
                retryAt.put(provider, now + 1200);
            }
        }
        return sources.at(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
    }
}
