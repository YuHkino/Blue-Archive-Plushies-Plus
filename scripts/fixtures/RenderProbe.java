package dev.bapp.client;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.*;
import dev.bapp.core.Dance;
import dev.bapp.core.Press;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;

// CPU only: model face counts with surrogate quads, no textures, GL, game or client bootstrap.
public final class RenderProbe {
    static final Dance.Samples samples = new Dance.Samples();
    static final Dance clock = new Dance(0, 10, -1);
    static final List<List<BakedQuad>> models = new ArrayList<>();
    static final List<SimpleBakedModel> baked = new ArrayList<>();

    static int frame(
            ByteBufferBuilder bytes,
            int n,
            int frame,
            boolean moving,
            boolean reuse,
            byte[] snapshot) {
        var poses = new PoseStack();
        var buffer =
                new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        for (int i = 0; i < n; i++) {
            var pose = moving ? samples.get(clock, frame / 3, frame % 3 / 3f) : Dance.REST;
            poses.pushPose();
            poses.translate(i % 20 + .5, 0, i / 20 + .5);
            if (pose.degrees() != 0) {
                poses.mulPose(com.mojang.math.Axis.YP.rotationDegrees(pose.degrees()));
            }
            if (pose.width() != 1) {
                poses.scale(pose.width(), pose.height(), pose.width());
            }
            poses.translate(-.5, 0, -.5);
            var faces = models.get(i % models.size());
            int light = snapshot == null ? 15728880 : (i % 16) * 16 | ((i * 7 % 16) * 16 << 16);
            if (reuse && !moving) {
                IdleQuads.draw(baked.get(i % models.size()), poses.last(), buffer, light, 655360);
            } else {
                for (var q : faces) {
                    buffer.putBulkData(poses.last(), q, 1, 1, 1, 1, light, 655360, true);
                }
            }
            poses.popPose();
        }
        try (var mesh = buffer.buildOrThrow()) {
            var vertices = mesh.vertexBuffer();
            if (snapshot != null) {
                vertices.duplicate().get(snapshot);
            }
            return vertices.remaining();
        }
    }

