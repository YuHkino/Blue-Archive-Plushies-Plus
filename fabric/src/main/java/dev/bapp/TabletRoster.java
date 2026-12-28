package dev.bapp;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import static dev.bapp.TabletScreen.tr;

final class TabletRoster {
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
        var cached=dev.bapp.client.Feedback.profile(role);
        for(var group:List.of(cached.fields(),cached.sections())) for(var field:group) {
            lines.addAll(font.split(Component.translatable(field.label()).withStyle(net.minecraft.ChatFormatting.DARK_AQUA),202));
            lines.addAll(font.split(Component.translatable(field.value()),202));
            lines.add(FormattedCharSequence.EMPTY);
        }
        return lines;
    }
}
