package dev.bapp;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

public final class PartnerRecovery {
    private static final boolean KEEP = PartnerSettings.enabled("keepMaxBond", true);
    private static final boolean AUTO = PartnerSettings.enabled("autoReturnExpired", false);

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(
                server -> {
                    if (server.getTickCount() % 20 != 0) {
                        return;
                    }
                    var ledger = FabricLedger.get(server.overworld());
                    if (!ledger.automatic.isEmpty()) {
                        for (var p : server.getPlayerList().getPlayers()) {
                            deliver(p);
                        }
                    }
                });
    }

    static boolean deliver(Player p) {
        var queue = FabricLedger.get((ServerLevel) p.level()).automatic.get(p.getUUID());
        if (queue == null || queue.isEmpty() || !p.isAlive() || p.isSpectator()) {
            return false;
        }
        // One attempt per second. A disputed item must not block the rest of the queue.
        var id = queue.iterator().next();
        if (p.getInventory().getFreeSlot() < 0
                && !FabricLedger.get((ServerLevel) p.level())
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
                && FabricPartners.numbered(item.getItem())
                && (damage.is(DamageTypeTags.IS_FIRE)
                        || damage.is(DamageTypeTags.IS_EXPLOSION)
                        || damage.is(DamageTypes.CACTUS))
                && FabricLedger.get(world).matches(item.getItem());
    }

    public static boolean expiring(ItemEntity item, boolean falling) {
        var stack = item.getItem();
        if (!(item.level() instanceof ServerLevel world)
                || item.isRemoved()
                || !(stack.getItem() instanceof PlushItem)
                || FabricPartners.standard(stack)
                || stack.isEmpty()) {
            return false;
        }
        var ledger = FabricLedger.get(world);
        var id = FabricPartners.id(stack);
        if (!ledger.matches(stack)
                || (ledger.placed(id) || ledger.framed(id))
                || duplicate(world, id, null, stack)
                || !PartnerMail.reserve(
                        world,
                        stack,
                        reason(falling),
                        ledger.identity(id).getUUID("owner"),
                        falling || AUTO ? "auto" : "lost")) {
            ledger.preserve(
                    (CompoundTag) stack.save(world.registryAccess()), world, item.blockPosition());
            ledger.flush(world);
            com.mojang.logging.LogUtils.getLogger()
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
        if (holder != null && FabricPartners.duplicate(holder, id, stack)) {
            return true;
        }
        for (var p : world.getServer().getPlayerList().getPlayers()) {
            if (p != holder && FabricPartners.duplicate(p, id, null)) {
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
                    || duplicate(world, FabricPartners.id(stack), p, stack)) {
                continue;
            }
            if (PartnerMail.reserve(world, stack, new CompoundTag(), p.getUUID(), "auto")) {
                inv.removeItemNoUpdate(slot);
            }
        }
    }
}
