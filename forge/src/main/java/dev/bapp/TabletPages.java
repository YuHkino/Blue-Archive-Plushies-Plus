package dev.bapp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;

/** Expose only the requesting player's fields. No serialized stacks, receipts or other profiles. */
final class TabletPages {
    static final int SIZE = 32;

    static boolean star(Player p, UUID id, CompoundTag result) {
        var ledger = PartnerLedger.get((ServerLevel) p.level());
        if (!ledger.contains(id)) {
            return false;
        }
        var row = ledger.identity(id);
        if (!p.getUUID().equals(row.getUUID("owner")) || ledger.parcels.contains(id.toString())) {
            return false;
        }
        var profile = row.getCompound("profiles").getCompound(p.getUUID().toString());
        if (!profile.contains("bond")) {
            return false;
        }
        boolean star = !profile.getBoolean("starred");
        profile.putBoolean("starred", star);
        result.putString("action", star ? "starred" : "unstarred");
        ledger.setDirty();
        return true;
    }

    static void header(Player p, CompoundTag data) {
        var ledger = PartnerLedger.get((ServerLevel) p.level());
        var player = p.getUUID();
        long latest = Long.MIN_VALUE;
        boolean starred = false;
        int count = 0, messages = 0;
        for (var id : ledger.ownedBy(player)) {
            var identity = ledger.identity(id);
            if (identity.isEmpty() || PartnerLife.erasedFor(identity, player)) {
                continue;
            }
            count++;
            var profile = identity.getCompound("profiles").getCompound(player.toString());
            boolean favorite = profile.getBoolean("starred");
            long time = profile.getLong("second");
            if ((favorite && !starred) || (favorite == starred && time > latest)) {
                data.putString("featured", identity.getString("role"));
                latest = time;
                starred = favorite;
            }
        }
        for (String key : ledger.parcels.getAllKeys()) {
            var m = ledger.parcels.getCompound(key);
            if (player.equals(m.getUUID("to")) || player.equals(m.getUUID("from"))) {
                messages++;
            }
        }
        data.putInt("homeTotal", count);
        data.putInt("messages", messages);
    }

    static void mail(Player p, int page, boolean history, CompoundTag data) {
        var ledger = PartnerLedger.get((ServerLevel) p.level());
        var rows = new ListTag();
        data.putInt("page", page);
        data.put("rows", rows);
        if (history) {
            data.putBoolean("history", true);
            for (var entry : ledger.history.getList(p.getUUID().toString(), 10)) {
                var m = (CompoundTag) entry;
                if (data.getBoolean("sentOnly") && !m.getBoolean("sent")) {
                    continue;
                }
                var letter = letter(m, m.getUUID("serial"));
                letter.putString("state", "letters");
                rows.add(letter);
            }
            return;
        }
        int count = 0;
        for (String key : ledger.parcels.getAllKeys()) {
            var m = ledger.parcels.getCompound(key);
            boolean incoming = p.getUUID().equals(m.getUUID("to"));
            if (!incoming && !p.getUUID().equals(m.getUUID("from"))) {
                continue;
            }
            if (count++ < page * SIZE) {
                continue;
            }
            if (rows.size() == SIZE) {
                data.putBoolean("more", true);
                break;
            }
            var id = UUID.fromString(key);
            var row = letter(m, id);
            row.putString("role", ledger.identity(id).getString("role"));
            row.putBoolean("incoming", incoming);
            row.putBoolean("gift", "gift".equals(m.getString("kind")));
            row.putBoolean("pending", m.hasUUID("ticket"));
            var state =
                    m.hasUUID("ticket")
                            ? "transit"
                            : switch (m.getString("kind")) {
                                case "gift" -> incoming ? "inbox" : "gift";
                                case "declined" -> "declined";
                                default -> "safe";
                            };
            row.putString("state", state);
            if (incoming || state.equals("gift")) {
                row.putString("operation", (state.equals("gift") ? "recall:" : "") + id);
            }
            rows.add(row);
        }
    }

    private static CompoundTag letter(CompoundTag m, UUID id) {
        var row = new CompoundTag();
        row.putUUID("id", id);
        for (String key : List.of("sender", "recipient", "note")) {
            row.putString(key, m.getString(key));
        }
        row.putString("fromName", m.getString("sender"));
        row.putString("toName", m.getString("recipient"));
        row.putInt("color", DyeColor.byName(m.getString("color"), DyeColor.WHITE).getId());
        if (m.contains("day")) {
            row.putLong("day", m.getLong("day"));
        }
        return row;
    }

    static void partners(Player p, int page, CompoundTag data) {
        partners(p, page, data, "", Set.of());
    }

    private record Match(UUID id, long value, boolean starred) {}

