package dev.bapp;

import com.google.gson.*;
import java.util.*;
import java.util.function.Function;

/** Client resource data, independent of player identity, menus and the sound engine. */
public final class StudentCatalog {
    public static final int LIMIT=30;
    public static final List<String> ACTIONS=List.of("chat","hold","release","rescue",
            "idle","encounter","eat","eat_moving");
    public record Field(String id,String label,String value) {}
    public record Profile(List<Field> fields,List<Field> sections) {
        public static final Profile EMPTY=new Profile(List.of(),List.of());
    }
    public record Line(String id,String category,String sound,String title,Map<String,String> captions) {}
    private StudentCatalog() {}

    private static String string(JsonObject row,String key,int max) {
        var value=row.get(key);
        if(value==null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank() || value.getAsString().length()>max)
            throw new IllegalArgumentException("Invalid "+key);
        return value.getAsString();
    }

    private static String key(JsonObject row,String name) {
        String value=string(row,name,160);
        if(!value.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("Invalid "+name);
        return value;
    }

    private static boolean extendsBase(JsonObject data) {
        if(!data.has("version") || !"1".equals(data.get("version").toString()))
            throw new IllegalArgumentException("Unsupported student resource");
        return switch(data.has("mode")?key(data,"mode"):"replace") {
            case "replace" -> false;
            case "extend" -> true;
            default -> throw new IllegalArgumentException("Unknown inheritance mode");
        };
    }

    private static JsonArray rows(JsonObject data,String name,int max) {
        var values=data.has(name)?data.getAsJsonArray(name):new JsonArray();
        if(values.size()>max) throw new IllegalArgumentException("Too many "+name);
        return values;
    }

    private static <T> List<T> merge(JsonObject data,String name,List<T> base,Function<T,String> id,
                                     Function<JsonObject,T> parse,int max) {
        var result=new LinkedHashMap<String,T>();
        if(extendsBase(data)) for(var value:base) result.put(id.apply(value),value);
        var seen=new HashSet<String>();
        for(var element:rows(data,name,max)) {
            var row=element.getAsJsonObject();
            var k=key(row,"id");
            if(!seen.add(k)) throw new IllegalArgumentException("Duplicate entry "+k);
            if(row.has("remove") && "true".equals(row.get("remove").toString())) result.remove(k);
            else result.put(k,parse.apply(row));
        }
        if(result.size()>max) throw new IllegalArgumentException("Too many inherited "+name);
        return List.copyOf(result.values());
    }

    public static Profile profile(JsonObject data,Profile base) {
        if(data==null) return base;
        Function<JsonObject,Field> field=row->new Field(key(row,"id"),key(row,"label"),key(row,"value"));
        return new Profile(merge(data,"fields",base.fields(),Field::id,field,16),
                merge(data,"sections",base.sections(),Field::id,field,12));
    }

    private static Line line(JsonObject row) {
        String sound=string(row,"sound",192);
        if(!sound.matches("[a-z0-9_.-]+(/[a-z0-9_.-]+)*") || sound.contains(".."))
            throw new IllegalArgumentException("Invalid sound");
        var captions=new HashMap<String,String>();
        if(row.has("captions")) {
            var values=row.getAsJsonObject("captions");
            for(String locale:List.of("zh_cn","en_us","ja_jp","ko_kr"))
                if(values.has(locale)) captions.put(locale,string(values,locale,240));
        }
        return new Line(key(row,"id"),key(row,"category"),sound,
                row.has("title")?key(row,"title"):"",Map.copyOf(captions));
    }

    public static List<Line> library(JsonObject data,List<Line> base) {
        if(data==null) return base;
        var result=merge(data,"entries",base,Line::id,StudentCatalog::line,LIMIT);
        var sounds=new HashSet<String>();
        for(var line:result) if(!sounds.add(line.sound())) throw new IllegalArgumentException("Repeated sound");
        return result;
    }

    /** Old packs have no stable captions. Balance available pools without changing interaction playback. */
    public static List<Line> legacy(Function<String,List<String>> pools) {
        var found=new LinkedHashMap<String,Line>();
        var sources=ACTIONS.stream().map(pools).toList();
        for(int i=0;i<256 && found.size()<LIMIT;i++) {
            boolean any=false;
            for(int j=0;j<ACTIONS.size() && found.size()<LIMIT;j++) {
                if(i>=sources.get(j).size()) continue;
                any=true;
                String sound=sources.get(j).get(i);
                found.putIfAbsent(sound,new Line(sound,ACTIONS.get(j),sound,"",Map.of()));
            }
            if(!any) break;
        }
        return List.copyOf(found.values());
    }
}
