package dev.bapp.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.bapp.*;
import dev.bapp.core.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.resources.ResourceLocation;

/** Bake explicit source elements, never infer bone membership from baked quad ordering. */
final class MotionModels {
    private record Mesh(List<List<BakedQuad>> groups) {}

    private static final Map<String, Optional<Mesh>> CACHE = new HashMap<>();
    private static final MotionClip.Samples SAMPLES = new MotionClip.Samples();

    static void reload() {
        CACHE.clear();
        SAMPLES.clear();
    }

    static MotionClip.Pose sample(MotionClip.Track track, double time) {
        return SAMPLES.get(track, time);
    }

    static boolean compatible(String target, MusicWheel.Action action) {
        return !action.clip().hasParts() || mesh(target, action).isPresent();
    }

    private static Optional<Mesh> mesh(String target, MusicWheel.Action action) {
        return CACHE.computeIfAbsent(
                target + "/" + action.id(),
                key -> {
                    try {
                        var mc = Minecraft.getInstance();
                        var path =
                                ResourceLocation.fromNamespaceAndPath(
                                        Bapp.ID, "models/block/" + target + ".json");
                        byte[] bytes;
                        try (var input = mc.getResourceManager().open(path)) {
                            bytes = input.readAllBytes();
                        }
                        var definition = Motions.catalogue().entries().get(action.id());
                        if (definition == null
                                || !Motions.fingerprint(bytes)
                                        .equals(definition.models().get(target))) {
                            throw new IllegalArgumentException(
                                    "Active resource model differs from reviewed binding");
                        }
                        if (!PlushMaterials.layers(
                                        ResourceLocation.fromNamespaceAndPath(Bapp.ID, target))
                                .isEmpty()) {
                            throw new IllegalArgumentException(
                                    "Part clips require a single model layer");
                        }
                        var model =
                                BlockModel.fromString(new String(bytes, StandardCharsets.UTF_8));
                        var groups = new ArrayList<List<BakedQuad>>();
                        for (int i = 0; i <= action.clip().parts().size(); i++) {
                            groups.add(new ArrayList<>());
                        }
                        var bakery = new FaceBakery();
                        var elements = model.getElements();
                        for (int i = 0; i < elements.size(); i++) {
                            int group = 0;
                            for (int p = 0; p < action.clip().parts().size(); p++) {
                                var part = action.clip().parts().get(p);
                                if (i >= part.first() && i < part.end()) {
                                    group = p + 1;
                                    break;
                                }
                            }
                            var element = elements.get(i);
                            for (var face : element.faces.entrySet()) {
                                var sprite =
                                        mc.getTextureAtlas(
                                                        net.minecraft.client.renderer.texture
                                                                .TextureAtlas.LOCATION_BLOCKS)
                                                .apply(
                                                        model.getMaterial(face.getValue().texture())
                                                                .texture());
                                groups.get(group)
                                        .add(
                                                bakery.bakeQuad(
                                                        element.from,
                                                        element.to,
                                                        face.getValue(),
                                                        sprite,
                                                        face.getKey(),
                                                        BlockModelRotation.X0_Y0,
                                                        element.rotation,
                                                        element.shade));
                            }
                        }
                        return Optional.of(new Mesh(groups.stream().map(List::copyOf).toList()));
                    } catch (Exception e) {
                        com.mojang.logging.LogUtils.getLogger()
                                .warn(
                                        "Disabled BAPP motion {} on {} until resource reload: {}",
                                        action.id(),
                                        target,
                                        e.toString());
                        return Optional.empty();
                    }
                });
    }

    /** Blockbench free-model XYZ Euler order means Rz * Ry * Rx for column vectors. */
    static void transform(PoseStack poses, MotionClip.Pose pose) {
        var p = pose.pivot();
        var t = pose.position();
        var r = pose.rotation();
        var s = pose.scale();
        poses.translate((p.x() + t.x()) / 16, (p.y() + t.y()) / 16, (p.z() + t.z()) / 16);
        poses.mulPose(Axis.ZP.rotationDegrees((float) r.z()));
        poses.mulPose(Axis.YP.rotationDegrees((float) r.y()));
        poses.mulPose(Axis.XP.rotationDegrees((float) r.x()));
        poses.scale((float) s.x(), (float) s.y(), (float) s.z());
        poses.translate(-p.x() / 16, -p.y() / 16, -p.z() / 16);
    }

    static void draw(
            String target,
            MusicWheel.Action action,
            double time,
            PoseStack poses,
            VertexConsumer buffer,
            int light,
            int overlay) {
        var mesh = mesh(target, action).orElseThrow();
        for (int group = 0; group < mesh.groups.size(); group++) {
            if (mesh.groups.get(group).isEmpty()) {
                continue;
            }
            if (group > 0) {
                poses.pushPose();
                transform(poses, sample(action.clip().parts().get(group - 1).track(), time));
            }
            for (var quad : mesh.groups.get(group)) {
                buffer.putBulkData(poses.last(), quad, 1, 1, 1, 1, light, overlay);
            }
            if (group > 0) {
                poses.popPose();
            }
        }
    }

    private MotionModels() {}
}