    static void partners(Player p, int page, CompoundTag data, String query, Set<String> roles) {
        var ledger = PartnerLedger.get((ServerLevel) p.level());
        var rows = new ListTag();
        int count = 0, mode = data.getInt("order");
        String owner = p.getUUID().toString();
        var held = new LinkedHashSet<UUID>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var stack = p.getInventory().getItem(i);
            if (PartnerLife.owned(p, stack)) {
                held.add(Partners.id(stack));
            }
        }
        boolean gifted = data.getBoolean("gifted");
        Iterable<UUID> ids =
                gifted
                        ? ledger.sentBy(p.getUUID())
                        : data.getBoolean("carried") ? held : ledger.ownedBy(p.getUUID());
        var sorted = new ArrayList<Match>();
        for (UUID id : ids) {
            var record = ledger.identity(id);
            if (record.isEmpty()
                    || PartnerLife.erasedFor(record, p.getUUID())
                    || (data.getBoolean("carried") && !held.contains(id))) {
                continue;
            }
            var r = record.getCompound("profiles").getCompound(owner);
            String role = record.getString("role");
            if (!query.isEmpty()
                    && !roles.contains(role)
                    && !role.contains(query)
                    && !id.toString().contains(query)
                    && !r.getString("name").toLowerCase(Locale.ROOT).contains(query)
                    && !CompanionIdentity.shortId(id).toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            long value =
                    switch (mode) {
                        case 1 -> r.getLong("second");
                        case 2 -> r.getInt("bond");
                        case 3 -> r.getLong("time");
                        case 4 -> r.getCompound("memories").getLong("met");
                        default -> 0;
                    };
            sorted.add(new Match(id, value, r.getBoolean("starred")));
        }
        sorted.sort(
                Comparator.comparing(Match::starred).thenComparingLong(Match::value).reversed());
        data.putInt("partners", sorted.size());
        page = Math.min(page, Math.max(0, (sorted.size() - 1) / SIZE));
        for (var match : sorted) {
            var id = match.id();
            if (count++ < page * SIZE) {
                continue;
            }
            if (rows.size() == SIZE) {
                data.putBoolean("more", true);
                break;
            }
            var identity = ledger.identity(id);
            var profile = identity.getCompound("profiles").getCompound(p.getUUID().toString());
            var row = new CompoundTag();
            row.putUUID("id", id);
            row.putString("fullSerial", id.toString());
            row.putString("shortId", CompanionIdentity.shortId(id));
            row.putBoolean("starred", match.starred());
            row.putBoolean("carried", held.contains(id));
            boolean managed =
                    p.getUUID().equals(identity.getUUID("owner"))
                            && !ledger.parcels.contains(id.toString());
            row.putBoolean("managed", managed);
            row.putBoolean("canRetire", managed && id.equals(Partners.id(p.getOffhandItem())));
            if (profile.getInt("anniversary") > 0) {
                row.putIntArray("anniversaries", new int[] {profile.getInt("anniversary")});
            }
            row.putString("role", identity.getString("role"));
            if (!profile.getString("name").isBlank() && profile.getString("name").length() <= 64) {
                row.putString("name", profile.getString("name"));
            }
            row.putInt("bond", profile.getInt("bond"));
            row.putLong("time", profile.getLong("time"));
            row.putDouble("meters", profile.getDouble("meters"));
            if (!p.getUUID().equals(identity.getUUID("owner"))) {
                row.putBoolean("away", true);
            } else if (PartnerLife.history()) {
                row.putBoolean("history", true);
                for (String key : java.util.List.of("hug", "music", "rescue", "gifts")) {
                    row.putLong(key, identity.getLong(key));
                }
                for (String key : java.util.List.of("wither", "end_city")) {
                    row.putLong(key, profile.getCompound("adventures").getLong(key));
                    if (identity.getLong(key) > 0) {
                        row.putLong("legacy_" + key, identity.getLong(key));
                    }
                }
                row.putLong(
                        "totalTime",
                        identity.contains("totalTime")
                                ? identity.getLong("totalTime")
                                : profile.getLong("time"));
                row.putDouble(
                        "totalMeters",
                        identity.contains("totalMeters")
                                ? identity.getDouble("totalMeters")
                                : profile.getDouble("meters"));
                for (String key : java.util.List.of("maker", "made")) {
                    if (identity.getString(key).length() <= 32) {
                        row.putString(key, identity.getString(key));
                    }
                }
            }
            var memories = profile.getCompound("memories");
            var events = new CompoundTag();
            for (String key : memories.getAllKeys()) {
                if (events.size() < 64 && key.matches("[a-z0-9_]{1,32}")) {
                    events.putLong(key, memories.getLong(key));
                }
            }
            row.put("memories", events);
            var total = new CompoundTag();
            if (row.contains("maker")) {
                total.putString("maker", row.getString("maker"));
            }
            if (row.contains("made")) {
                total.putString("date", row.getString("made"));
            }
            var letters = new ListTag();
            for (var entry : ledger.history.getList(owner, 10)) {
                var m = (CompoundTag) entry;
                if (id.equals(m.getUUID("serial"))) {
                    letters.add(letter(m, id));
                }
            }
            total.put("gifts", letters);
            row.put("total", total);
            rows.add(row);
        }
        data.putInt("page", page);
        data.put("rows", rows);
    }
}
