package dev.bapp;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Permission inherited from /bapp. No whole-world scans; no editing third-party inventories. */
final class StorageCommands {
    private StorageCommands() {}

    static void stop(ServerStoppingEvent event) {
        CompanionLedger.get(event.getServer().overworld()).journal.finish();
    }

    static void tick(ServerTickEvent.Post event) {
        var ledger = CompanionLedger.get(event.getServer().overworld());
        ledger.returns.advance(event.getServer().getPlayerList()::getPlayer);
    }

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var root = literal("storage");
        for (String op : new String[] {"status", "audit"}) {
            root.then(literal(op).executes(c -> run(c.getSource(), op)));
        }
        var cleanup = literal("cleanup");
        for (String op : new String[] {"preview", "confirm"}) {
            cleanup.then(literal(op).executes(c -> run(c.getSource(), op)));
        }
        return root.then(cleanup);
    }

    private static int run(CommandSourceStack source, String action) {
        var ledger = CompanionLedger.get(source.getLevel());
        String details =
                switch (action) {
                    case "audit" -> " inconsistent=" + ledger.journal.audit();
                    case "preview", "confirm" ->
                            " stale=" + ledger.cleanup(action.equals("confirm"));
                    default -> "";
                };
        String message =
                "BAPP "
                        + action
                        + " identities="
                        + ledger.registry.size()
                        + " quarantine="
                        + ledger.quarantine.size()
                        + " desk="
                        + ledger.desk.size()
                        + " queued="
                        + ledger.returns.count()
                        + " holds="
                        + ledger.safety.size()
                        + " "
                        + ledger.journal.stats()
                        + details;
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }
}
