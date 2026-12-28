package dev.bapp;

import dev.bapp.core.Bond;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.network.chat.Component;
import static net.minecraft.commands.Commands.*;

final class PartnerCommands {
    private PartnerCommands() {}
    static net.minecraft.network.chat.MutableComponent text(String key,Object... args) { return Component.translatable(Bapp.ID+"."+key,args); }
    static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment)->{
            var root=literal("bapp");
            root.then(literal("profile").executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();
                var stack=p.getOffhandItem();
                var r=PartnerLife.profile(p,stack);
                if(r==null) {
                    p.sendSystemMessage(text("fabric.owner"));
                    return 0;
                }
                p.sendSystemMessage(stack.getHoverName().copy().append(" · "+FabricPartners.id(stack)));
                int units=r.getInt("bond");
                p.sendSystemMessage(text("bond_test.result",stack.getHoverName(),units/Bond.UNIT,Bond.next(units),Bond.level(units)));
                p.sendSystemMessage(text("album.time").append(" "+r.getLong("time")+" s · "+(long)r.getDouble("meters")+" m"));
                var memories=r.getCompound("memories");
                for(String key:new java.util.TreeSet<>(memories.getAllKeys()))
                    p.sendSystemMessage(text("album.day",memories.getLong(key)).append(" · ").append(text("memory."+key)));
                return 1;
            }));
            var buffs=literal("buff");
            var keys=new java.util.ArrayList<>(PartnerBuffs.choices.keySet());
            keys.add("off");
            for(String key:keys) buffs.then(literal(key).executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();
                var target=p.pick(5,1,false);
                if(!(target instanceof net.minecraft.world.phys.BlockHitResult hit)
                        || !p.level().getBlockState(hit.getBlockPos()).is(Bapp.STATION)
                        || !PartnerBuffs.install(p,p.getOffhandItem(),key)) {
                    p.sendSystemMessage(text("fabric.upgrade"));
                    return 0;
                }
                p.sendSystemMessage(key.equals("off")?text("sew.off"):PartnerBuffs.choices.get(key).value().getDisplayName());
                return 1;
            }));
            root.then(buffs);
            MailCommands.register(root);
            dispatcher.register(root);
        });
    }
}
