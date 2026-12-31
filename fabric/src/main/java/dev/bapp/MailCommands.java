package dev.bapp;

import static dev.bapp.PartnerCommands.text;
import static net.minecraft.commands.Commands.*;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;

final class MailCommands {
    private record Draft(UUID id, UUID to, DyeColor color, String note, long expiry) {}

    private static final Map<ServerPlayer, Draft> drafts = new WeakHashMap<>();

    static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        var name =
                argument("player", StringArgumentType.word())
                        .suggests(
                                (ctx, builder) ->
                                        SharedSuggestionProvider.suggest(
                                                ctx.getSource().getOnlinePlayerNames(), builder));
        for (var color : DyeColor.values()) {
            name.then(
                    literal(color.getName())
                            .executes(ctx -> prepare(ctx, color, ""))
                            .then(
                                    argument("note", StringArgumentType.greedyString())
                                            .executes(
                                                    ctx ->
                                                            prepare(
                                                                    ctx,
                                                                    color,
                                                                    StringArgumentType.getString(
                                                                            ctx, "note")))));
        }
        root.then(literal("gift").then(name));
        root.then(
                literal("confirm")
                        .executes(
                                ctx -> {
                                    var p = ctx.getSource().getPlayerOrException();
                                    var d = drafts.remove(p);
                                    return result(
                                            p,
                                            d != null
                                                    && p.level().getGameTime() <= d.expiry
                                                    && d.id.equals(
                                                            FabricPartners.id(p.getOffhandItem()))
                                                    && PartnerMail.send(
                                                            p,
                                                            p.getServer()
                                                                    .getPlayerList()
                                                                    .getPlayer(d.to),
                                                            d.color,
                                                            d.note));
                                }));
        for (String action : List.of("claim", "return", "recall")) {
            root.then(
                    literal(action)
                            .then(
                                    argument("uuid", UuidArgument.uuid())
                                            .executes(
                                                    ctx -> {
                                                        var p =
                                                                ctx.getSource()
                                                                        .getPlayerOrException();
                                                        var id = UuidArgument.getUuid(ctx, "uuid");
                                                        return result(
                                                                p,
                                                                action.equals("claim")
                                                                        ? PartnerMail.claim(p, id)
                                                                        : PartnerMail.redirect(
                                                                                p,
                                                                                id,
                                                                                action.equals(
                                                                                        "recall")));
                                                    })));
        }
        root.then(
                literal("locate")
                        .then(
                                argument("uuid", UuidArgument.uuid())
                                        .executes(
                                                ctx -> {
                                                    var p = ctx.getSource().getPlayerOrException();
                                                    p.sendSystemMessage(
                                                            PartnerLocator.find(
                                                                    p,
                                                                    UuidArgument.getUuid(
                                                                            ctx, "uuid")));
                                                    return 1;
                                                })));
        root.then(
                literal("mail")
                        .executes(ctx -> list(ctx.getSource().getPlayerOrException(), false)));
        root.then(
                literal("history")
                        .executes(ctx -> list(ctx.getSource().getPlayerOrException(), true)));
    }

    private static int prepare(CommandContext<CommandSourceStack> ctx, DyeColor color, String note)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrException();
        drafts.remove(p);
        var to =
                p.getServer()
                        .getPlayerList()
                        .getPlayerByName(StringArgumentType.getString(ctx, "player"));
        if (to == null
                || to == p
                || to.isSpectator()
                || note.length() > 80
                || !PartnerLife.owned(p, p.getOffhandItem())) {
            return result(p, false);
        }
        drafts.put(
                p,
                new Draft(
                        FabricPartners.id(p.getOffhandItem()),
                        to.getUUID(),
                        color,
                        note,
                        p.level().getGameTime() + 600));
        p.sendSystemMessage(
                text("album.confirm", to.getGameProfile().getName())
                        .append(" · ")
                        .append(p.getOffhandItem().getHoverName())
                        .append(" · " + color.getName() + " · " + note));
        p.sendSystemMessage(text("fabric.confirm"));
        return 1;
    }

    private static int result(ServerPlayer p, boolean ok) {
        p.sendSystemMessage(text(ok ? "fabric.done" : "album.failed"));
        return ok ? 1 : 0;
    }

    private static String details(CompoundTag m) {
        if (!m.contains("sender")) {
            return "";
        }
        return " · "
                + m.getString("sender")
                + " → "
                + m.getString("recipient")
                + " · "
                + m.getString("color")
                + " · "
                + m.getString("note");
    }

    private static int list(ServerPlayer p, boolean history) {
        var ledger = FabricLedger.get(p.serverLevel());
        int count = 0;
        if (history) {
            for (var tag : ledger.history.getList(p.getUUID().toString(), 10)) {
                var m = (CompoundTag) tag;
                p.sendSystemMessage(Component.literal(m.getUUID("serial") + details(m)));
                count++;
            }
        } else {
            for (String key : ledger.parcels.getAllKeys()) {
                var m = ledger.parcels.getCompound(key);
                boolean incoming = p.getUUID().equals(m.getUUID("to"));
                if (!incoming && !p.getUUID().equals(m.getUUID("from"))) {
                    continue;
                }
                String status =
                        m.hasUUID("ticket")
                                ? "transit"
                                : switch (m.getString("kind")) {
                                    case "gift" -> incoming ? "inbox" : "gift";
                                    case "declined" -> "declined";
                                    default -> "safe";
                                };
                p.sendSystemMessage(
                        text("album.status." + status).append(" · " + key + details(m)));
                count++;
            }
        }
        if (count == 0) {
            p.sendSystemMessage(text("album.empty"));
        }
        return count;
    }
}
