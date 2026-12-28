package dev.bapp;

import com.google.gson.JsonObject;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

public final class Patterns {
    private static final AttachmentType<CompoundTag> DATA=AttachmentRegistry.<CompoundTag>builder()
            .persistent(CompoundTag.CODEC).copyOnDeath().buildAndRegister(Bapp.id("patterns"));
    private record Rule(Item base,String role,String trigger,JsonObject row) {}
    private static final List<Rule> rules=new ArrayList<>();

    static void init(JsonObject buffs) {
        buffs.entrySet().forEach(entry->{
            var variants=entry.getValue().getAsJsonObject().getAsJsonArray("variants");
            if(variants==null) return;
            for(var variant:variants) {
                String role=variant.getAsString();
                var row=Bapp.rules.getAsJsonObject(role);
                rules.add(new Rule(Bapp.PLUSHIES.get(entry.getKey()),role,row.get("trigger").getAsString(),row));
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(world->{
            Music.tick(world);
            if(world.getGameTime()%10==0) world.players().forEach(Patterns::held);
        });
    }

    static Component hint(String role) {
        var rule=rules.stream().filter(r->r.role.equals(role)).findFirst().orElseThrow();
        Object arg=switch(rule.trigger) {
            case "biomes" -> rule.row.get("count").getAsInt();
            case "explosion" -> rule.row.get("radius").getAsInt();
            case "offhand" -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                    rule.row.get("item").getAsString())).getDescription();
            default -> "";
        };
        return Component.translatable(Bapp.ID+".unlock."+rule.trigger,rule.base.getDescription(),arg);
    }
    static boolean special(String role) {
        return rules.stream().anyMatch(rule->rule.role.equals(role) && !rule.trigger.equals("paper"));
    }
    static boolean known(Player p,String role) {
        var tag=p.getAttached(DATA);
        return tag!=null && tag.getBoolean("doll/"+role);
    }
    private static CompoundTag copy(Player p) {
        var old=p.getAttached(DATA);
        return old==null ? new CompoundTag() : old.copy();
    }
    static void learn(Player p,String role) {
        var tag=copy(p);
        tag.putBoolean("doll/"+role,true);
        p.setAttached(DATA,tag);
    }
    private static void discover(Player p,Rule rule) {
        if(!RoleLifecycle.active(rule.role) || known(p,rule.role) || p.isSpectator() || !p.isAlive()) return;
        learn(p,rule.role);
        p.displayClientMessage(Component.translatable(Bapp.ID+".sew.found",
                Bapp.PLUSHIES.get(rule.role).getDescription()),false);
    }
    static void press(Player p,Item base,boolean dancing) {
        for(var rule:rules) if(rule.base==base && switch(rule.trigger) {
            case "dance" -> dancing;
            case "snow" -> p.isInPowderSnow;
            case "offhand" -> p.getOffhandItem().is(BuiltInRegistries.ITEM.get(
                    ResourceLocation.parse(rule.row.get("item").getAsString())));
            default -> false;
        }) discover(p,rule);
    }
    public static void explosion(ServerLevel world,Vec3 center) {
        for(var p:world.players()) explosionAt(p,p.distanceToSqr(center));
    }
    static void explosionAt(Player p,double distanceSquared) {
        for(var rule:rules) if(rule.trigger.equals("explosion")) {
            int radius=rule.row.get("radius").getAsInt();
            if(p.isHolding(rule.base) && distanceSquared<=radius*radius)
                discover(p,rule);
        }
    }
    static void held(Player p) {
        if(p.isSpectator() || !p.isAlive()) return;
        for(var rule:rules) if(p.isHolding(rule.base) && !known(p,rule.role)) {
            if(rule.trigger.equals("minecart") && p.getVehicle() instanceof AbstractMinecart) discover(p,rule);
            if(rule.trigger.equals("biomes") && p.level().hasChunkAt(p.blockPosition())) {
                p.level().getBiome(p.blockPosition()).unwrapKey().ifPresent(key->visit(p,key.location()));
            }
        }
    }
    static void visit(Player p,ResourceLocation biome) {
        for(var rule:rules) {
            if(!rule.trigger.equals("biomes") || !p.isHolding(rule.base) || known(p,rule.role)) continue;
            var tag=copy(p);
            var visits=tag.getCompound(rule.role);
            String id=biome.toString();
            if(visits.contains(id)) continue;
            visits.putBoolean(id,true);
            tag.put(rule.role,visits);
            p.setAttached(DATA,tag);
            if(visits.size()>=rule.row.get("count").getAsInt()) discover(p,rule);
        }
    }
}
