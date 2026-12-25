package dev.bapp;

import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Privileged inspection and explicit repair. The tablet cannot submit either operation. */
final class CustodyCommands {
    private CustodyCommands() {}

    static void register(RegisterCommandsEvent event) {
        var root=Commands.literal("bapp").requires(s->s.hasPermission(3));
        root.then(StorageCommands.commands());
        root.then(Commands.literal("inspect").then(Commands.argument("serial",UuidArgument.uuid()).executes(c->{
            String id=UuidArgument.getUuid(c,"serial").toString();
            var ledger=CompanionLedger.get(c.getSource().getLevel());
            String message="BAPP "+id+" generation="+ledger.generation(id)+" retired="+ledger.retired(id)
                    +" desk="+ledger.desk.status(id)+" pending="+ledger.returns.contains(id)
                    +" offline="+ledger.presence.offline(id)+" hold="+ledger.safety.reason(id)
                    +" journal="+ledger.journal.evidence(id).getString("action");
            c.getSource().sendSuccess(()->Component.literal(message),false);
            return 1;
        })));
        for(String action:new String[]{"restore","reconcile","salvage"}) {
            root.then(Commands.literal(action).then(Commands.argument("player",EntityArgument.player())
                .then(Commands.argument("serial",UuidArgument.uuid()).then(Commands.literal("confirm").executes(c->{
                    ServerPlayer p=EntityArgument.getPlayer(c,"player");
                    UUID serial=UuidArgument.getUuid(c,"serial");
                    boolean ok=switch(action) {
                        case "restore" -> ServiceDesk.of(p).restore(p,serial.toString());
                        case "salvage" -> CustodyRepair.salvage(p,serial);
                        default -> CustodyRepair.reconcile(p,serial);
                    };
                    LogUtils.getLogger().info("BAPP {} by {} for {} serial {} success={}",action,
                            c.getSource().getTextName(),p.getUUID(),serial,ok);
                    if(ok) c.getSource().sendSuccess(()->Component.literal("BAPP + "+serial),true);
                    else c.getSource().sendFailure(Component.literal("BAPP × "+serial));
                    return ok?1:0;
                })))));
        }
        event.getDispatcher().register(root);
    }
}
