package dev.bapp;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

record TabletMarker(ResourceLocation dimension, UUID serial, List<Target> targets) {
    static final int MAX = 16;

    record Target(BlockPos pos, int entity) {}

    TabletMarker {
        if (targets.size() > MAX) {
            throw new IllegalArgumentException("Too many locator targets");
        }
        targets = List.copyOf(targets);
    }

    static final StreamCodec<FriendlyByteBuf, TabletMarker> CODEC =
            StreamCodec.of(
                    (b, m) -> {
                        b.writeResourceLocation(m.dimension);
                        b.writeUUID(m.serial);
                        b.writeByte(m.targets.size());
                        for (var target : m.targets) {
                            b.writeBlockPos(target.pos());
                            b.writeVarInt(target.entity());
                        }
                    },
                    b -> {
                        var dimension = b.readResourceLocation();
                        var serial = b.readUUID();
                        int count = b.readUnsignedByte();
                        if (count > MAX) {
                            throw new IllegalArgumentException("Too many locator targets");
                        }
                        var list = new ArrayList<Target>();
                        for (int i = 0; i < count; i++) {
                            list.add(new Target(b.readBlockPos(), b.readVarInt()));
                        }
                        return new TabletMarker(dimension, serial, list);
                    });
}
