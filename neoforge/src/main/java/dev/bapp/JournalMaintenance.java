package dev.bapp;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.Predicate;
import com.mojang.logging.LogUtils;

/** One bounded disk operation at a time. Only detached file data crosses the thread boundary. */
final class JournalMaintenance {
    private final JournalStore store;
    private Iterator<String> work=Collections.emptyIterator();
    private String busy;
    private CompletableFuture<Boolean> flight;
    private int failures;

    JournalMaintenance(JournalStore store) { this.store=store; }

    String stats() {
        return " compacting="+active()+" failed="+failures+" damaged="+store.damaged()+" conflicts="+store.conflicts();
    }

    boolean active() { return flight!=null || work.hasNext(); }
    boolean reserved(String id) { return busy!=null && JournalFiles.shard(id)==JournalFiles.shard(busy); }

    void resume() {
        work=store.legacyIds().stream().filter(store::interrupted).iterator();
    }

    boolean start() {
        if(active()) return false;
        work=store.legacyIds().iterator();
        failures=0;
        return true;
    }

    void advance(Predicate<String> permitted,Function<String,String> token,CompanionSafety safety) {
        if(flight!=null) {
            if(flight.isDone()) finish(safety);
            return;
        }
        if(!work.hasNext()) return;
        String id=work.next();
        if(!permitted.test(id)) { failures++; return; }
        String expected=token.apply(id);
        busy=id;
        flight=CompletableFuture.supplyAsync(()->{
            try { return store.compact(id,expected); }
            catch(java.io.IOException e) { throw new CompletionException(e); }
        },net.minecraft.Util.ioPool());
    }

    void finish(CompanionSafety safety) {
        if(flight==null) return;
        try {
            if(!flight.join()) {
                failures++;
                safety.hold(busy,"journal_mismatch");
            }
        } catch(CompletionException error) {
            failures++;
            LogUtils.getLogger().error("BAPP stopped compaction for {}; retry after checking disk",busy,error);
        } finally {
            flight=null;
            busy=null;
        }
    }
}
