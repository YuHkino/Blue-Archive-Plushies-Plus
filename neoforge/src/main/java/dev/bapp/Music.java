package dev.bapp;

import dev.bapp.core.Dance;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Server-thread only. Vanilla events take priority over optional nearby sources. */
public final class Music {
    private static final int RANGE = 16, MAX_GAP = 24;
    private static final Map<Level, Music> LEVELS = new WeakHashMap<>();
    private final Map<BlockPos, Source> records = new LinkedHashMap<>();
    private final List<Source> notes = new ArrayList<>();

    private static final class Source {
        final BlockPos pos;
        long last;
        int pulses = 1;
        Dance clock = Dance.IDLE;

        Source(BlockPos pos, long now) {
            this.pos = pos.immutable();
            last = now;
        }

        boolean near(BlockPos target) {
            return pos.distSqr(target) <= RANGE * RANGE;
        }

        void pulse(long now) {
            long gap = now - last;
            if (gap < 2) {
                return;
            } // chords count once
            last = now;
            if (++pulses == 3) {
                int period = (int) gap;
                while (period < 8) {
                    period *= 2;
                }
                clock = new Dance(now, period, -1);
            }
        }
    }

    public static void event(VanillaGameEvent e) {
        var kind = e.getVanillaEvent();
        Level level = e.getLevel();
        if (level.isClientSide
                || !(kind.equals(GameEvent.NOTE_BLOCK_PLAY)
                        || kind.equals(GameEvent.JUKEBOX_PLAY)
                        || kind.equals(GameEvent.JUKEBOX_STOP_PLAY))) {
            return;
        }
        var music = LEVELS.computeIfAbsent(level, ignored -> new Music());
        var pos = BlockPos.containing(e.getEventPosition());
        long now = level.getGameTime();
        if (kind.equals(GameEvent.JUKEBOX_STOP_PLAY)) {
            music.records.remove(pos);
        } else if (kind.equals(GameEvent.JUKEBOX_PLAY)) {
            if (level.hasChunkAt(pos)
                    && level.getBlockEntity(pos) instanceof JukeboxBlockEntity box) {
                var player = box.getSongPlayer();
                var song = player.getSong();
                if (song == null || player.getTicksSinceSongStarted() >= song.lengthInTicks()) {
                    return;
                }
                var source = music.records.computeIfAbsent(pos, key -> new Source(key, now));
                source.last = now;
                source.clock = new Dance(now - player.getTicksSinceSongStarted(), 12, -1);
            }
        } else {
            for (Source group : music.notes) {
                if (group.near(pos) && now - group.last <= MAX_GAP) {
                    group.pulse(now);
                    return;
                }
            }
            music.notes.add(new Source(pos, now));
        }
    }

    public static void tick(LevelTickEvent.Post e) {
        Level level = e.getLevel();
        if (level.isClientSide) {
            return;
        }
        var music = LEVELS.get(level);
        if (music == null) {
            return;
        }
        long now = level.getGameTime();
        music.notes.removeIf(source -> now - source.last > MAX_GAP);
        music.records
                .values()
                .removeIf(
                        source -> {
                            if (now - source.last > 22
                                    || !level.hasChunkAt(source.pos)
                                    || !(level.getBlockEntity(source.pos)
                                            instanceof JukeboxBlockEntity box)) {
                                return true;
                            }
                            var player = box.getSongPlayer();
                            var song = player.getSong();
                            return song == null
                                    || player.getTicksSinceSongStarted() >= song.lengthInTicks();
                        });
        if (music.notes.isEmpty() && music.records.isEmpty()) {
            LEVELS.remove(level);
        }
    }

    static boolean disc(Level level, BlockPos pos, String id) {
        var music = LEVELS.get(level);
        if (music != null) {
            for (Source source : music.records.values()) {
                if (source.near(pos)) {
                    return level.hasChunkAt(source.pos)
                            && level.getBlockEntity(source.pos) instanceof JukeboxBlockEntity box
                            && box.getSongPlayer().getSong() != null
                            && box.getTheItem()
                                    .is(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
                }
            }
        }
        return false;
    }

    public static Dance at(Level level, BlockPos pos) {
        var music = LEVELS.get(level);
        if (music != null) {
            for (Source s : music.records.values()) {
                if (s.near(pos)) {
                    return s.clock;
                }
            }
            for (Source s : music.notes) {
                if (s.clock.beat() > 0 && s.near(pos)) {
                    return s.clock;
                }
            }
        }
        return level instanceof ServerLevel server ? ExternalMusic.at(server, pos) : Dance.IDLE;
    }
}
