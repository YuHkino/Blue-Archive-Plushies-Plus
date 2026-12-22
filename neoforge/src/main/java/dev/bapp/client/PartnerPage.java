package dev.bapp.client;

import dev.bapp.*;
import dev.bapp.HandbookItem.Progress.Reply;
import dev.bapp.HandbookRoster.Filter;
import dev.bapp.core.Bond;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import static dev.bapp.client.HandbookScreen.*;

final class PartnerPage {
    private final HandbookScreen ui;
    PartnerPage(HandbookScreen ui) { this.ui=ui; }

    private String metric(net.minecraft.nbt.CompoundTag tag,String key) {
        long v=tag.getLong(key);
        return switch(key) {
            case "time" -> String.format(Locale.ROOT,"%d:%02d:%02d",v/3600,v/60%60,v%60);
            case "meters" -> v+" m";
            default -> Long.toString(v);
        };
    }
    void companionPage(GuiGraphics g) {
        var list=ui.progress.companions();
        g.fill(0,0,W,H,INK);
        g.fill(0,26,W,230,0xffe5f3fc);
        g.fill(9,34,157,222,WHITE);
        g.fill(164,34,363,222,WHITE);
        ui.label(g,tr("partners"),9,9,99,WHITE);
        ui.cardButton(g,110,5,57,tr("letters"),ui.stamps);
        ui.cardButton(g,171,5,90,tr("profile"),!ui.history && !ui.stamps);
        ui.cardButton(g,266,5,90,tr("history"),ui.history);
        ui.cardButton(g,9,235,104,tr("back"),false);
        ui.label(g,tr("guide"),119,239,245,0xffa9e7ff);
        if(list.isEmpty()) {
            g.fill(9,34,363,222,WHITE);
            ui.label(g,tr("none"),20,118,332,INK);
            return;
        }
        var r=list.get(ui.partnerIndex);
        var total=r.getCompound("total");
        String role=r.getString("role");
        if(ui.dolls.containsKey(role)) {
            ui.label(g,r.contains("name") ? literal(r.getString("name")) : ui.name(role),14,43,138,INK);
            ui.doll(g,role,83,101,85,ui.yaw);
        }
        ui.label(g,literal("#"+r.getString("serial")),15,149,136,BLUE);
        int u=r.getInt("bond"),max=Bond.next(u);
        ui.label(g,tr("bond").copy().append("  Lv."+Bond.level(u)+"   "+u/Bond.UNIT+" / "+max),14,165,138,INK);
        g.fill(18,179,148,183,0xffd9edff);
        g.fill(18,179,18+130*u/(Bond.UNIT*max),183,0xff18c5ca);
        ui.cardButton(g,16,195,26,literal("<"),false);
        ui.cardButton(g,124,195,26,literal(">"),false);
        ui.label(g,literal((ui.progress.cursor().partner()/64*64+ui.partnerIndex+1)+" / "+ui.progress.cursor().partners()),43,199,80,INK);
        int rank=Bond.level(u);
        g.fill(16,56,48,70,rank==5?0xffffd270:0xffc9efff);
        ui.label(g,literal(rank==5?"★ 5":"Lv."+rank),17,59,30,INK);
        if(ui.hit(16,56,32,14) || ui.hit(14,163,138,21)) ui.tip=tr("rank"+rank);
        if(ui.stamps) {
            var letters=total.getList("gifts",net.minecraft.nbt.Tag.TAG_COMPOUND);
            if(letters.isEmpty()) { ui.label(g,tr("noMail"),169,111,188,BLUE); return; }
            ui.memoryPage=Math.floorMod(ui.memoryPage,letters.size());
            var letter=letters.getCompound(ui.memoryPage);
            g.fill(172,46,354,51,RIBBON[letter.getInt("color")&3]);
            ui.label(g,literal(letter.getString("fromName")+" > "+letter.getString("toName")),173,63,180,INK);
            ui.label(g,tr("day",letter.getLong("day")),173,81,180,BLUE);
            ui.paragraph(g,literal(letter.getString("note")),178,103,166,75);
            ui.cardButton(g,172,195,26,literal("<"),false);
            ui.cardButton(g,329,195,26,literal(">"),false);
            ui.label(g,literal((ui.memoryPage+1)+" / "+letters.size()),202,199,123,INK);
            return;
        }
        if(ui.history) {
            var mem=r.getCompound("memories");
            var keys=mem.getAllKeys().stream().sorted(Comparator.comparingLong(mem::getLong)
                    .reversed().thenComparing(Comparator.naturalOrder())).toList();
            int pages=Math.max(1,(keys.size()+7)/8);
            ui.memoryPage=Math.floorMod(ui.memoryPage,pages);
            for(int i=0;i<8 && ui.memoryPage*8+i<keys.size();i++) {
                String key=keys.get(ui.memoryPage*8+i);
                int y=40+i*19;
                boolean hover=ui.hit(168,y,191,17);
                g.fill(168,y,359,y+17,hover ? 0xffb1f5f6 : 0xffedf6ff);
                ui.label(g,tr("day",mem.getLong(key)),170,y+4,66,BLUE);
                ui.label(g,Component.translatable(Bapp.ID+".memory."+key),238,y+4,117,INK);
                if(hover) ui.tip=Component.translatable(Bapp.ID+".memory."+key+".desc");
            }
            ui.cardButton(g,172,195,26,literal("<"),false);
            ui.cardButton(g,329,195,26,literal(">"),false);
            ui.label(g,literal((ui.memoryPage+1)+" / "+pages),202,199,123,INK);
            return;
        }
        int y=42;
        for(String k:List.of("maker","date","worlds")) {
            ui.label(g,tr(k),168,y,67,BLUE);
            ui.label(g,literal(k.equals("worlds") ? ""+total.getInt("dimensions") :
                    total.contains(k) ? total.getString(k) : "—"),237,y,119,INK);
            y+=17;
        }
        g.fill(168,95,359,112,0xffdaf5fa);
        ui.label(g,tr("mine"),230,99,63,BLUE);
        ui.label(g,tr("total"),294,99,63,BLUE);
        y=119;
        for(String k:List.of("time","meters","hug","music","rescue")) {
            ui.label(g,tr(k.equals("music")?"sessions":k),168,y,60,BLUE);
            ui.label(g,literal(metric(r,k)),230,y,63,INK);
            ui.label(g,literal(metric(total,k)),294,y,63,INK);
            y+=20;
        }
    }
    boolean partnerClick() {
        if(ui.hit(9,235,104,17)) ui.partners=false;
        else if(ui.hit(110,5,57,17)) { ui.stamps=true; ui.history=false; ui.memoryPage=0; }
        else if(ui.hit(171,5,90,17)) { ui.stamps=false; ui.history=false; }
        else if(ui.hit(266,5,90,17)) { ui.stamps=false; ui.history=true; ui.memoryPage=0; }
        else if(ui.hit(16,195,26,17)) ui.changePartner(-1);
        else if(ui.hit(124,195,26,17)) ui.changePartner(1);
        else if((ui.history || ui.stamps) && ui.hit(172,195,26,17)) ui.memoryPage--;
        else if((ui.history || ui.stamps) && ui.hit(329,195,26,17)) ui.memoryPage++;
        else ui.dragging=ui.hit(14,55,138,93);
        return true;
    }
}
