package dev.bapp;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;

/** One requested search of loaded objects. Never opens containers or loads chunks. */
final class PartnerLocator {
    private static Component status(String key,String detail) {
        return PartnerCommands.text("locate.state."+key).append(detail);
    }
    private static boolean same(FabricLedger ledger,UUID id,ItemStack stack) {
        return id.equals(FabricPartners.id(stack)) && ledger.matches(stack);
    }
    private static int slot(FabricLedger ledger,UUID id,Container items) {
        for(int i=0;i<items.getContainerSize();i++)
            if(same(ledger,id,items.getItem(i))) return i;
        return -1;
    }
    private static Component mark(ServerPlayer player,String key,BlockPos pos) {
        if(player.connection!=null && net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player,Marker.TYPE))
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                    new Marker(player.level().dimension().location(),pos));
        return status(key," · "+pos.toShortString());
    }
    static Component find(ServerPlayer p,UUID id) {
        var world=p.serverLevel();
        var ledger=FabricLedger.get(world);
        if(!ledger.contains(id) || !p.getUUID().equals(ledger.identity(id).getUUID("owner")))
            return PartnerCommands.text("bond_test.denied");
        if(ledger.parcels.contains(id.toString()))
            return status(ledger.automatic.containsKey(p.getUUID()) && ledger.automatic.get(p.getUUID()).contains(id)
                    ?"returning":"desk"," · /bapp mail");
        int i=slot(ledger,id,p.getInventory());
        if(i>=0) return status("inventory"," #"+(i+1));
        if(same(ledger,id,p.containerMenu.getCarried())) return status("cursor","");
        i=slot(ledger,id,p.getEnderChestInventory());
        if(i>=0) return status("ender"," #"+(i+1));
        if(ledger.placed(id)) {
            var anchor=ledger.anchor(id);
            var pos=BlockPos.of(anchor.getLong("pos"));
            if(world.dimension().location().toString().equals(anchor.getString("dimension"))
                    && pos.closerToCenterThan(p.position(),64) && world.hasChunkAt(pos)
                    && world.getBlockEntity(pos) instanceof PlushEntity doll && doll.validPlacement() && id.equals(FabricPartners.id(doll.copy())))
                return mark(p,"placed",pos);
        }
        for(var e:world.getEntities(p,p.getBoundingBox().inflate(64),e->e.distanceToSqr(p)<=4096
                && (e instanceof ItemEntity || e instanceof ItemFrame || e instanceof ServerPlayer))) {
            if(e instanceof ItemEntity item && same(ledger,id,item.getItem()))
                return mark(p,"drop",e.blockPosition());
            if(e instanceof ItemFrame frame && same(ledger,id,frame.getItem()))
                return mark(p,"frame",e.blockPosition());
            if(e instanceof ServerPlayer player && slot(ledger,id,player.getInventory())>=0)
                return mark(p,"held",e.blockPosition());
        }
        var found=container(world,p,ledger,id);
        return found==null?status("missing",""):mark(p,"container",found);
    }

    // Visit nearest chunks first. Never unpack loot, invoke a mod inventory or request a chunk.
    static BlockPos container(net.minecraft.server.level.ServerLevel world,net.minecraft.world.entity.player.Player p,
                              FabricLedger ledger,UUID id) {
        if(!ledger.contains(id) || !p.getUUID().equals(ledger.identity(id).getUUID("owner"))) return null;
        int budget=512;
        var center=p.chunkPosition();
        for(int r=0;r<=4;r++) for(int x=-r;x<=r;x++) for(int z=-r;z<=r;z++) {
            if(Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            var chunk=world.getChunkSource().getChunkNow(center.x+x,center.z+z);
            if(chunk==null) continue;
            for(var be:chunk.getBlockEntities().values()) {
                if(--budget<0) return null;
                if(!be.getBlockPos().closerToCenterThan(p.position(),64)
                        || !(be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity box)
                        || box.isRemoved() || box.getLootTable()!=null) continue;
                var type=box.getType();
                if(type!=net.minecraft.world.level.block.entity.BlockEntityType.CHEST
                        && type!=net.minecraft.world.level.block.entity.BlockEntityType.TRAPPED_CHEST
                        && type!=net.minecraft.world.level.block.entity.BlockEntityType.BARREL
                        && type!=net.minecraft.world.level.block.entity.BlockEntityType.SHULKER_BOX) continue;
                if(((dev.bapp.mixin.ContainerLock)box).bapp$lock().unlocksWith(ItemStack.EMPTY)
                        && slot(ledger,id,box)>=0) return box.getBlockPos();
            }
        }
        return null;
    }
}
