package dev.bapp;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

record Marker(ResourceLocation dimension,BlockPos pos) implements CustomPacketPayload {
    static final Type<Marker> TYPE=new Type<>(Bapp.id("location_hint"));
    static final StreamCodec<RegistryFriendlyByteBuf,Marker> CODEC=StreamCodec.composite(
            ResourceLocation.STREAM_CODEC,Marker::dimension,BlockPos.STREAM_CODEC,Marker::pos,Marker::new);
    public Type<Marker> type() { return TYPE; }
}
