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
    private record Rule(String design,String base,String trigger,int amount,Item item,Press press,VariantEvent event) {}

    record Press(boolean all,List<String> conditions,Item catalyst) {
        boolean matches(Player p,boolean music) {
            for(String condition:conditions) {
                boolean match=switch(condition) {
                    case "music" -> music;
                    case "snow" -> p.isInPowderSnow;
                    case "rain" -> p.level().isRainingAt(p.blockPosition());
                    case "night" -> p.level().isNight();
                    case "offhand" -> p.getOffhandItem().is(catalyst);
                    default -> throw new IllegalStateException(condition);
                };
                if(match!=all) return !all;
            }
            return all;
        }

        Component hint(Component base) {
            var result=Component.translatable(Bapp.ID+".unlock.press_"+(all?"all":"any"),base);
            for(int i=0;i<conditions.size();i++) {
                if(i!=0) result.append(all?" + ":" / ");
                String key=conditions.get(i);
                result.append(Component.translatable(Bapp.ID+".unlock.condition."+key,
                        catalyst==null?"":catalyst.getDescription()));
            }
            return result;
        }
    }

    static Press pressRule(JsonObject row) {
        String mode=text(row,"match");
        if(!Set.of("all","any").contains(mode) || !text(row,"trigger").equals("press"))
            throw new IllegalArgumentException("Invalid press mode");
        var names=new TreeSet<String>();
        for(var value:row.getAsJsonArray("conditions")) {
            if(!(value instanceof JsonPrimitive v) || !v.isString()
                    || !Set.of("music","snow","rain","night","offhand").contains(v.getAsString())
                    || !names.add(v.getAsString())) throw new IllegalArgumentException("Invalid press condition");
        }
        boolean needsItem=names.contains("offhand");
        if(names.isEmpty() || row.size()!=(needsItem?4:3)) throw new IllegalArgumentException("Invalid press fields");
        return new Press(mode.equals("all"),List.copyOf(names),needsItem?vanilla(row):null);
    }

    private static Item vanilla(JsonObject row) {
        String id=text(row,"item");
        if(!id.matches("minecraft:[a-z0-9_.-]+")) throw new IllegalArgumentException("Invalid item "+id);
        var item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if(item==Items.AIR) throw new IllegalArgumentException("Unknown vanilla item "+id);
        return item;
    }
    private static final Map<String,Rule> rules=new LinkedHashMap<>();
    private static final Map<String,List<Rule>> byBase=new HashMap<>();
    private static int maxRadius;
    private static final Set<String> actions=new HashSet<>();
    static boolean listens(String action) { return actions.contains(action); }

    private static String text(JsonObject row,String key) {
        if(row.get(key) instanceof JsonPrimitive v && v.isString()) return v.getAsString();
        throw new IllegalArgumentException("Expected string "+key);
    }

    private static int number(JsonObject row,String key) {
        if(row.get(key) instanceof JsonPrimitive v && v.isNumber() && v.getAsString().matches("[1-9]|[12][0-9]|3[0-2]"))
            return v.getAsInt();
        throw new IllegalArgumentException("Expected 1..32 for "+key);
    }

    private static Rule parse(String design,String base,JsonObject row,int version) {
        String kind=text(row,"trigger");
        int amount=0;
        Item item=null;
        switch(kind) {
            case "paper","dance","snow","minecart" -> {}
            case "biomes" -> amount=number(row,"count");
            case "explosion" -> amount=number(row,"radius");
            case "offhand" -> item=vanilla(row);
            case "event" -> {
                if(version!=3) throw new IllegalArgumentException("event requires v3");
                var event=VariantEvent.parse(row);
                int radius=event.action().equals("explosion")?Integer.parseInt(event.value()):0;
                return new Rule(design,base,kind,radius,null,null,event);
            }
            case "press" -> {
                if(version<2) throw new IllegalArgumentException("press requires v2");
                var press=pressRule(row);
                return new Rule(design,base,kind,0,press.catalyst,press,null);
            }
            default -> throw new IllegalArgumentException("Unknown trigger "+kind);
        }
        if(row.size()!=(amount>0 || item!=null ? 2 : 1)) throw new IllegalArgumentException("Unexpected fields "+design);
        return new Rule(design,base,kind,amount,item,null,null);
    }

    static void load() {
        try(var stream=Objects.requireNonNull(VariantUnlocks.class.getResourceAsStream("/bapp/variant_unlocks.json"));
            var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            var root=JsonParser.parseReader(reader).getAsJsonObject();
            int version=number(root,"version");
            if(root.size()!=2 || version>3) throw new IOException("Invalid version");
            var rows=root.getAsJsonObject("rules");
            var signature=new StringBuilder();
            for(String id:Bapp.PLUSHIES.keySet()) {
                String base=HeldBuffs.student(id);
                if(base.equals(id)) continue;
                var rule=rows.has(id) ? parse(id,base,rows.getAsJsonObject(id),version)
                        : new Rule(id,base,HeldBuffs.variants().containsKey(id)?"dance":"paper",0,null,null,null);
                rules.put(id,rule);
                signature.append(id).append(':').append(base).append(':').append(rule.trigger).append(':')
                        .append(rule.amount).append(':').append(rule.item==null?"":BuiltInRegistries.ITEM.getKey(rule.item)).append(';');
                if(rule.press!=null) signature.append(rule.press.all).append(rule.press.conditions).append(';');
                if(rule.event!=null) signature.append(rule.event.action()).append(':').append(rule.event.value())
                        .append(':').append(rule.event.all()).append(rule.event.conditions()).append(';');
                if(!special(id) || !RoleLifecycle.active(id)) continue;
                if(!RoleLifecycle.active(base)) throw new IOException("Inactive base "+base);
                if(rule.event!=null) actions.add(rule.event.action());
                byBase.computeIfAbsent(base,k->new ArrayList<>()).add(rule);
                if(rule.trigger.equals("explosion") || rule.event!=null && rule.amount>0) maxRadius=Math.max(maxRadius,rule.amount);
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
        if(rule.event!=null) return rule.event.hint(Bapp.PLUSHIES.get(rule.base).get().getDescription());
        if(rule.press!=null) return rule.press.hint(Bapp.PLUSHIES.get(rule.base).get().getDescription());
        return Component.translatable(Bapp.ID+".unlock."+rule.trigger,
                Bapp.PLUSHIES.get(rule.base).get().getDescription(),
                rule.item==null ? rule.amount : rule.item.getDescription());
    }

    static void press(Player p,String base,boolean music) { press(p,base,music,null); }

    static void press(Player p,String base,boolean music,PlushEntity doll) {
        if(p.level().isClientSide || p.isSpectator() || !p.isAlive()) return;
        for(var rule:byBase.getOrDefault(base,List.of())) {
            boolean match=switch(rule.trigger) {
                case "event" -> rule.event.action().equals("press") && rule.event.matches(p,music,doll);
                case "press" -> rule.press.matches(p,music);
                case "dance" -> music;
                case "snow" -> p.isInPowderSnow;
                case "offhand" -> p.getOffhandItem().is(rule.item);
                default -> false;
            };
            if(match) Patterns.discover(p,rule.design);
        }
    }

    static void signal(Player p,String action,String value) {
        if(p==null || p.level().isClientSide || p.isSpectator() || !p.isAlive()) return;
        signalHand(p,p.getMainHandItem(),action,value);
        signalHand(p,p.getOffhandItem(),action,value);
    }

    private static void signalHand(Player p,ItemStack stack,String action,String value) {
        if(stack.getItem() instanceof PlushItem) signalBase(p,Companions.role(stack),action,value);
    }

    static void signalBase(Player p,String base,String action,String value) {
        if(!listens(action) || p.level().isClientSide || p.isSpectator() || !p.isAlive()) return;
        for(var rule:byBase.getOrDefault(base,List.of())) {
            var event=rule.event;
            if(event!=null && event.action().equals(action) && event.value().equals(value)
                    && event.matches(p,false)) Patterns.discover(p,rule.design);
        }
    }

    static void tick(Player p) {
        held(p,p.getMainHandItem(),-1);
        held(p,p.getOffhandItem(),-1);
        if(listens("wear")) signalHand(p,p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD),"wear","");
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
                if(distanceSquared<=rule.amount*rule.amount && (rule.trigger.equals("explosion")
                        || rule.event!=null && rule.amount>0 && rule.event.matches(p,false)))
                    Patterns.discover(p,rule.design);
            } else if(rule.event!=null) {
                if(rule.event.sampled(p,stack)) Patterns.discover(p,rule.design);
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
