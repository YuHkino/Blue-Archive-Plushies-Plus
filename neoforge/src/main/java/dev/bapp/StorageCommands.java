package dev.bapp;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static net.minecraft.commands.Commands.literal;

/** Permission inherited from /bapp. No whole-world scans; no editing third-party inventories. */
final class StorageCommands {
    private StorageCommands() {}

    static void stop(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        CompanionLedger.get(event.getServer().overworld()).journal.finish();
    }

    static void tick(ServerTickEvent.Post event) {
        var ledger=CompanionLedger.get(event.getServer().overworld());
        ledger.journal.step();
        ledger.returns.advance(event.getServer().getPlayerList()::getPlayer);
    }

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var root=literal("storage");
        for(String op:new String[]{"status","audit"})
            root.then(literal(op).executes(c->run(c.getSource(),op)));
        root.then(literal("compact").then(literal("confirm").executes(c->run(c.getSource(),"compact"))));
        var cleanup=literal("cleanup");
        for(String op:new String[]{"preview","confirm"})
            cleanup.then(literal(op).executes(c->run(c.getSource(),op)));
        return root.then(cleanup);
    }

    private static int run(CommandSourceStack source,String action) {
        var ledger=CompanionLedger.get(source.getLevel());
        if(action.equals("compact") && !ledger.journal.compact()) {
            source.sendFailure(Component.literal("BAPP × "+ledger.journal.stats()));
            return 0;
        }
        String details=switch(action) {
            case "audit" -> " inconsistent="+ledger.journal.audit();
            case "preview","confirm" -> " stale="+ledger.cleanup(action.equals("confirm"));
            default -> "";
        };
        String message="BAPP "+action+" identities="+ledger.registry.size()+" retired="+ledger.retiredCount()
                +" partial="+ledger.presence.partialCount()+" quarantine="+ledger.quarantine.size()
                +" desk="+ledger.desk.size()+" queued="+ledger.returns.count()+" holds="+ledger.safety.size()
                +" "+ledger.journal.stats()+details;
        source.sendSuccess(()->Component.literal(message),false);
        return 1;
    }
}
