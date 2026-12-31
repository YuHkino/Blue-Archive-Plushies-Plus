package dev.bapp;

import static dev.bapp.Companions.*;

import dev.bapp.core.Memories;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

/**
 * Builds a private, paginated view. Neither the identity registry nor the presence index leaves the
 * server.
 */
final class CompanionProfiles {
    private CompanionProfiles() {}

    private static final int ORDER_CACHE_TICKS = 100;

    // Cache sort keys and home summary only, never permissions or inventory data.
    private record PageOrder(
            Query query,
            Set<String> held,
            int size,
            long revision,
            boolean history,
            long tick,
            List<String> ids,
            int total,
            String featured) {
        boolean matches(
                Query requestedQuery,
                Set<String> equipped,
                CompoundTag all,
                CompanionLedger ledger,
                boolean showHistory,
                long now) {
            if (!query.equals(requestedQuery) || !held.equals(equipped) || size != all.size()) {
                return false;
            }
            if (revision != ledger.registry.revision() || history != showHistory) {
                return false;
            }
            return now >= tick && now - tick < ORDER_CACHE_TICKS;
        }
    }

    private record Key(String id, boolean unstarred, boolean away, long score) {}

    private static final Map<Player, PageOrder> orders = new WeakHashMap<>();

    static void changed(Player player) {
        orders.remove(player);
    }

    static void giftsChanged() {
        orders.values().removeIf(order -> order.query.sent());
    }

    private static List<String> order(
            Player p,
            int requested,
            Query query,
            Set<String> held,
            CompoundTag all,
            CompanionLedger ledger) {
        var last = orders.get(p);
        long now = p.level().getGameTime();
        boolean history = CompanionEvents.history();
        if (requested > 0 && last != null && last.matches(query, held, all, ledger, history, now)) {
            return last.ids;
        }
        var keys = new ArrayList<Key>();
        int total = 0;
        String featured = "";
        boolean favorite = false;
        for (String id : all.getAllKeys()) {
            if (!ledger.registry.active(id)) {
                continue;
            }
            total++;
            var row = all.getCompound(id);
            boolean star = starred(row);
            if (!favorite && (star || featured.isEmpty())) {
                featured = row.getString("role");
                favorite = star;
            }
            if (query.carried() && !held.contains(id)
                    || !query.matches(id, row)
                    || query.sent() && (!history || !sentBy(ledger.view(id), p.getStringUUID()))) {
                continue;
            }
            keys.add(
                    new Key(
                            id,
                            !star,
                            query.order() == Order.RECENT && !held.contains(id),
                            query.score(row)));
        }
        keys.sort(
                Comparator.comparing(Key::unstarred)
                        .thenComparing(Key::away)
                        .thenComparing(Comparator.comparingLong(Key::score).reversed())
                        .thenComparing(Key::id));
        var ids = keys.stream().map(Key::id).toList();
        orders.put(
                p,
                new PageOrder(
                        query,
                        Set.copyOf(held),
                        all.size(),
                        ledger.registry.revision(),
                        history,
                        now,
                        ids,
                        total,
                        featured));
        return ids;
    }

    private static boolean sentBy(CompoundTag total, String owner) {
        var gifts = total.getList("gifts", Tag.TAG_COMPOUND);
        for (int i = 0; i < gifts.size(); i++) {
            if (owner.equals(gifts.getCompound(i).getString("owner"))) {
                return true;
            }
        }
        return false;
    }

    static TabletItem.Cursor header(Player player, int messages) {
        var all = records(player);
        var ledger = ledger(player);
        var last = orders.get(player);
        int count = 0;
        String featured = "";
        if (last != null
                && last.size == all.size()
                && last.revision == ledger.registry.revision()) {
            count = last.total;
            featured = last.featured;
        } else {
            boolean favorite = false;
            for (String id : all.getAllKeys()) {
                if (!ledger.registry.active(id)) {
                    continue;
                }
                count++;
                if (favorite) {
                    continue;
                }
                var row = all.getCompound(id);
                favorite = starred(row);
                if (favorite || featured.isEmpty()) {
                    featured = row.getString("role");
                }
            }
        }
        if (!Bapp.PLUSHIES.containsKey(featured)) {
            featured = "";
        }
        return new TabletItem.Cursor(
                TabletItem.Progress.Reply.OPEN, 0, count, 0, messages, 0, featured, count);
    }

    static TabletItem.Page query(Player p, int requested, Query query) {
        var all = records(p);
        var ledger = ledger(p);
        var held = new HashSet<String>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var stack = p.getInventory().getItem(i);
            if (stack.getItem() instanceof PlushItem
                    && !DollKind.standard(stack)
                    && ServiceDesk.permitted(p, stack)) {
                acquire(p, stack);
                String key = String.valueOf(id(stack));
                if (all.contains(key) && p.getUUID().equals(holder(stack))) {
                    held.add(key);
                    if (syncName(all.getCompound(key), stack)) {
                        changed(p);
                    }
                }
            }
        }
        var matches = order(p, requested, query, held, all, ledger);
        int index = TabletItem.index(requested, matches.size());
        long today = day(p);
        int start = index / 64 * 64;
        var rows =
                matches.subList(start, Math.min(matches.size(), start + 64)).stream()
                        .map(
                                k -> {
                                    var original = all.getCompound(k);
                                    var r = new CompoundTag();
                                    for (String key : original.getAllKeys()) {
                                        if (!key.equals("worlds")) {
                                            r.put(key, original.get(key).copy());
                                        }
                                    }
                                    r.putString("serial", k.substring(0, Math.min(8, k.length())));
                                    r.putString("shortId", shortId(UUID.fromString(k)));
                                    r.putString("fullSerial", k);
                                    r.putBoolean("carried", held.contains(k));
                                    r.putBoolean("managed", ledger.registry.owns(p, k));
                                    r.putBoolean(
                                            "canRetire",
                                            r.getBoolean("managed")
                                                    && !ledger.safety.blocked(k)
                                                    && !ledger.reserved(k));
                                    r.putBoolean("starred", starred(original));
                                    var milestones =
                                            Memories.anniversaries(
                                                    r.getCompound("memories").getLong("met"),
                                                    today);
                                    if (!milestones.isEmpty()) {
                                        r.putIntArray("anniversaries", milestones);
                                    }
                                    var source = ledger.view(k);
                                    var total = new CompoundTag();
                                    for (String field : source.getAllKeys()) {
                                        if (!field.equals("gifts") && !field.equals("worlds")) {
                                            total.put(field, source.get(field).copy());
                                        }
                                    }
                                    var gifts = source.getList("gifts", Tag.TAG_COMPOUND);
                                    total.putInt(
                                            "giftCount",
                                            gifts.size() + source.getInt("unlistedGifts"));
                                    var recent = new ListTag();
                                    for (int i = CompanionEvents.history() ? gifts.size() - 1 : -1;
                                            i >= 0 && recent.size() < 8;
                                            i--) {
                                        var letter = gifts.getCompound(i);
                                        if (!p.getStringUUID().equals(letter.getString("owner"))
                                                && !p.getStringUUID()
                                                        .equals(letter.getString("to"))) {
                                            continue;
                                        }
                                        letter = letter.copy();
                                        letter.remove("owner");
                                        letter.remove("to");
                                        recent.add(letter);
                                    }
                                    total.put("gifts", recent);
                                    total.putInt("dimensions", source.getCompound("worlds").size());
                                    r.put("total", total);
                                    return r;
                                })
                        .toList();
        return new TabletItem.Page(rows, index, matches.size());
    }
}
