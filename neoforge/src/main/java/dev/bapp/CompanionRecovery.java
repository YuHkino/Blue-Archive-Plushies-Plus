package dev.bapp;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A lost sighting is evidence for investigation, not proof of destruction. */
final class CompanionRecovery {
    private CompanionRecovery() {}

    static ItemStack checked(CompanionLedger ledger,Player player,String id,CompoundTag row,String field) {
        var stack=ItemStack.parseOptional(player.registryAccess(),row.getCompound(field));
        if(!ledger.registry.matches(stack) || !id.equals(ServiceDesk.key(stack))
                || !Companions.role(stack).equals(row.getString("role"))) return ItemStack.EMPTY;
        var holder=Companions.holder(stack);
        if(holder!=null && !holder.toString().equals(row.getString("owner"))) return ItemStack.EMPTY;
        return stack;
    }

    static boolean restore(CompanionLedger ledger,Player player,String id,CompoundTag row) {
        if(!"unknown".equals(row.getString("state")) || !player.getStringUUID().equals(row.getString("owner"))
                || !row.contains("backup") || ledger.reserved(id) || !player.isAlive() || player.isSpectator()) return false;
        var stack=checked(ledger,player,id,row,"backup");
        if(stack.isEmpty() || ledger.presence.partialCount()>0 || ledger.presence.offline(id) || CompanionSearch.unsafeToRestore(player,Companions.id(stack))) return false;
        if(ledger.presence.anchored((ServerLevel)player.level(),Companions.id(stack))
                || !clear(player,Companions.id(stack),row)) return false;

        // Stage the serialized parcel first. A failed check or serialization must not invalidate the original.
        long current=ledger.generation(id);
        if(current==Long.MAX_VALUE) return false;
        Companions.setGeneration(stack,current+1);
        var parcel=stack.save(player.registryAccess());
        if(!ledger.journal.begin(id,"restore",player.getUUID(),row.getCompound("backup"),(CompoundTag)parcel)) return false;
        ledger.advance(id);
        ledger.registry.observe(stack);
        row.putBoolean("restored",true);
        row.put("parcel",parcel);
        row.remove("backup");
        if(!row.contains("ticket")) row.putString("ticket",UUID.randomUUID().toString());
        row.putString("state","safe");
        ledger.journal.commit(id,null);
        return true;
    }

    private static boolean clear(Player player,UUID serial,CompoundTag row) {
        UUID entity;
        BlockPos pos;
        try {
            entity=UUID.fromString(row.getString("entity"));
            pos=lastPosition(row);
        } catch(IllegalArgumentException e) { return false; }
        boolean checked=false;
        for(var world:player.getServer().getAllLevels()) {
            var search=new CompanionSearch(world,serial);
            var original=world.getEntity(entity);
            if(original!=null && !search.find(original).isEmpty()) return false;
            if(world.dimension().location().toString().equals(row.getString("world"))) {
                if(!world.hasChunkAt(pos) || !world.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos))
                        || search.near(pos,CompanionSearch.RADIUS) || search.probe.incomplete()) return false;
                checked=true;
            }
        }
        if(!checked) return false;
        var level=(ServerLevel)player.level();
        var search=new CompanionSearch(level,serial);
        return !search.near(player.blockPosition(),CompanionSearch.RADIUS) && !search.probe.incomplete();
    }

    private static BlockPos lastPosition(CompoundTag row) {
        if(row.contains("block",net.minecraft.nbt.Tag.TAG_LONG)) return BlockPos.of(row.getLong("block"));
        // dev.29 only stored BlockPos.toShortString().
        var parts=row.getString("pos").split(", *");
        if(parts.length!=3) throw new IllegalArgumentException("Invalid loss position");
        return new BlockPos(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),Integer.parseInt(parts[2]));
    }
}
