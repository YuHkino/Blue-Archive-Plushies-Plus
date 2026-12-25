package dev.bapp;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Private evidence only. Never send last-known positions or offline inventories to the client. */
final class CompanionPresence {
    private final CompanionLedger ledger;
    private final CompoundTag offline,anchors,partial;

    int partialCount() { return partial.size(); }
    // Multiple offline players can carry the same UUID. Clearing one must not clear the other.
    private final Map<String,Set<String>> witnesses=new HashMap<>();

    CompanionPresence(CompanionLedger ledger,CompoundTag root) {
        this.ledger=ledger;
        offline=root.getCompound("offline");
        partial=root.getCompound("partialOffline");
        anchors=root.getCompound("anchors");
        for(String owner:offline.getAllKeys()) index(owner);
    }

    private void index(String owner) {
        for(String id:offline.getCompound(owner).getAllKeys())
            witnesses.computeIfAbsent(id,key->new HashSet<>()).add(owner);
    }

    int clean(boolean apply) {
        int count=0;
        for(String owner:new ArrayList<>(offline.getAllKeys())) {
            if(!offline.contains(owner,net.minecraft.nbt.Tag.TAG_COMPOUND)) continue;
            var entries=offline.getCompound(owner);
            for(String id:new ArrayList<>(entries.getAllKeys())) {
                if(!entries.contains(id,net.minecraft.nbt.Tag.TAG_LONG) || ledger.safety.blocked(id)
                        || !JournalFiles.canonical(id) || entries.getLong(id)<0) continue;
                if(ledger.retired(id) || entries.getLong(id)<ledger.generation(id)) {
                    count++;
                    if(apply) entries.remove(id);
                }
            }
            if(entries.isEmpty() && apply) offline.remove(owner);
        }
        if(apply) {
            witnesses.clear();
            for(String owner:offline.getAllKeys()) index(owner);
            ledger.setDirty();
        }
        return count;
    }

    void save(CompoundTag root) {
        root.put("offline",offline.copy());
        root.put("partialOffline",partial.copy());
        root.put("anchors",anchors.copy());
    }

    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(event.getEntity().level() instanceof ServerLevel level) {
            var ledger=CompanionLedger.get(level);
            ledger.presence.clear(event.getEntity());
            ledger.journal.login(event.getEntity());
        }
    }

    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity().level() instanceof ServerLevel level)
            CompanionLedger.get(level).presence.remember(event.getEntity());
    }

    void clear(Player player) {
        if(partial.contains(player.getStringUUID())) {
            partial.remove(player.getStringUUID());
            ledger.setDirty();
        }
        if(offline.contains(player.getStringUUID())) {
            String owner=player.getStringUUID();
            for(String id:offline.getCompound(owner).getAllKeys()) {
                var others=witnesses.get(id);
                if(others!=null && others.remove(owner) && others.isEmpty()) witnesses.remove(id);
            }
            offline.remove(owner);
            ledger.setDirty();
        }
    }

    void remember(Player player) {
        clear(player);
        var items=new CompoundTag();
        // Logout fires before menu removal. Cursors and workstation inputs may drop afterwards.
        var probe=new StorageProbe(item->{
            if(item.getItem() instanceof PlushItem && Companions.id(item)!=null)
                items.putLong(Companions.id(item).toString(),Companions.generation(item));
            return false;
        });
        probe.container(player.getInventory());
        probe.container(player.getEnderChestInventory());
        probe.entity(player);
        if(probe.incomplete()) {
            partial.putBoolean(player.getStringUUID(),true);
            ledger.setDirty();
        }
        if(items.isEmpty()) return;
        offline.put(player.getStringUUID(),items);
        index(player.getStringUUID());
        ledger.setDirty();
    }

    boolean offline(String id) {
        if(!partial.isEmpty() && partial.contains(ledger.registry.owner(id))) return true;
        for(String player:witnesses.getOrDefault(id,Set.of())) {
            var items=offline.getCompound(player);
            if(items.contains(id) && items.getLong(id)>=ledger.generation(id)) return true;
        }
        return false;
    }

    void anchored(ServerLevel level,ItemStack stack,BlockPos pos,ItemFrame frame) {
        UUID serial=Companions.id(stack);
        if(serial==null || !ledger.registry.matches(stack)) return;
        ledger.registry.observe(stack);
        String id=serial.toString();
        var point=new CompoundTag();
        point.putString("world",level.dimension().location().toString());
        point.putLong("pos",pos.asLong());
        if(frame!=null) {
            point.putUUID("frame",frame.getUUID());
            frame.getPersistentData().putUUID(Bapp.ID+":frame_serial",serial);
        }
        if(point.equals(anchors.get(id))) return;
        if(anchors.contains(id)) {
            var old=anchors.getCompound(id);
            if(frame==null || !old.hasUUID("frame") || !old.getUUID("frame").equals(frame.getUUID())) {
                ledger.safety.hold(id,"multiple_anchors");
                return;
            }
        }
        anchors.put(id,point);
        ledger.setDirty();
    }

    boolean confirmedAnchor(ServerLevel level,UUID serial) {
        if(!anchors.contains(serial.toString())) return false;
        var point=anchors.getCompound(serial.toString());
        var pos=BlockPos.of(point.getLong("pos"));
        for(var world:level.getServer().getAllLevels()) {
            if(!world.dimension().location().toString().equals(point.getString("world"))) continue;
            if(!world.hasChunkAt(pos) || point.hasUUID("frame")
                    && !world.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos))) return false;
            return anchored(level,serial);
        }
        return false;
    }

    /** Recheck a known anchor in any dimension. An unloaded anchor cannot be disproved. */
    boolean anchored(ServerLevel level,UUID serial) {
        String id=serial.toString();
        if(!anchors.contains(id)) return false;
        var point=anchors.getCompound(id);
        var pos=BlockPos.of(point.getLong("pos"));
        for(var world:level.getServer().getAllLevels()) {
            if(!world.dimension().location().toString().equals(point.getString("world"))) continue;
            if(!world.hasChunkAt(pos)) return true;
            var search=new CompanionSearch(world,serial);
            if(point.hasUUID("frame")) {
                if(!world.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos))) return true;
                var entity=world.getEntity(point.getUUID("frame"));
                if(entity!=null && !search.find(entity).isEmpty()) return true;
            } else if(!search.find(world.getBlockEntity(pos)).isEmpty() || search.probe.incomplete()) return true;
            forget(id);
            return false;
        }
        return true;
    }

    void invalidateFrame(ServerLevel level,UUID serial) {
        var point=anchors.getCompound(serial.toString());
        if(!point.hasUUID("frame")) return;
        for(var world:level.getServer().getAllLevels()) {
            if(world.getEntity(point.getUUID("frame")) instanceof ItemFrame frame
                    && serial.equals(Companions.id(frame.getItem()))) FramePlacement.invalidate(frame,world);
        }
    }

    void removed(ItemFrame frame) {
        var data=frame.getPersistentData();
        if(!data.hasUUID(Bapp.ID+":frame_serial")) return;
        String id=data.getUUID(Bapp.ID+":frame_serial").toString();
        var point=anchors.getCompound(id);
        if(point.hasUUID("frame") && frame.getUUID().equals(point.getUUID("frame"))) forget(id);
    }

    void forget(String id) {
        if(anchors.contains(id)) {
            anchors.remove(id);
            ledger.setDirty();
        }
    }
}
