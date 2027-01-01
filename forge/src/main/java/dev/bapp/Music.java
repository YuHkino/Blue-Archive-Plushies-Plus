package dev.bapp;

import dev.bapp.core.Dance;
import dev.bapp.core.MusicSources;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.fml.ModList;

/** Server-thread only. Tracks nearby vanilla music for discovery and synchronized dancing. */
public final class Music {
    private static final int RANGE = 16, MAX_GAP = 24;
    private static final Map<Level, Music> LEVELS = new WeakHashMap<>();
    // Weak members keep a loaded chunk from retaining its world across a server restart.
    private static final Map<Level, Map<PlushEntity, Boolean>> LOADED = new WeakHashMap<>();
    private boolean changed;
    private static boolean external;

    static void registerOptional() {
        var mods = ModList.get();
        external = mods.isLoaded("netmusic") || mods.isLoaded("iammusicplayer");
        ExternalMusic.register(mods::isLoaded);
    }

    private static void updateListeners(Level level) {
        var dolls = LOADED.get(level);
        if (dolls == null) return;
        for (var doll : dolls.keySet()) {
            if (!doll.isRemoved() && level.hasChunkAt(doll.getBlockPos())) {
                doll.followMusic(level);
            }
        }
    }

    static void track(PlushEntity doll, boolean loaded) {
        var level = doll.getLevel();
        if (loaded) {
            LOADED.computeIfAbsent(level, key -> new WeakHashMap<>()).put(doll, true);
            doll.clock = at(level, doll.getBlockPos());
        } else if (LOADED.containsKey(level)) {
            LOADED.get(level).remove(doll);
        }
    }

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
        // Forge exposes the raw GameEvent record. Value equality only compares the radius.
        var kind = e.getVanillaEvent();
        Level level = e.getLevel();
        if (level.isClientSide
                || !(kind == GameEvent.NOTE_BLOCK_PLAY.value()
                        || kind == GameEvent.JUKEBOX_PLAY.value()
                        || kind == GameEvent.JUKEBOX_STOP_PLAY.value())) {
            return;
        }
        var music = LEVELS.computeIfAbsent(level, ignored -> new Music());
        var pos = BlockPos.containing(e.getEventPosition());
        long now = level.getGameTime();
        if (kind == GameEvent.JUKEBOX_STOP_PLAY.value()) {
            music.changed |= music.records.remove(pos) != null;
        } else if (kind == GameEvent.JUKEBOX_PLAY.value()) {
            if (level.hasChunkAt(pos)
                    && level.getBlockEntity(pos) instanceof JukeboxBlockEntity box) {
                var player = box.getSongPlayer();
                var song = player.getSong();
                if (song == null || player.getTicksSinceSongStarted() >= song.lengthInTicks()) {
                    return;
                }
                var source = music.records.computeIfAbsent(pos, key -> new Source(key, now));
                source.last = now;
                var clock = new Dance(now - player.getTicksSinceSongStarted(), 12, -1);
                music.changed |= !source.clock.equals(clock);
                source.clock = clock;
            }
        } else {
            for (Source group : music.notes) {
                if (group.near(pos) && now - group.last <= MAX_GAP) {
                    var before = group.clock;
                    group.pulse(now);
                    music.changed |= !before.equals(group.clock);
                    return;
                }
            }
            music.notes.add(new Source(pos, now));
        }
    }

    public static void tick(LevelTickEvent.Post e) {
        Level level = e.level;
        if (level.isClientSide) {
            return;
        }
        long now = level.getGameTime();
        boolean sample = external && now % MusicSources.INTERVAL == 0;
        var music = LEVELS.get(level);
        if (music == null) {
            if (sample) updateListeners(level);
            return;
        }
        music.changed |= music.notes.removeIf(source -> now - source.last > MAX_GAP);
        music.changed |=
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
                                            || player.getTicksSinceSongStarted()
                                                    >= song.lengthInTicks();
                                });
        // Coalesce starts and stops in this tick. Idle worlds never poll individual dolls.
        if (music.changed || sample) {
            music.changed = false;
            updateListeners(level);
        }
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
