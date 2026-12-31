package dev.bapp;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

record Marker(ResourceLocation dimension, UUID serial, List<Target> targets)
        implements CustomPacketPayload {
    static final int MAX = 16;

    record Target(BlockPos pos, int entity) {}

    Marker {
        if (targets.size() > MAX) {
            throw new IllegalArgumentException("Too many locator targets");
        }
        targets = List.copyOf(targets);
    }

    static final Type<Marker> TYPE = new Type<>(Bapp.id("location_hint_v2"));
    static final StreamCodec<RegistryFriendlyByteBuf, Marker> CODEC =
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
                        return new Marker(dimension, serial, list);
                    });

    public Type<Marker> type() {
        return TYPE;
    }
}
