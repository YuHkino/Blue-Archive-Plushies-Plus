package dev.bapp;

import dev.bapp.core.Dance;
import dev.bapp.core.MusicSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class MusicCompatTests {
    @GameTest(template = "empty")
    public static void snapshot(GameTestHelper h) {
        var sources = new MusicSources();
        Object moving = new Object(), other = new Object();
        h.assertTrue(sources.refresh(32), "first poll");
        sources.playing(moving, -.5, 0, .5, 100);
        var first = sources.at(15.5, 0, .5);
        h.assertTrue(
                first.beat() == 12 && first.start() == 32 && first.equals(sources.at(-16.5, 0, .5)),
                "shared clock");
        h.assertTrue(
                sources.at(15.5, 1, .5) == Dance.IDLE && !sources.refresh(38), "range and cache");
        h.assertTrue(sources.refresh(40), "next poll");
        sources.playing(moving, 17, 0, .5, 16);
        sources.playing(other, 18, 0, .5, 2);
        h.assertTrue(
                sources.at(0, 0, .5) == Dance.IDLE && sources.at(17, 0, .5).equals(first),
                "motion");
        h.assertTrue(
                sources.at(18, 0, .5).start() == 40 && sources.at(17.5, 0, .5).equals(first),
                "nearest and tie");
        sources.refresh(48);
        sources.playing(other, 18, 0, .5, 2);
        h.assertTrue(sources.at(21, 0, .5) == Dance.IDLE, "speaker range");
        sources.refresh(56);
        sources.playing(moving, 17, 0, .5, 16);
        h.assertTrue(sources.at(17, 0, .5).start() == 56, "restart");
        sources.refresh(64);
        h.assertTrue(sources.at(17, 0, .5) == Dance.IDLE, "stop");
        h.succeed();
    }

    private static BlockEntity place(GameTestHelper h, String id, BlockPos pos) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        var device = h.getLevel().getBlockEntity(pos);
        h.assertTrue(device != null, "missing device " + id);
        return device;
    }

    // Real optional mods in a dedicated fixture. Set server state only, without audio URLs.
    @GameTest(template = "empty", batch = "music")
    public static void devices(GameTestHelper h) throws ReflectiveOperationException {
        var world = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1, 2, 1));
        var probe = new ExternalMusic();
        boolean net = ModList.get().isLoaded("netmusic"),
                imp = ModList.get().isLoaded("iammusicplayer");
        h.assertTrue(probe.sample(world, pos, 0) == Dance.IDLE, "unexpected active music");
        if (net) {
            var player = place(h, "netmusic:music_player", pos.east());
            var start = player.getClass().getMethod("setPlay", boolean.class);
            var duration = player.getClass().getMethod("setCurrentTime", int.class);
            start.invoke(player, true);
            duration.invoke(player, 300);
            h.assertTrue(probe.sample(world, pos, 8).beat() == 12, "NetMusic start");
            h.assertTrue(probe.sample(world, pos.west(16), 8) == Dance.IDLE, "NetMusic range");
            h.assertTrue(
                    !Music.disc(world, pos, "minecraft:music_disc_cat"),
                    "external source matched disc");
            start.invoke(player, false);
            h.assertTrue(probe.sample(world, pos, 16) == Dance.IDLE, "NetMusic stop");
            world.removeBlock(pos.east(), false);
            var speaker = place(h, "netmusic:big_megaphone", pos.east());
            var tag = new CompoundTag();
            tag.putInt("MaxRange", 4);
            tag.putBoolean("Broadcasting", true);
            speaker.loadCustomOnly(tag, world.registryAccess());
            h.assertTrue(probe.sample(world, pos, 24).beat() == 12, "megaphone start");
            h.assertTrue(probe.sample(world, pos.west(8), 24) == Dance.IDLE, "megaphone range");
            world.removeBlock(pos.east(), false);
            h.assertTrue(probe.sample(world, pos, 32) == Dance.IDLE, "megaphone removal");
        }
        if (imp) {
            probe = new ExternalMusic();
            var box = place(h, "iammusicplayer:boombox", pos.south());
            var play = box.getClass().getMethod("setRingerPlaying", boolean.class);
            box.getClass().getMethod("ringerTick").invoke(box);
            // Empty boxes reject setPlaying(true). Restore only the persisted flag for this tick.
            var data = box.getClass().getMethod("getBoomboxData").invoke(box);
            var tag = new CompoundTag();
            tag.putBoolean("Playing", true);
            data.getClass()
                    .getMethod("load", CompoundTag.class, boolean.class, boolean.class)
                    .invoke(data, tag, true, true);
            box.getClass().getMethod("addRingerInRingManager").invoke(box);
            h.assertTrue(
                    Boolean.TRUE.equals(box.getClass().getMethod("isPlaying").invoke(box)),
                    "IMP fixture flag");
            try {
                h.assertTrue(probe.sample(world, pos, 24).beat() == 12, "IMP start");
                h.assertTrue(probe.sample(world, pos.north(17), 24) == Dance.IDLE, "IMP range");
            } finally {
                play.invoke(box, false);
            }
            h.assertTrue(probe.sample(world, pos, 32) == Dance.IDLE, "IMP stop");
            world.removeBlock(pos.south(), false);
        }
        System.out.println("BAPP music fixture: netmusic=" + net + ", iammusicplayer=" + imp);
        if (!net) {
            h.succeed();
            return;
        }

        var device = place(h, "netmusic:music_player", pos.east());
        device.getClass().getMethod("setPlay", boolean.class).invoke(device, true);
        device.getClass().getMethod("setCurrentTime", int.class).invoke(device, 300);
        var state = Bapp.PLUSHIES.get("hina").get().getBlock().defaultBlockState();
        var first = new PlushEntity(pos, state);
        var second = new PlushEntity(pos.west(), state);
        h.runAfterDelay(
                10,
                () -> {
                    first.updateMusic(world);
                    h.assertTrue(
                            first.clock().beat() == 12 && first.clock().stop() < 0,
                            "active music condition");
                    h.runAfterDelay(
                            8,
                            () -> {
                                second.updateMusic(world);
                                h.assertTrue(
                                        second.clock().equals(first.clock()), "late join clock");
                                var copy = new PlushEntity(pos, state);
                                copy.loadWithComponents(
                                        first.getUpdateTag(world.registryAccess()),
                                        world.registryAccess());
                                h.assertTrue(copy.clock().equals(first.clock()), "public sync tag");
                                world.removeBlock(pos.east(), false);
                                h.runAfterDelay(
                                        10,
                                        () -> {
                                            first.updateMusic(world);
                                            h.assertTrue(first.clock().stop() >= 0, "stop tail");
                                            h.succeed();
                                        });
                            });
                });
    }
}
