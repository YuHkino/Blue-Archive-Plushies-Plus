package dev.bapp;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import dev.bapp.client.Feedback;
import dev.bapp.core.VoiceSchedule;
import net.fabricmc.loader.api.FabricLoader;

final class TabletPreferences {
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("bapp-tablet.properties");
    static final List<String> MODES=List.of("hidden","short","full");
    final Set<String> favorites=new TreeSet<>();
    String display="short";

    TabletPreferences() {
        if(!Files.isRegularFile(FILE)) return;
        try(var reader=Files.newBufferedReader(FILE)) {
            var props=new Properties();
            props.load(reader);
            Feedback.events=Boolean.parseBoolean(props.getProperty("events","true"));
            Feedback.captions=Boolean.parseBoolean(props.getProperty("captions","true"));
            String rate=props.getProperty("rate","NORMAL");
            for(var value:VoiceSchedule.Rate.values()) if(value.name().equals(rate)) Feedback.rate=value;
            String level=props.getProperty("volume","85");
            if(level.matches("[0-9]{1,3}")) Feedback.volume=Math.min(100,Integer.parseInt(level))/100f;
            String mode=props.getProperty("display","short");
            if(MODES.contains(mode)) display=mode;
            for(String role:props.getProperty("favorites","").split(","))
                if(!role.isBlank()) favorites.add(role);
        } catch(IOException | IllegalArgumentException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Unable to load tablet preferences",e);
        }
    }

    boolean save() {
        var props=new Properties();
        props.setProperty("display",display);
        props.setProperty("volume",Integer.toString(Math.round(100*Feedback.volume)));
        props.setProperty("rate",Feedback.rate.name());
        props.setProperty("captions",Boolean.toString(Feedback.captions));
        props.setProperty("events",Boolean.toString(Feedback.events));
        props.setProperty("favorites",String.join(",",favorites));
        try(var writer=Files.newBufferedWriter(FILE)) {
            props.store(writer,"BAPP Fabric");
            return true;
        } catch(IOException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Unable to save tablet preferences",e);
            return false;
        }
    }
}
