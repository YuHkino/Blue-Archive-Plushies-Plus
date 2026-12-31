package dev.bapp;

import static dev.bapp.Companions.*;

import dev.bapp.core.Bond;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Player/serial pair statistics, rewards and cooldowns. Never transfers ownership. */
final class CompanionProgress {
    private CompanionProgress() {}

    private static void gain(Player p, CompoundTag r, int units) {
        if (!RoleLifecycle.interactive(r.getString("role"))) {
            return;
        }
        int old = r.getInt("bond"), next = Bond.add(old, units);
        if (old == next) {
            return;
        }
        r.putInt("bond", next);
        int oldLevel = Bond.level(old), newLevel = Bond.level(next);
        if (oldLevel < newLevel && p instanceof ServerPlayer server) {
            for (int level = oldLevel + 1; level <= newLevel; level++) {
                CompanionNotice.send(server, r.getString("role"), level);
            }
        }
        if (next == Bond.MAX) {
            remember(p, r, "close", 0);
        }
    }

    /** Test tools use the same level notifications and one-time milestones as natural gains. */
    static int adjustTestBond(Player p, ItemStack stack, int points) {
        if (!RoleLifecycle.interactive(role(stack))
                || !BondTester.allowed(p)
                || !(p.level() instanceof ServerLevel)
                || p.isSpectator()
                || stack.getCount() != 1
                || !(stack.getItem() instanceof PlushItem)
                || !ServiceDesk.permitted(p, stack)) {
            return -1;
        }
        acquire(p, stack);
        if (!p.getUUID().equals(holder(stack)) || !registered(p, id(stack))) {
            return -1;
        }
        var r = record(p, stack);
        gain(p, r, Math.clamp((long) points * Bond.UNIT, -Bond.MAX, Bond.MAX));
        return r.getInt("bond");
    }

    static void remember(Player p, CompoundTag r, String key, int points) {
        var memories = child(r, "memories");
        if (memories.contains(key)) {
            return;
        }
        memories.putLong(key, day(p));
        award(p, key);
        gain(p, r, points * Bond.UNIT);
    }

    private static void count(CompoundTag r, CompoundTag total, String key) {
        r.putLong(key, r.getLong(key) + 1);
        total.putLong(key, total.getLong(key) + 1);
    }

    static void event(Player p, ItemStack stack, String key) {
        if (DollKind.standard(stack)
                || !(p.level() instanceof ServerLevel)
                || p.isSpectator()
                || !(stack.getItem() instanceof PlushItem)
                || dormant(p, stack)
                || !ServiceDesk.permitted(p, stack)) {
            return;
        }
        acquire(p, stack);
        if (!p.getUUID().equals(holder(stack)) || !registered(p, id(stack))) {
            return;
        }
        var r = record(p, stack);
        if (!key.equals("met")) {
            remember(p, r, "met", 0);
        }
        long now = p.level().getGameTime();
        switch (key) {
            case "hug", "music" -> {
                String last = "last_" + key;
                boolean hug = key.equals("hug");
                if (hug) {
                    count(r, ledger(p).edit(id(stack).toString()), key);
                }
                if (r.contains(last) && now - r.getLong(last) < (hug ? 1200 : 6000)) {
                    return;
                }
                r.putLong(last, now);
                if (!hug) {
                    count(r, ledger(p).edit(id(stack).toString()), key);
                }
                gain(p, r, (hug ? 2 : 3) * Bond.UNIT);
            }
            case "rescue" -> {
                count(r, ledger(p).edit(id(stack).toString()), key);
                gain(p, r, 50 * Bond.UNIT);
                if (r.getLong(key) >= 5) {
                    remember(p, r, "five", 20);
                }
                if (r.getCompound("memories").getLong("met") == day(p)) {
                    remember(p, r, "same_day", 10);
                }
            }
            case "void" -> remember(p, r, "returned", 5);
        }
        remember(p, r, key, 5);
    }

    static void second(Player p, ItemStack stack, Bond.Mode mode, double distance) {
        acquire(p, stack);
        if (p.level().isClientSide
                || !p.getUUID().equals(holder(stack))
                || !registered(p, id(stack))
                || p.isSpectator()
                || !ServiceDesk.permitted(p, stack)) {
            return;
        }
        var r = record(p, stack);
        long now = p.level().getGameTime();
        if (r.contains("second") && now - r.getLong("second") < 20) {
            return;
        }
        r.putLong("second", now);
        r.putLong("time", r.getLong("time") + 1);
        gain(p, r, mode.units);
        if (mode == Bond.Mode.WORN) {
            remember(p, r, "wear", 5);
        }
        long seconds = r.getLong("time");
        for (int h : new int[] {1, 10, 100}) {
            if (seconds >= h * 3600) {
                remember(p, r, "hour" + h, 10);
            }
        }
        if (mode == Bond.Mode.NEARBY) {
            return;
        }
        double d = Bond.distance(distance);
        if (d > 0) {
            r.putDouble("meters", r.getDouble("meters") + d);
            for (int km : new int[] {1, 10, 100}) {
                if (r.getDouble("meters") >= km * 1000) {
                    remember(p, r, "km" + km, 10);
                }
            }
        }
        var dim = p.level().dimension();
        String name = dim.location().toString();
        if (CompanionEvents.history()) {
            var book = ledger(p);
            String serial = id(stack).toString();
            if (!book.view(serial).getCompound("worlds").contains(name)) {
                child(book.edit(serial), "worlds").putBoolean(name, true);
            }
        }
        var worlds = child(r, "worlds");
        if (!worlds.contains(name)) {
            worlds.putBoolean(name, true);
            if (dim != Level.OVERWORLD) {
                gain(p, r, 30 * Bond.UNIT);
            }
        }
        if (dim == Level.NETHER) {
            remember(p, r, "nether", 10);
        }
        if (dim == Level.END) {
            remember(p, r, "end", 10);
        }
        if (p.isFallFlying()) {
            remember(p, r, "flight", 10);
        }
        if (p.isInPowderSnow && role(stack).equals("koyuki-ice")) {
            remember(p, r, "snow", 15);
        }
    }

    // Keep new dates outside the visible memory list until localized presentation is approved.
    static void adventure(Player p, ItemStack stack, String key) {
        if (!CompanionEvents.history()
                || p.isSpectator()
                || !(p.level() instanceof ServerLevel)
                || !ServiceDesk.permitted(p, stack)) {
            return;
        }
        acquire(p, stack);
        if (!p.getUUID().equals(holder(stack)) || !registered(p, id(stack))) {
            return;
        }
        var dates = child(records(p).getCompound(id(stack).toString()), "adventures");
        if (!dates.contains(key)) {
            dates.putLong(key, day(p));
        }
    }

    static int level(Player p, ItemStack stack) {
        if (!p.getUUID().equals(holder(stack))) {
            return Bond.level(0);
        }
        return Bond.level(records(p).getCompound(String.valueOf(id(stack))).getInt("bond"));
    }
}
