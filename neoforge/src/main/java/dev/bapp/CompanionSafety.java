package dev.bapp;

import java.util.*;
import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Persistent quarantine: ambiguous items are evidence, never a reason to mint or delete an identity. */
final class CompanionSafety {
    private final CompanionLedger ledger;
    private final CompoundTag holds;

    CompanionSafety(CompanionLedger ledger,CompoundTag holds) {
        this.ledger=ledger;
        this.holds=holds;
    }

    int size() { return holds.size(); }
    CompoundTag save() { return holds.copy(); }
    String reason(String id) { return holds.getString(id); }
    boolean blocked(String id) { return holds.contains(id) || ledger.journal!=null && ledger.journal.damaged(id); }

    void hold(String id,String reason) {
        if(blocked(id)) return;
        holds.putString(id,reason);
        ledger.setDirty();
        LogUtils.getLogger().warn("BAPP protected companion {}: {}",id,reason);
    }

    void release(String id) {
        holds.remove(id);
        ledger.setDirty();
    }

    boolean obsolete(ItemStack stack) {
        var serial=Companions.id(stack);
        if(serial==null) return false;
        String id=serial.toString();
        if(blocked(id)) return false;
        long actual=Companions.generation(stack);
        if(actual<0 || actual>ledger.generation(id)) {
            hold(id,"generation_ahead");
            return false;
        }
        return ledger.retired(id) || actual<ledger.generation(id);
    }
}
