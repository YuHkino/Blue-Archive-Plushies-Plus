package dev.bapp;

import dev.bapp.TabletNetwork.*;
import dev.bapp.TabletRequests.*;
import dev.bapp.TabletView.Reply;
import dev.bapp.client.*;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;

/** Fabric bindings. Client-only, never loaded during server initialization. */
public final class TabletPlatform {
    public static final int PARTNERS = TabletPages.SIZE, MAIL = TabletPages.SIZE;

    private static TabletPreferences prefs() {
        return FabricClient.PREFERENCES;
    }

    public static Collection<String> favorites() {
        return prefs().favorites;
    }

    public static void favorites(Set<String> ids) {
        prefs().favorites.clear();
        prefs().favorites.addAll(ids);
        save();
    }

    public static SewingCosts.Cost cost(String id) {
        return Prices.current == null ? null : Prices.current.forId(id);
    }

    public static Holder<MobEffect> effect(String id) {
        return PartnerBuffs.choices.get(PartnerBuffs.recommendation(TabletAccess.preview(id)));
    }

    public static boolean special(String id) {
        return Patterns.special(id);
    }

    public static Component hint(String id) {
        return Patterns.hint(id);
    }

    public static boolean audition(StudentCatalog.Line line) {
        return Feedback.audition(line);
    }

    public static Order order() {
        return Order.values()[Math.clamp(prefs().order - 1, 0, 3)];
    }

    public static boolean carried() {
        return prefs().carried;
    }

    public static boolean sent() {
        return prefs().sent;
    }

    public static Display display() {
        return Display.valueOf(prefs().display.toUpperCase(Locale.ROOT));
    }

    public static void anniversary(String role, String serial, int day) {
        if (prefs().anniversary) {
            notice(PartnerCommands.text("album.anniversary", day));
        }
    }

    private static void notice(Component text) {
        var player = Minecraft.getInstance().player;
        if (player != null && text != null) {
            player.displayClientMessage(text, true);
        }
    }

    static void save() {
        if (!prefs().save()) {
            notice(PartnerCommands.text("fabric.save_error"));
        }
    }

    // Fabric replies rotate the token. Only one request can be outstanding.
    private static UUID token;
    private static Consumer<CompoundTag> pending;
    private static Runnable nextRead;

