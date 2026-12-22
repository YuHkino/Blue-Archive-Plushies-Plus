package dev.bapp;

import com.google.gson.*;
import dev.bapp.core.MusicWheel;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Reviewed classpath exports. Both sides use the same mod build, independent of Studio. */
public final class Motions {
    public static final String SELECTED = Bapp.ID+":action";
    public record Entry(MusicWheel.Action action, Map<String,String> models) {
        public Entry { models=Map.copyOf(models); }
    }
    public record Catalogue(MusicWheel wheel,int capacity,Map<String,Entry> entries) {
        public Catalogue { entries=Map.copyOf(entries); }
    }
    private static final class Loaded { static final Catalogue DATA=load(); }
    public static Catalogue catalogue() { return Loaded.DATA; }
    public static String target(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(); }
    public static String selected(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getString(SELECTED);
    }
    public static void select(ItemStack stack,String id) {
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
            if(id.equals(MusicWheel.DEFAULT)) tag.remove(SELECTED);
            else tag.putString(SELECTED,id);
        });
    }
    public static String fingerprint(byte[] bytes) {
        bytes=new String(bytes,StandardCharsets.UTF_8).replace("\r\n","\n").getBytes(StandardCharsets.UTF_8);
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static byte[] resource(String path) throws IOException {
        try(var input=Objects.requireNonNull(Bapp.class.getResourceAsStream("/"+path),path)) {
            return input.readAllBytes();
        }
    }
    private static Catalogue load() {
        try {
            var index=JsonParser.parseString(new String(resource("bapp/motions.json"),StandardCharsets.UTF_8)).getAsJsonObject();
            String prefix="bapp/";
            if(System.getProperty("bapp.testWithJei")!=null && index.getAsJsonArray("files").isEmpty()
                    && Bapp.class.getResource("/bapp/test/motions.json")!=null) {
                prefix="bapp/test/";
                index=JsonParser.parseString(new String(resource(prefix+"motions.json"),StandardCharsets.UTF_8)).getAsJsonObject();
            }
            int capacity=index.has("capacity")?Integer.parseInt(index.get("capacity").toString()):MusicWheel.DEFAULT_CAPACITY;
            if(!index.get("version").toString().equals("1") || capacity<2 || capacity>12)
                throw new IllegalArgumentException("Invalid motion catalogue");
            var sizes=new HashMap<String,Integer>();
            var hashes=new HashMap<String,String>();
            for(String id:Bapp.PLUSHIES.keySet()) {
                var bytes=resource("assets/"+Bapp.ID+"/models/block/"+id+".json");
                sizes.put(id,JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("elements").size());
                hashes.put(id,fingerprint(bytes));
            }
            var entries=new LinkedHashMap<String,Entry>();
            for(var file:index.getAsJsonArray("files")) {
                String name=file.getAsString();
                if(!name.matches("[a-z0-9_-]+") || entries.size()>=256)
                    throw new IllegalArgumentException("Invalid motion file "+name);
                var raw=resource(prefix+"motions/"+name+".json");
                String json=new String(raw,StandardCharsets.UTF_8);
                if(raw.length>262144) throw new IllegalArgumentException("Motion too large");
                var action=MotionDraft.read(new StringReader(json),sizes);
                var models=new HashMap<String,String>();
                var bindings=JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("models");
                if(bindings!=null) bindings.entrySet().forEach(e->models.put(e.getKey(),e.getValue().getAsString()));
                if(action.clip().hasParts()) for(String target:action.targets())
                    if(!Objects.equals(hashes.get(target),models.get(target)))
                        throw new IllegalArgumentException("Motion model binding mismatch "+target);
                if(!name.equals(action.id()) || entries.putIfAbsent(name,new Entry(action,models))!=null)
                    throw new IllegalArgumentException("Duplicate or mismatched motion "+name);
            }
            var wheel=new MusicWheel(entries.values().stream().map(Entry::action).toList());
            return new Catalogue(wheel,capacity,entries);
        } catch(Exception e) { throw new IllegalStateException("Invalid BAPP motion exports",e); }
    }
    private Motions() {}
}
