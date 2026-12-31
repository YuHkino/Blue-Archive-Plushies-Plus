package dev.bapp;

import static net.minecraft.commands.Commands.*;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import dev.bapp.core.Bond;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.BlockHitResult;

final class PartnerCommands {
    private PartnerCommands() {}

    static MutableComponent text(String key, Object... args) {
        return Component.translatable(Bapp.ID + "." + key, args);
    }

    private static int storage(CommandSourceStack source, String action) {
        var ledger = FabricLedger.get(source.getLevel());
        String detail =
                switch (action) {
                    case "audit" -> ledger.audit(source.getLevel());
                    case "preview", "confirm" ->
                            " stale=" + ledger.cleanup(action.equals("confirm"));
                    default -> "";
                };
        if (action.equals("confirm")) {
            com.mojang.logging.LogUtils.getLogger()
                    .info("BAPP queue cleanup by {}{}", source.getTextName(), detail);
        }
        source.sendSuccess(() -> Component.literal(ledger.summary() + detail), false);
        return 1;
    }

    static void init() {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, access, environment) -> {
                    var root = literal("bapp");
                    root.then(literal("profile").executes(PartnerCommands::profile));
                    var buffs = literal("buff");
                    var keys = new ArrayList<>(PartnerBuffs.choices.keySet());
                    keys.add("off");
                    for (String key : keys) {
                        buffs.then(literal(key).executes(ctx -> install(ctx, key)));
                    }
                    root.then(buffs);
                    root.then(
                            literal("inspect")
                                    .requires(s -> s.hasPermission(3))
                                    .then(
                                            argument("id", UuidArgument.uuid())
                                                    .executes(PartnerCommands::inspect)));
                    var storage = literal("storage").requires(s -> s.hasPermission(3));
                    for (String action : List.of("status", "audit")) {
                        storage.then(
                                literal(action).executes(ctx -> storage(ctx.getSource(), action)));
                    }
                    var cleanup = literal("cleanup");
                    for (String action : List.of("preview", "confirm")) {
                        cleanup.then(
                                literal(action).executes(ctx -> storage(ctx.getSource(), action)));
                    }
                    root.then(storage.then(cleanup));
                    root.then(
                            literal("reconcile")
                                    .requires(s -> s.hasPermission(3))
                                    .then(
                                            argument("player", EntityArgument.player())
                                                    .then(
                                                            argument("id", UuidArgument.uuid())
                                                                    .executes(
                                                                            PartnerCommands
                                                                                    ::previewReconcile)
                                                                    .then(
                                                                            literal("confirm")
                                                                                    .executes(
                                                                                            PartnerCommands
                                                                                                    ::confirmReconcile)))));
                    MailCommands.register(root);
                    dispatcher.register(root);
                });
    }

    private static int profile(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrException();
        var stack = p.getOffhandItem();
        var r = PartnerLife.profile(p, stack);
        if (r == null) {
            p.sendSystemMessage(text("fabric.owner"));
            return 0;
        }
        p.sendSystemMessage(stack.getHoverName().copy().append(" · " + FabricPartners.id(stack)));
        int units = r.getInt("bond");
        p.sendSystemMessage(
                text(
                        "bond_test.result",
                        stack.getHoverName(),
                        units / Bond.UNIT,
                        Bond.next(units),
                        Bond.level(units)));
        p.sendSystemMessage(
                text("album.time")
                        .append(
                                " "
                                        + r.getLong("time")
                                        + " s · "
                                        + (long) r.getDouble("meters")
                                        + " m"));
        var memories = r.getCompound("memories");
        for (String key : new TreeSet<>(memories.getAllKeys())) {
            p.sendSystemMessage(
                    text("album.day", memories.getLong(key))
                            .append(" · ")
                            .append(text("memory." + key)));
        }
        return 1;
    }

    private static int install(CommandContext<CommandSourceStack> ctx, String key)
            throws CommandSyntaxException {
        var p = ctx.getSource().getPlayerOrException();
        var target = p.pick(5, 1, false);
        if (!(target instanceof BlockHitResult hit)
                || !p.level().getBlockState(hit.getBlockPos()).is(Bapp.STATION)
                || !PartnerBuffs.install(p, p.getOffhandItem(), key)) {
            p.sendSystemMessage(text("fabric.upgrade"));
            return 0;
        }
        p.sendSystemMessage(
                key.equals("off")
                        ? text("sew.off")
                        : PartnerBuffs.choices.get(key).value().getDisplayName());
        return 1;
    }

    private static int inspect(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        var id = UuidArgument.getUuid(ctx, "id");
        var ledger = FabricLedger.get(ctx.getSource().getLevel());
        ctx.getSource().sendSuccess(() -> Component.literal(ledger.inspect(id)), false);
        return 1;
    }

    private static int previewReconcile(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        var player = EntityArgument.getPlayer(ctx, "player");
        var id = UuidArgument.getUuid(ctx, "id");
        boolean ok = PartnerMail.canReconcile(player, id);
        ctx.getSource()
                .sendSuccess(
                        () -> text(ok ? "fabric.eligible" : "fabric.reconcileFailed", id), false);
        return ok ? 1 : 0;
    }

    private static int confirmReconcile(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        var player = EntityArgument.getPlayer(ctx, "player");
        var id = UuidArgument.getUuid(ctx, "id");
        boolean ok = PartnerMail.reconcile(player, id);
        LogUtils.getLogger()
                .info(
                        "BAPP reconcile by {} for {} serial {} success={}",
                        ctx.getSource().getTextName(),
                        player.getUUID(),
                        id,
                        ok);
        if (ok) {
            ctx.getSource().sendSuccess(() -> text("fabric.reconciled", id), true);
        } else {
            ctx.getSource().sendFailure(text("fabric.reconcileFailed", id));
        }
        return ok ? 1 : 0;
    }
}
