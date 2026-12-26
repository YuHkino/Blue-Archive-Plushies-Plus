package dev.bapp;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/** Built-in design rules. Discovery is server-owned and never consumes the catalyst. */
public final class VariantUnlocks {
    private VariantUnlocks() {}
    private record Rule(String design,String base,String trigger,int amount,Item item) {}
    private static final Map<String,Rule> rules=new LinkedHashMap<>();
    private static final Map<String,List<Rule>> byBase=new HashMap<>();
    private static int maxRadius;

    private static String text(JsonObject row,String key) {
        if(row.get(key) instanceof JsonPrimitive v && v.isString()) return v.getAsString();
        throw new IllegalArgumentException("Expected string "+key);
    }

    private static int number(JsonObject row,String key) {
        if(row.get(key) instanceof JsonPrimitive v && v.isNumber() && v.getAsString().matches("[1-9]|[12][0-9]|3[0-2]"))
            return v.getAsInt();
        throw new IllegalArgumentException("Expected 1..32 for "+key);
    }

    private static Rule parse(String design,String base,JsonObject row) {
        String kind=text(row,"trigger");
        int amount=0;
        Item item=null;
        switch(kind) {
            case "paper","dance","snow","minecart" -> {}
            case "biomes" -> amount=number(row,"count");
            case "explosion" -> amount=number(row,"radius");
            case "offhand" -> {
                String id=text(row,"item");
                var key=ResourceLocation.parse(id);
                if(!id.matches("minecraft:[a-z0-9_.-]+") || !id.equals(key.toString())
                        || (item=BuiltInRegistries.ITEM.get(key))==Items.AIR)
                    throw new IllegalArgumentException("Unknown vanilla item "+id);
            }
            default -> throw new IllegalArgumentException("Unknown trigger "+kind);
        }
        if(row.size()!=(amount>0 || item!=null ? 2 : 1)) throw new IllegalArgumentException("Unexpected fields "+design);
        return new Rule(design,base,kind,amount,item);
    }

    static void load() {
        try(var stream=Objects.requireNonNull(VariantUnlocks.class.getResourceAsStream("/bapp/variant_unlocks.json"));
            var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            var root=JsonParser.parseReader(reader).getAsJsonObject();
            if(root.size()!=2 || !"1".equals(String.valueOf(root.get("version")))) throw new IOException("Invalid version");
            var rows=root.getAsJsonObject("rules");
            var signature=new StringBuilder();
            for(String id:Bapp.PLUSHIES.keySet()) {
                String base=HeldBuffs.student(id);
                if(base.equals(id)) continue;
                var rule=rows.has(id) ? parse(id,base,rows.getAsJsonObject(id))
                        : new Rule(id,base,HeldBuffs.variants().containsKey(id)?"dance":"paper",0,null);
                rules.put(id,rule);
                signature.append(id).append(':').append(base).append(':').append(rule.trigger).append(':')
                        .append(rule.amount).append(':').append(rule.item==null?"":BuiltInRegistries.ITEM.getKey(rule.item)).append(';');
                if(!special(id) || !RoleLifecycle.active(id)) continue;
                if(!RoleLifecycle.active(base)) throw new IOException("Inactive base "+base);
                byBase.computeIfAbsent(base,k->new ArrayList<>()).add(rule);
                if(rule.trigger.equals("explosion")) maxRadius=Math.max(maxRadius,rule.amount);
            }
            if(!rules.keySet().containsAll(rows.keySet())) throw new IOException("Unknown variant");
            RoleLifecycle.bindUnlocks(signature.toString());
        } catch(IOException ex) { throw new IllegalStateException("Invalid variant_unlocks.json",ex); }
    }

    public static boolean special(String id) {
        var rule=rules.get(id);
        return rule!=null && !rule.trigger.equals("paper");
    }

    public static Component hint(String id) {
        var rule=rules.get(id);
        return Component.translatable(Bapp.ID+".unlock."+rule.trigger,
                Bapp.PLUSHIES.get(rule.base).get().getDescription(),
                rule.item==null ? rule.amount : rule.item.getDescription());
    }

    static void press(Player p,String base,boolean music) {
        if(p.level().isClientSide || p.isSpectator() || !p.isAlive()) return;
        for(var rule:byBase.getOrDefault(base,List.of())) {
            boolean match=switch(rule.trigger) {
                case "dance" -> music;
                case "snow" -> p.isInPowderSnow;
                case "offhand" -> p.getOffhandItem().is(rule.item);
                default -> false;
            };
            if(match) Patterns.discover(p,rule.design);
        }
    }

    static void tick(Player p) {
        held(p,p.getMainHandItem(),-1);
        held(p,p.getOffhandItem(),-1);
    }

    static void explosion(ExplosionEvent.Detonate event) {
        if(maxRadius==0 || event.getLevel().isClientSide) return;
        var center=event.getExplosion().center();
        for(var p:event.getLevel().players()) {
            double distance=p.distanceToSqr(center);
            if(distance>maxRadius*maxRadius) continue;
            held(p,p.getMainHandItem(),distance);
            held(p,p.getOffhandItem(),distance);
        }
    }

    static void held(Player p,ItemStack stack,double distanceSquared) {
        if(!(stack.getItem() instanceof PlushItem) || p.level().isClientSide || p.isSpectator() || !p.isAlive()) return;
        for(var rule:byBase.getOrDefault(Companions.role(stack),List.of())) {
            if(distanceSquared>=0) {
                if(rule.trigger.equals("explosion") && distanceSquared<=rule.amount*rule.amount)
                    Patterns.discover(p,rule.design);
            } else if(rule.trigger.equals("minecart") && p.getVehicle() instanceof AbstractMinecart) {
                Patterns.discover(p,rule.design);
            } else if(rule.trigger.equals("biomes") && !Patterns.known(p,rule.design)
                    && p.level().hasChunkAt(p.blockPosition())) {
                p.level().getBiome(p.blockPosition()).unwrapKey().ifPresent(key->visit(p,rule.design,key.location()));
            }
        }
    }

    static void visit(Player p,String design,ResourceLocation biome) {
        var rule=rules.get(design);
        if(rule==null || !rule.trigger.equals("biomes") || p.isSpectator() || p.level().isClientSide
                || Patterns.known(p,design)) return;
        var data=Patterns.data(p);
        String key="biomes/"+design;
        var visited=Companions.child(data,key);
        if(!visited.contains(biome.toString())) visited.putBoolean(biome.toString(),true);
        if(visited.size()>=rule.amount) {
            Patterns.discover(p,design);
            data.remove(key);
        }
    }
}
