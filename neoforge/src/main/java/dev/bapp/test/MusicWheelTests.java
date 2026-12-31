package dev.bapp.test;

import dev.bapp.Bapp;
import dev.bapp.MotionDraft;
import dev.bapp.Motions;
import dev.bapp.core.*;
import dev.bapp.core.MotionClip.*;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class MusicWheelTests {
    private static final String SAMPLE =
            """
            {"version":1,"action":{"id":"turn","targets":["rio"],"playback":"ONCE","clip":{
              "seconds":2,"parts":[],"root":{"pivot":{"x":8,"y":8,"z":8},
              "position":[],"scale":[],"rotation":[
                {"time":0,"value":{"x":0,"y":-20,"z":0}},
                {"time":1,"value":{"x":0,"y":30,"z":0}}]}}}}
            """;

    @GameTest(template = "empty")
    public static void sharedClipSamples(GameTestHelper h) {
        var track = MotionDraft.read(new StringReader(SAMPLE), Map.of("rio", 158)).clip().root();
        var samples = new MotionClip.Samples();
        var dance = new Dance.Samples();
        var clock = new Dance(0, 12, -1);
        for (int count : new int[] {50, 100, 300}) {
            int misses = 0;
            for (int frame = 0; frame < 120; frame++) {
                double time = frame / 60.0;
                var expected = track.sample(time);
                var pose = samples.get(track, time);
                h.assertTrue(pose.equals(expected), "clip drift");
                for (int i = 0; i < count; i++) {
                    if (samples.get(track, time) != pose) {
                        misses++;
                    }
                    h.assertTrue(dance.get(Dance.IDLE, frame, 0) == Dance.REST, "idle pose");
                    h.assertTrue(
                            dance.get(clock, frame, .5f).equals(clock.sample(frame, .5f)),
                            "dance drift");
                }
            }
            h.assertTrue(misses == 0, "shared clip recomputed");
        }
        var before = samples.get(track, .25);
        samples.clear();
        h.assertTrue(
                samples.get(track, .25) != before && samples.get(track, .25).equals(before),
                "reload");
        for (int i = 0; i < 300; i++) {
            var other = new Track(track.pivot(), track.position(), track.rotation(), track.scale());
            h.assertTrue(samples.get(other, .75).equals(other.sample(.75)), "overflow drift");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void musicWheelChoices(GameTestHelper h) {
        var special = MotionDraft.read(new StringReader(SAMPLE), Map.of("rio", 158));
        var actions = new ArrayList<MusicWheel.Action>();
        actions.add(special);
        for (int i = 0; i < 7; i++) {
            actions.add(
                    new MusicWheel.Action(
                            "shared_" + i,
                            Set.of("*"),
                            MusicWheel.Playback.MUSIC_LOOP,
                            special.clip()));
        }
        var wheel = new MusicWheel(actions);
        var exact = wheel.layout("haruka", MusicWheel.DEFAULT_CAPACITY);
        var full = wheel.layout("rio", MusicWheel.DEFAULT_CAPACITY);
        h.assertTrue(
                exact.slots() == 8 && exact.more().isEmpty() && !exact.ring().contains(special),
                "scope");
        h.assertTrue(full.slots() == 8 && full.more().equals(actions.subList(6, 8)), "overflow");
        h.assertTrue(wheel.layout("rio", 9).more().isEmpty(), "adjustable capacity");
        h.assertTrue(
                new MusicWheel.Action("turn-2", Set.of("koyuki-ice"), special.clip())
                        .applies("koyuki-ice"),
                "hyphenated variant");
        h.assertTrue(
                full.hit(0, 0, 2, 10) == -1
                        && full.hit(0, -6, 2, 10) == 0
                        && full.hit(6, 0, 2, 10) == 2
                        && full.hit(-6, -6, 2, 10) == 7
                        && full.hit(11, 0, 2, 10) == -1,
                "wheel sectors");
        h.assertTrue(
                wheel.resolve("rio", "turn") == special
                        && wheel.resolve("haruka", "turn").clip() == null
                        && wheel.resolve("rio", "missing").clip() == null
                        && wheel.resolve("rio", null).clip() == null,
                "fallback");
        h.assertTrue(
                special.oneShot() && wheel.resolve("rio", "shared_0").musicLoop(),
                "playback types");
        Collections.reverse(actions);
        h.assertTrue(new MusicWheel(actions).resolve("rio", "turn") == special, "stable selection");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void musicWheelTiming(GameTestHelper h) {
        var action = MotionDraft.read(new StringReader(SAMPLE), Map.of("rio", 158));
        var clip = action.clip();
        Dance clock = new Dance(100, 12, -1);
        var time = clip.time(clock, 109, 1).orElseThrow();
        var pose = clip.root().sample(time);
        h.assertTrue(
                pose.rotation().y() == 5
                        && pose.scale().x() == 1
                        && clip.root().sample(1.9).rotation().y() == 30,
                "interpolation");
        h.assertTrue(
                clip.root().sample(-.01).rotation().y() == 0
                        && clip.root().sample(-.01).position().y() == 0,
                "keys before their start use neutral pose");
        h.assertTrue(
                clip.time(clock, 140, 0).isEmpty()
                        && clip.time(clock, 99, 0).isEmpty()
                        && clip.time(Dance.IDLE, 10, 0).isEmpty()
                        && clip.time(clock.stopping(115), 115, 0).isEmpty(),
                "once");
        h.assertTrue(
                action.time(Dance.IDLE, 100, 139, 0).orElseThrow() == 1.95
                        && action.time(Dance.IDLE, 100, 140, 0).isEmpty(),
                "one shot without music");
        var loop = new MusicWheel.Action("loop", Set.of("*"), MusicWheel.Playback.MUSIC_LOOP, clip);
        h.assertTrue(
                Math.abs(loop.time(new Dance(100, 12, -1), 100, 141, 0).orElseThrow() - 0.05) < 1e-9
                        && loop.time(new Dance(100, 12, 140), 100, 140, 0).isEmpty(),
                "music loop timing");
        var track = clip.root();
        var parts = List.of(new Part(4, 24, track), new Part(24, 148, track));
        var bound = new MotionClip(2, track, parts);
        rejects(h, () -> new MusicWheel.Action("test", Set.of("*"), bound));
        rejects(h, () -> new MusicWheel.Action("test", Set.of(), clip));
        rejects(h, () -> new MusicWheel(List.of(action, action)));
        rejects(h, () -> new MotionClip(2, track, parts.reversed()));
        rejects(h, () -> new MotionClip(121, track, parts));
        rejects(h, () -> new Vec(4097, 0, 0));
        var lf = "test\nmodel".getBytes(StandardCharsets.UTF_8);
        var crlf = "test\r\nmodel".getBytes(StandardCharsets.UTF_8);
        h.assertTrue(Motions.fingerprint(lf).equals(Motions.fingerprint(crlf)), "model EOL");
        rejects(h, () -> MotionDraft.read(new StringReader(SAMPLE), Map.of("haruka", 160)));
        rejects(
                h,
                () ->
                        MotionDraft.read(
                                new StringReader(SAMPLE.replace("\"version\":1", "\"version\":2")),
                                Map.of("rio", 158)));
        h.succeed();
    }

    private static void rejects(GameTestHelper h, Runnable task) {
        try {
            task.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        h.fail("Invalid motion accepted");
    }
}