    static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> clear());
        ClientPlayNetworking.registerGlobalReceiver(
                View.TYPE,
                (view, ctx) -> {
                    var handler = pending;
                    var queued = nextRead;
                    clear();
                    token = view.token();
                    var data = view.data();
                    if (view.open()) {
                        show(data, Reply.OPEN, 0, 0);
                    } else if (handler != null) {
                        handler.accept(data);
                        if (queued != null
                                && pending == null
                                && ctx.client().screen instanceof TabletScreen) {
                            queued.run();
                        }
                    }
                });
    }

    private static void clear() {
        pending = null;
        nextRead = null;
        token = null;
    }

    private static void send(Request request, Consumer<CompoundTag> handler) {
        if (pending != null || token == null || !ClientPlayNetworking.canSend(Request.TYPE)) {
            notice(PartnerCommands.text("album.failed"));
            return;
        }
        pending = handler;
        ClientPlayNetworking.send(request);
    }

    public static void locate(UUID id) {
        send(
                new Request(token, Op.LOCATE, id, 0, "", "", 0),
                d -> {
                    var player = Minecraft.getInstance().player;
                    if (player != null && d.contains("location")) {
                        notice(
                                Component.Serializer.fromJson(
                                        d.getString("location"), player.registryAccess()));
                    }
                });
    }

    public static void query(Query q) {
        if (pending != null) {
            nextRead = () -> query(q);
            return;
        }
        int flags = q.order() + 1 | (q.carried() ? 8 : 0) | (q.sent() ? 16 : 0);
        if (prefs().order != q.order() + 1 || carried() != q.carried() || sent() != q.sent()) {
            prefs().order = q.order() + 1;
            prefs().carried = q.carried();
            prefs().sent = q.sent();
            save();
        }
        var roles = new BitSet();
        q.roles().forEach(roles::set);
        send(
                new Request(
                        token,
                        Op.PARTNERS,
                        TabletNetwork.NONE,
                        q.page() / PARTNERS,
                        "",
                        q.text(),
                        flags,
                        roles),
                d -> show(d, Reply.PARTNERS, q.request(), q.page()));
    }

    public static void manage(Management m) {
        Op op =
                switch (m.action()) {
                    case "erase" -> Op.ERASE;
                    case "prepare" -> Op.PREPARE;
                    case "confirm" -> Op.RETIRE;
                    case "adopt" -> Op.ADOPT;
                    case "star" -> Op.STAR;
                    default -> throw new IllegalArgumentException(m.action());
                };
        boolean plain = m.serial().startsWith("+");
        var id = plain ? TabletNetwork.NONE : UUID.fromString(m.serial());
        if (pending != null || op == Op.ADOPT && !plain) {
            PartnerPage.deleteReply(
                    new Management(
                            op == Op.ADOPT ? "adopt_failed" : "failed",
                            m.serial(),
                            "",
                            m.request()));
            return;
        }
        send(
                new Request(token, op, id, 0, plain ? m.serial().substring(1) : m.ticket(), "", 0),
                d -> {
                    if (op == Op.STAR && d.getString("action").equals("failed")) {
                        notice(PartnerCommands.text("album.failed"));
                    }
                    PartnerPage.deleteReply(
                            new Management(
                                    d.getString("action"),
                                    m.serial(),
                                    d.getString("challenge"),
                                    m.request()));
                });
    }

    public static final boolean ARCHIVE = true, ADOPT_NUMBERED = false;
    public static final int COLORS = 16;

    public static List<Component> statistics(CompoundTag row) {
        var entries = new ArrayList<Component>();
        entries.add(
                PartnerCommands.text("album.total")
                        .append(
                                " "
                                        + row.getLong("totalTime")
                                        + " s · "
                                        + (long) row.getDouble("totalMeters")
                                        + " m"));
        for (String key : List.of("hug", "music", "rescue")) {
            entries.add(
                    PartnerCommands.text("album." + (key.equals("music") ? "sessions" : key))
                            .append(" " + row.getLong(key)));
        }
        entries.add(PartnerCommands.text("fabric.gifts", row.getLong("gifts")));
        for (String key : List.of("wither", "end_city")) {
            if (row.getLong(key) > 0) {
                entries.add(
                        PartnerCommands.text("album.day", row.getLong(key))
                                .append(" · ")
                                .append(PartnerCommands.text("fabric." + key)));
            }
            if (row.getLong("legacy_" + key) > 0) {
                entries.add(
                        PartnerCommands.text("album.total")
                                .append(" · ")
                                .append(
                                        PartnerCommands.text(
                                                "album.day", row.getLong("legacy_" + key)))
                                .append(" · ")
                                .append(PartnerCommands.text("fabric." + key)));
            }
        }
        return entries;
    }

    public static void mail(Mail m) {
        boolean recall = m.ticket().startsWith("recall:");
        Op op =
                switch (m.action()) {
                    case "letters", "sentLetters" -> Op.HISTORY;
                    case "mail", "refresh" -> Op.MAIL;
                    case "send" -> Op.SEND;
                    case "claim" -> recall ? Op.RECALL : Op.CLAIM;
                    case "decline" -> Op.RETURN;
                    default -> throw new IllegalArgumentException(m.action());
                };
        if (pending != null) {
            if (op == Op.MAIL || op == Op.HISTORY) {
                nextRead = () -> mail(m);
            } else {
                show(new CompoundTag(), Reply.BUSY, m.request(), 0);
            }
            return;
        }
        var id =
                m.ticket().isEmpty()
                        ? TabletNetwork.NONE
                        : UUID.fromString(recall ? m.ticket().substring(7) : m.ticket());
        int page = op == Op.MAIL ? m.color() : 0;
        int color = op == Op.SEND ? m.color() : m.action().equals("sentLetters") ? 1 : 0;
        send(
                new Request(token, op, id, page / MAIL, m.target(), m.message(), color),
                d -> {
                    var reply =
                            op == Op.MAIL || op == Op.HISTORY
                                    ? (m.action().equals("refresh") ? Reply.REFRESH : Reply.MAIL)
                                    : "done".equals(d.getString("result"))
                                            ? Reply.DONE
                                            : Reply.FAILED;
                    show(d, reply, m.request(), page);
                });
    }

    private static void show(CompoundTag data, Reply reply, int request, int index) {
        boolean partners = reply == Reply.PARTNERS;
        var rows = new ArrayList<CompoundTag>();
        for (var tag : data.getList("rows", 10)) {
            var row = (CompoundTag) tag;
            if (!partners && row.hasUUID("id")) {
                row.putString("serialLabel", row.getUUID("id").toString());
                row.putString("shortId", CompanionIdentity.shortId(row.getUUID("id")));
            }
            if (row.contains("operation")) {
                row.putString("ticket", row.getString("operation"));
            }
            rows.add(row);
        }
        int messages = data.getBoolean("history") ? rows.size() : data.getInt("messages");
        int total = partners ? data.getInt("partners") : messages;
        int size = partners ? PARTNERS : MAIL;
        int start = data.getInt("page") * size;
        int selected =
                rows.isEmpty()
                        ? 0
                        : start
                                + Math.min(
                                        index / size == data.getInt("page") ? index % size : 0,
                                        rows.size() - 1);
        String offhand =
                data.hasUUID("partner")
                        ? data.getUUID("partner").toString()
                        : data.contains("adopt") ? "+" + data.getString("adopt") : "";
        var cursor =
                new TabletView.Cursor(
                        reply,
                        partners ? selected : 0,
                        partners ? total : 0,
                        partners ? 0 : selected,
                        messages,
                        request,
                        data.getString("featured"),
                        data.getInt("homeTotal"),
                        data.getInt("messages"));
        TabletScreen.open(
                new TabletView(
                        List.copyOf(data.getCompound("owned").getAllKeys()),
                        List.copyOf(data.getCompound("learned").getAllKeys()),
                        partners ? rows : List.of(),
                        partners ? List.of() : rows,
                        offhand,
                        cursor));
    }

    public static void settings(TabletSettingsScreen screen) {
        var p = prefs();
        screen.toggle(
                "configuration.musicDance",
                () -> p.dance,
                value -> {
                    p.dance = value;
                    save();
                });
        screen.toggle(
                "configuration.musicRotation",
                () -> p.spin,
                value -> {
                    p.spin = value;
                    save();
                });
        screen.toggle(
                "configuration.sideSqueeze",
                () -> p.side,
                value -> {
                    p.side = value;
                    save();
                });
        screen.number(
                "plushRenderDistance",
                () -> p.range,
                value -> {
                    p.range = value;
                    save();
                },
                16,
                128,
                16,
                "");
        screen.number(
                "fullDanceDistance",
                () -> p.full,
                value -> {
                    p.full = value;
                    save();
                },
                8,
                128,
                8,
                "");
        screen.toggle(
                "configuration.bondNotices",
                () -> p.bond,
                value -> {
                    p.bond = value;
                    save();
                });
        screen.toggle(
                "configuration.anniversaryNotices",
                () -> p.anniversary,
                value -> {
                    p.anniversary = value;
                    save();
                });
        screen.number(
                "noticeDuration",
                () -> p.duration,
                value -> {
                    p.duration = value;
                    save();
                },
                50,
                300,
                25,
                "%");
        screen.toggle(
                "configuration.partnerCarriedOnly",
                () -> p.carried,
                value -> {
                    p.carried = value;
                    save();
                });
        screen.toggle(
                "configuration.partnerSentOnly",
                () -> p.sent,
                value -> {
                    p.sent = value;
                    save();
                });
        screen.toggle(
                "configuration.musicParticles",
                () -> p.musicParticles,
                value -> {
                    p.musicParticles = value;
                    save();
                });
        screen.number(
                "musicParticleLimit",
                () -> p.particleLimit,
                value -> {
                    p.particleLimit = value;
                    save();
                },
                1,
                48,
                1,
                "");
        screen.number(
                "musicParticleDistance",
                () -> p.particleDistance,
                value -> {
                    p.particleDistance = value;
                    save();
                },
                4,
                64,
                4,
                "");
        screen.toggle(
                "configuration.rescueParticles",
                () -> p.rescueParticles,
                value -> {
                    p.rescueParticles = value;
                    save();
                });
        screen.number(
                "rescueParticleCount",
                () -> p.rescueCount,
                value -> {
                    p.rescueCount = value;
                    save();
                },
                2,
                48,
                2,
                "");
        screen.number(
                "particleSize",
                () -> p.particleSize,
                value -> {
                    p.particleSize = value;
                    save();
                },
                50,
                200,
                10,
                "%");
        screen.toggle(
                "configuration.voiceEvents",
                () -> Feedback.events,
                value -> {
                    Feedback.events = value;
                    save();
                });
        screen.number(
                "voiceVolume",
                () -> Math.round(Feedback.volume * 100),
                value -> {
                    Feedback.volume = value / 100f;
                    Feedback.stop();
                    save();
                },
                0,
                100,
                10,
                "%");
        screen.cycle(
                "partnerSerialDisplay",
                "configuration.serialDisplay.",
                TabletPlatform::display,
                v -> {
                    p.display = v.name().toLowerCase(Locale.ROOT);
                    save();
                });
        screen.cycle(
                "partnerSort",
                "album.order.",
                TabletPlatform::order,
                v -> {
                    p.order = v.ordinal() + 1;
                    save();
                });
        screen.cycle(
                "voiceRate",
                "configuration.voiceRate.",
                () -> Feedback.rate,
                v -> {
                    Feedback.rate = v;
                    save();
                });
        screen.toggle(
                "configuration.voiceCaptions",
                () -> Feedback.captions,
                v -> {
                    Feedback.captions = v;
                    save();
                });
    }
}
