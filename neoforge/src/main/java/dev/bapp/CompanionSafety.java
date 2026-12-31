package dev.bapp;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.nbt.CompoundTag;

/**
 * Persistent quarantine: ambiguous items are evidence, never a reason to mint or delete an
 * identity.
 */
final class CompanionSafety {
    private final CompanionLedger ledger;
    private final CompoundTag holds;

    CompanionSafety(CompanionLedger ledger, CompoundTag holds) {
        this.ledger = ledger;
        this.holds = holds;
    }

    int size() {
        return holds.size();
    }

    CompoundTag save() {
        return holds.copy();
    }

    String reason(String id) {
        return holds.getString(id);
    }

    boolean blocked(String id) {
        return holds.contains(id) || ledger.journal != null && ledger.journal.damaged(id);
    }

    void hold(String id, String reason) {
        if (blocked(id)) {
            return;
        }
        holds.putString(id, reason);
        ledger.setDirty();
        LogUtils.getLogger().warn("BAPP protected companion {}: {}", id, reason);
    }

    void release(String id) {
        holds.remove(id);
        ledger.setDirty();
    }
}
