package dev.bapp;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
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