    static void compare(
            ByteBufferBuilder bytes, java.io.Writer out, com.sun.management.ThreadMXBean bean)
            throws Exception {
        int nModels = models.size();
        var press = new Press(0, -1);
        if (!IdleQuads.settled(Dance.IDLE, Press.IDLE, 0)
                || IdleQuads.settled(clock, Press.IDLE, 100)
                || IdleQuads.settled(Dance.IDLE, press, 100)
                || IdleQuads.settled(clock.stopping(1), Press.IDLE, Dance.TAIL_TICKS)
                || !IdleQuads.settled(clock.stopping(1), Press.IDLE, Dance.TAIL_TICKS + 1)
                || IdleQuads.settled(Dance.IDLE, press.stopping(1), Press.RELEASE_TICKS)
                || !IdleQuads.settled(Dance.IDLE, press.stopping(1), Press.RELEASE_TICKS + 1)) {
            throw new AssertionError("Idle boundary");
        }
        for (var faces : models) {
            var sides = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
            int index = 0;
            for (var d : Direction.values()) {
                sides.put(d, List.of(faces.get(index++)));
            }
            baked.add(
                    new SimpleBakedModel(
                            faces.subList(index, faces.size()),
                            sides,
                            false,
                            false,
                            false,
                            null,
                            null,
                            null));
        }
        for (boolean moving : new boolean[] {false, true, false}) {
            int count = frame(bytes, nModels, 123, moving, false, null);
            byte[] expected = new byte[count], actual = new byte[count];
            if (frame(bytes, nModels, 123, moving, false, expected) != count
                    || frame(bytes, nModels, 123, moving, true, actual) != count
                    || !Arrays.equals(expected, actual)) {
                throw new AssertionError("Vertex mismatch");
            }
            out.write("matched models=" + nModels + " moving=" + moving + " bytes=" + count + "\n");
        }
        for (int n : new int[] {50, 100}) {
            for (int i = 0; i < 100; i++) {
                frame(bytes, n, i, false, i % 2 == 0, null);
            }
            for (int round = 0; round < 3; round++) {
                long[][] times = new long[2][60];
                long[] allocated = new long[2];
                for (int i = 0; i < 60; i++) {
                    for (int j = 0; j < 2; j++) {
                        int mode = (i + j + round) % 2;
                        long start = bean.getCurrentThreadAllocatedBytes();
                        long t = System.nanoTime();
                        frame(bytes, n, i, false, mode == 1, null);
                        times[mode][i] = System.nanoTime() - t;
                        allocated[mode] += bean.getCurrentThreadAllocatedBytes() - start;
                    }
                }
                for (int mode = 0; mode < 2; mode++) {
                    var ns = times[mode];
                    Arrays.sort(ns);
                    out.write(
                            "n="
                                    + n
                                    + " round="
                                    + round
                                    + " reuse="
                                    + mode
                                    + " allocated="
                                    + allocated[mode] / 60
                                    + " us="
                                    + ns[29] / 1000
                                    + "/"
                                    + ns[56] / 1000
                                    + "\n");
                }
                out.flush();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of("src/main/resources");
        for (String id :
                JsonParser.parseString(Files.readString(root.resolve("bapp/plushies.json")))
                        .getAsJsonObject()
                        .keySet()) {
            var path =
                    root.resolve("assets/blue_archive_plushies_plus/models/block/" + id + ".json");
            var quads = new ArrayList<BakedQuad>();
            for (var e :
                    JsonParser.parseString(Files.readString(path))
                            .getAsJsonObject()
                            .getAsJsonArray("elements")) {
                var part = e.getAsJsonObject();
                for (String face : part.getAsJsonObject("faces").keySet()) {
                    int[] data = new int[32];
                    var direction = Objects.requireNonNull(Direction.byName(face));
                    int axis = direction.getAxis().ordinal();
                    for (int i = 0; i < 4; i++) {
                        for (int j = 0; j < 3; j++) {
                            boolean high =
                                    j == axis
                                            ? direction.getAxisDirection()
                                                    == Direction.AxisDirection.POSITIVE
                                            : (j == (axis + 1) % 3 ? i == 1 || i == 2 : i >= 2);
                            data[i * 8 + j] =
                                    Float.floatToIntBits(
                                            part.getAsJsonArray(high ? "to" : "from")
                                                            .get(j)
                                                            .getAsFloat()
                                                    / 16);
                        }
                        data[i * 8 + 3] = -1;
                    }
                    quads.add(new BakedQuad(data, -1, direction, null, true));
                }
            }
            if (quads.isEmpty()) {
                throw new IllegalStateException(id);
            }
            models.add(quads);
        }
        var bean =
                (com.sun.management.ThreadMXBean)
                        java.lang.management.ManagementFactory.getThreadMXBean();
        try (var out = Files.newBufferedWriter(Path.of("render.txt"));
                var bytes = new ByteBufferBuilder(1 << 20)) {
            if (args.length > 0 && args[0].equals("compare")) {
                compare(bytes, out, bean);
            } else {
                for (int n : new int[] {50, 100, 300}) {
                    for (boolean moving : new boolean[] {false, true}) {
                        long[] elapsed = new long[120];
                        int size = 0;
                        long allocated = 0;
                        for (int i = -40; i < elapsed.length; i++) {
                            if (i == 0) {
                                allocated = bean.getCurrentThreadAllocatedBytes();
                            }
                            long t = System.nanoTime();
                            int count = frame(bytes, n, i + 100, moving, false, null);
                            long end = System.nanoTime();
                            if (i >= 0) {
                                elapsed[i] = end - t;
                            }
                            if (size != 0 && size != count) {
                                throw new IllegalStateException();
                            }
                            size = count;
                        }
                        allocated =
                                (bean.getCurrentThreadAllocatedBytes() - allocated)
                                        / elapsed.length;
                        Arrays.sort(elapsed);
                        out.write(
                                "n="
                                        + n
                                        + " dance="
                                        + moving
                                        + " bytes="
                                        + size
                                        + " heapAlloc="
                                        + allocated
                                        + " us="
                                        + elapsed[59] / 1000
                                        + "/"
                                        + elapsed[113] / 1000
                                        + "/"
                                        + elapsed[118] / 1000
                                        + "/"
                                        + elapsed[119] / 1000
                                        + "\n");
                        out.flush();
                    }
                }
            }
            out.write("complete\n");
        }
    }
}
