package dev.bapp;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import static dev.bapp.TabletScreen.tr;

final class TabletRoster {
    private String current="";
    private StudentCatalog.Profile cached;

    private StudentCatalog.Profile read(String id,StudentCatalog.Profile parent) {
        var file=Bapp.id("profiles/"+id+".json");
        var resource=Minecraft.getInstance().getResourceManager().getResource(file);
        if(resource.isEmpty()) return parent;
        try(var in=resource.get().open()) {
            return StudentCatalog.profile(StudentCatalog.read(in),parent);
        } catch(Exception e) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot read {}",file,e);
            return parent;
        }
    }

    List<FormattedCharSequence> lines(String role,boolean owned,boolean known) {
        var font=Minecraft.getInstance().font;
        var lines=new ArrayList<FormattedCharSequence>();
        lines.addAll(font.split(tr(known?"learned":"locked"),202));
        if(!known) lines.addAll(font.split(Patterns.special(role)?Patterns.hint(role):tr("learn"),202));
        lines.add(FormattedCharSequence.EMPTY);
        if(!owned) {
            lines.addAll(font.split(tr("record"),202));
            return lines;
        }
        if(!role.equals(current)) {
            current=role;
            String base=Patterns.student(role);
            cached=read(base,StudentCatalog.Profile.EMPTY);
            if(!role.equals(base)) cached=read(role,cached);
        }
        for(var group:List.of(cached.fields(),cached.sections())) for(var field:group) {
            lines.addAll(font.split(Component.translatable(field.label()).withStyle(net.minecraft.ChatFormatting.DARK_AQUA),202));
            lines.addAll(font.split(Component.translatable(field.value()),202));
            lines.add(FormattedCharSequence.EMPTY);
        }
        return lines;
    }
}
