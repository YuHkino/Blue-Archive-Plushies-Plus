package dev.bapp;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(Bapp.ID)
@PrefixGameTestTemplate(false)
public final class StorageTests {
    private static String key(int i) { return new UUID(0,i).toString(); }
    private static CompoundTag intent(String id) {
        var entry=new CompoundTag();
        entry.putString("id",id);
        entry.putString("token",UUID.randomUUID().toString());
        return entry;
    }

    @GameTest(template="empty")
    public static void storageScale(GameTestHelper h) {
        long start=System.nanoTime();
        var root=new CompoundTag();
        var offline=new CompoundTag();
        var generations=new CompoundTag();
        var identities=new CompoundTag();
        var receipts=new CompoundTag();
        for(int i=0;i<10000;i++) {
            String id=key(i);
            var owner=new UUID(1,i/10);
            Companions.child(offline,owner.toString()).putLong(id,0);
            var entry=Companions.child(identities,id);
            entry.putUUID("owner",owner);
            entry.putString("role","hina");
            if(i%2==0) generations.putLong(id,1);
            var receipt=Companions.child(receipts,id);
            receipt.putUUID("player",owner);
            receipt.putString("token",key(i+1));
        }
        root.put("identities",identities);
        root.put("offline",offline);
        root.put("generations",generations);
        root.put("receipts",receipts);
        var ledger=new CompanionLedger(root);
        ledger.safety.hold(key(0),"test");
        h.assertTrue(ledger.cleanup(false)==4999 && ledger.cleanup(true)==4999 && ledger.cleanup(false)==0,"cleanup");
        var saved=ledger.save(new CompoundTag(),h.getLevel().registryAccess());
        var copy=new CompanionLedger(saved);
        h.assertTrue(copy.registry.size()==10000 && copy.journal.audit()==0 && saved.getCompound("receipts").size()==10000
                && saved.getCompound("offline").getCompound(new UUID(1,0).toString()).contains(key(0)),"lost evidence");
        for(int i=0;i<10000;i++)
            h.assertTrue(copy.presence.offline(key(i))==(i%2==1),"offline index mismatch");
        com.mojang.logging.LogUtils.getLogger().info("BAPP storageScale 10000 records, 1000 owners, {} ms",
                (System.nanoTime()-start)/1000000);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void sharedWitness(GameTestHelper h) {
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        var q=h.makeMockPlayer(GameType.SURVIVAL);
        var root=new CompoundTag();
        var offline=Companions.child(root,"offline");
        Companions.child(offline,p.getStringUUID()).putLong(key(1),0);
        Companions.child(offline,q.getStringUUID()).putLong(key(1),0);
        var ledger=new CompanionLedger(root);
        ledger.presence.clear(p);
        h.assertTrue(ledger.presence.offline(key(1)),"lost second witness");
        ledger.presence.clear(q);
        h.assertTrue(!ledger.presence.offline(key(1)),"stale offline evidence");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void journalRoundTrip(GameTestHelper h) throws IOException {
        var dir=Files.createTempDirectory("bapp-journal-");
        var single=dir.resolve(key(1)+".nbt");
        var pack=dir.resolve("pack-1.nbt");
        try {
            var store=new JournalStore(dir);
            var old=intent(key(1));
            JournalFiles.write(single,old);
            store.check((id,t)->h.assertTrue(t.equals(old.getString("token")),"legacy token"));
            h.assertTrue(!store.compact(key(1),key(2)) && Files.exists(single),"unauthorized migration");
            h.assertTrue(store.compact(key(1),old.getString("token")) && !Files.exists(single),"compact");
            var other=intent(key(1025));
            store.write(key(1025),other);
            var updated=intent(key(1));
            store.write(key(1),updated);
            var reopened=new JournalStore(dir);
            var seen=new HashSet<String>();
            reopened.check((id,t)->seen.add(id));
            h.assertTrue(reopened.packs()==1 && seen.size()==2 && updated.equals(reopened.read(key(1)))
                    && other.equals(reopened.read(key(1025))),"shard collision");
            JournalFiles.write(single,old);
            reopened.check((id,t)->{});
            h.assertTrue(!reopened.compact(key(1),old.getString("token")) && Files.exists(single),"stale single replaced pack");
            var broken=new CompoundTag();
            JournalFiles.write(pack,broken);
            try {
                reopened.write(key(1025),other);
                h.fail("corrupt pack overwritten");
            } catch(IOException expected) {
                h.assertTrue(JournalFiles.read(pack).equals(broken),"damaged evidence lost");
            }
            h.succeed();
        } finally {
            Files.deleteIfExists(single);
            Files.deleteIfExists(pack);
            Files.deleteIfExists(dir);
        }
    }
}
