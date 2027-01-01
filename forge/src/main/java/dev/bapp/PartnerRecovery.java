package dev.bapp;

import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

public final class PartnerRecovery {
    private static final boolean KEEP = PartnerSettings.enabled("keepMaxBond", true);
    private static final boolean AUTO = PartnerSettings.enabled("autoReturnExpired", false);

    static boolean deliver(Player p) {
        var queue = PartnerLedger.get((ServerLevel) p.level()).automatic.get(p.getUUID());
        if (queue == null || queue.isEmpty() || !p.isAlive() || p.isSpectator()) {
            return false;
        }
        // One attempt per second. A disputed item must not block the rest of the queue.
        var id = queue.iterator().next();
        if (p.getInventory().getFreeSlot() < 0
                && !PartnerLedger.get((ServerLevel) p.level())
                        .parcels
                        .getCompound(id.toString())
                        .hasUUID("ticket")) {
            queue.remove(id);
            queue.add(id);
            return false;
        }
        if (PartnerMail.claim(p, id)) {
            return true;
        }
        queue.remove(id);
        queue.add(id);
        return false;
    }

    public static boolean protectedDrop(ItemEntity item, DamageSource damage) {
        return item.level() instanceof ServerLevel world
                && Partners.numbered(item.getItem())
                && (damage.is(DamageTypeTags.IS_FIRE)
                        || damage.is(DamageTypeTags.IS_EXPLOSION)
                        || damage.is(DamageTypes.CACTUS))
                && PartnerLedger.get(world).matches(item.getItem());
    }

    public static boolean expiring(ItemEntity item, boolean falling) {
        return recover(item, falling, falling || AUTO);
    }

    static boolean destroyed(ItemEntity item, DamageSource damage) {
        return protectedDrop(item, damage) && recover(item, false, true);
    }

    private static boolean recover(ItemEntity item, boolean falling, boolean automatic) {
        var stack = item.getItem();
        if (!(item.level() instanceof ServerLevel world)
                || item.isRemoved()
                || !(stack.getItem() instanceof PlushItem)
                || Partners.standard(stack)
                || stack.isEmpty()) {
            return false;
        }
        var ledger = PartnerLedger.get(world);
        var id = Partners.id(stack);
        if (!ledger.matches(stack)
                || (ledger.placed(id) || ledger.framed(id))
                || duplicate(world, id, null, stack)
                || !PartnerMail.reserve(
                        world,
                        stack,
                        reason(falling),
                        ledger.identity(id).getUUID("owner"),
                        automatic ? "auto" : "lost")) {
            ledger.preserve(
                    (CompoundTag) stack.save(world.registryAccess()), world, item.blockPosition());
            ledger.flush(world);
            LogUtils.getLogger()
                    .warn("BAPP isolated conflicting drop {} at {}", id, item.blockPosition());
        }
        item.discard();
        return true;
    }

    private static CompoundTag reason(boolean falling) {
        var data = new CompoundTag();
        data.putBoolean("void", falling);
        return data;
    }

    private static boolean duplicate(ServerLevel world, UUID id, Player holder, ItemStack stack) {
        if (holder != null && Partners.duplicate(holder, id, stack)) {
            return true;
        }
        for (var p : world.getServer().getPlayerList().getPlayers()) {
            if (p != holder && Partners.duplicate(p, id, null)) {
                return true;
            }
        }
        return false;
    }

    public static void death(Player p) {
        if (!KEEP
                || !(p.level() instanceof ServerLevel world)
                || p.isSpectator()
                || world.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            return;
        }
        var inv = p.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            var stack = inv.getItem(slot);
            if (!PartnerLife.owned(p, stack)
                    || PartnerLife.level(p, stack) != 5
                    || duplicate(world, Partners.id(stack), p, stack)) {
                continue;
            }
            if (PartnerMail.reserve(world, stack, new CompoundTag(), p.getUUID(), "auto")) {
                inv.removeItemNoUpdate(slot);
            }
        }
    }
}
