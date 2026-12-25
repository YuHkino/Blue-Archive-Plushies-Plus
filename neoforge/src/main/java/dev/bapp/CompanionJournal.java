package dev.bapp;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;

/** Write-ahead custody intent + independent world and player receipts. Never replay an item automatically. */
final class CompanionJournal {
    private final CompanionLedger ledger;
    private final CompoundTag receipts;
    private final Map<String,String> pending=new HashMap<>();
    private final Map<UUID,Set<String>> byPlayer=new HashMap<>();
    private JournalStore store;
    private boolean unavailable;

    CompanionJournal(CompanionLedger ledger,CompoundTag receipts) {
        this.ledger=ledger;
        this.receipts=receipts;
        for(String id:receipts.getAllKeys()) {
            var entry=receipts.getCompound(id);
            if(entry.hasUUID("player")) index(entry.getUUID("player"),id);
        }
    }

    private void index(UUID player,String id) {
        byPlayer.computeIfAbsent(player,k->new HashSet<>()).add(id);
    }

    CompoundTag save() { return receipts.copy(); }

    void attach(ServerLevel level) {
        if(store==null) open(level.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("data").resolve(Bapp.ID+"_journal"));
    }

    void open(Path directory) {
        store=new JournalStore(directory);
        try {
            var missing=new HashSet<>(receipts.getAllKeys());
            store.check((id,token)->{
                missing.remove(id);
                if(token.isEmpty() || !token.equals(receipts.getCompound(id).getString("token")))
                    ledger.safety.hold(id,"journal_mismatch");
            });
            for(String id:missing) ledger.safety.hold(id,"journal_missing");
        } catch(IOException | RuntimeException ex) {
            unavailable=true;
            LogUtils.getLogger().error("BAPP cannot verify custody journal; transfers paused",ex);
        }
    }

    boolean begin(String id,String action,UUID owner,CompoundTag item) {
        if(unavailable || ledger.safety.blocked(id) || pending.containsKey(id)) return false;
        var token=UUID.randomUUID().toString();
        var intent=new CompoundTag();
        intent.putString("token",token);
        intent.putString("action",action);
        intent.putString("id",id);
        intent.putUUID("owner",owner);
        intent.putLong("generation",ledger.generation(id));
        if(!item.isEmpty()) intent.put("item",item.copy());
        try {
            if(store!=null) store.write(id,intent);
        } catch(IOException | RuntimeException ex) {
            LogUtils.getLogger().error("BAPP custody write failed for {}; source retained",id,ex);
            return false;
        }
        pending.put(id,token);
        return true;
    }

    void commit(String id,Player actor) {
        String token=Objects.requireNonNull(pending.remove(id));
        var receipt=new CompoundTag();
        receipt.putString("token",token);
        var previous=receipts.getCompound(id);
        if(previous.hasUUID("player")) {
            UUID old=previous.getUUID("player");
            var ids=byPlayer.get(old);
            ids.remove(id);
            if(ids.isEmpty()) byPlayer.remove(old);
        }
        if(actor!=null) {
            index(actor.getUUID(),id);
            receipt.putUUID("player",actor.getUUID());
            playerReceipts(actor).putString(id,token);
        }
        receipts.put(id,receipt);
        ledger.setDirty();
    }

    private static CompoundTag playerReceipts(Player p) {
        return Companions.child(Patterns.data(p),"custodyReceipts");
    }

    void login(Player player) {
        var ids=byPlayer.get(player.getUUID());
        if(ids==null) return;
        var saved=playerReceipts(player);
        for(var id:ids) {
            var expected=receipts.getCompound(id);
            if(expected.hasUUID("player") && player.getUUID().equals(expected.getUUID("player"))
                    && !expected.getString("token").equals(saved.getString(id)))
                ledger.safety.hold(id,"player_rollback");
        }
    }

    CompoundTag evidence(String id) {
        try {
            if(store!=null) {
                var record=store.read(id);
                if(id.equals(record.getString("id"))) return record;
            }
        } catch(IOException | RuntimeException ignored) {}
        return new CompoundTag();
    }
}
