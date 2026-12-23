package dev.bapp.client;

import dev.bapp.*;
import dev.bapp.HandbookItem.Progress.Reply;
import dev.bapp.core.Bond;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import static dev.bapp.client.HandbookScreen.*;

/** Compact list-and-profile view. Filtering and ordering are evaluated before server pagination. */
final class PartnerPage {
    private static final int ROW_Y=54, ROW_H=23, ROWS=7;
    private final HandbookScreen ui;
    PartnerPage(HandbookScreen ui) { this.ui=ui; }

    private static int sequence;
    private int pending;
    private Companions.Order order=Feedback.SORT.get();
    private boolean carried=Feedback.CARRIED.get(),sent=Feedback.SENT.get();
    private String submitted="";
    void enter() {
        if(order!=Companions.Order.RECENT || carried || sent) request(0);
    }

    private List<Integer> roleHints(String text) {
        String q=text.strip().toLowerCase(Locale.ROOT);
        if(q.isEmpty()) return List.of();
        var matches=new ArrayList<Integer>();
        int index=0;
        for(String id:Bapp.PLUSHIES.keySet()) {
            if(id.contains(q) || ui.name(id).getString().toLowerCase(Locale.ROOT).contains(q)) matches.add(index);
            index++;
        }
        return matches;
    }
    void request(int page) {
        if(page==0) submitted=ui.partnerSearch.getValue();
        pending=++sequence;
        new TabletAction.PartnerQuery(submitted,roleHints(submitted),order.ordinal(),
                carried,sent,page,pending).submit();
    }
    boolean accepts(int request) { return pending!=0 && pending==request; }
    void restore(PartnerPage previous) {
        order=previous.order;
        carried=previous.carried;
        sent=previous.sent;
        submitted=previous.submitted;
    }
    private void milestone(net.minecraft.nbt.CompoundTag r) {
        int[] days=r.getIntArray("anniversaries");
        if(days.length>0) HudNotice.anniversary(r.getString("role"),r.getString("fullSerial"),days[days.length-1]);
    }
    private int visibleStart(int size) {
        int start=ui.partnerListStart;
        if(ui.partnerIndex<start) start=ui.partnerIndex;
        if(ui.partnerIndex>=start+ROWS) start=ui.partnerIndex-ROWS+1;
        start=Math.clamp(start,0,Math.max(0,size-ROWS));
        ui.partnerListStart=start;
        return start;
    }
    private String metric(net.minecraft.nbt.CompoundTag tag,String key) {
        long v=tag.getLong(key);
        return switch(key) {
            case "time" -> String.format(Locale.ROOT,"%d:%02d:%02d",v/3600,v/60%60,v%60);
            case "meters" -> v+" m";
            default -> Long.toString(v);
        };
    }
    private void list(GuiGraphics g,List<net.minecraft.nbt.CompoundTag> rows) {
        g.fill(9,52,158,222,0xffcfe8f7);
        int start=visibleStart(rows.size());
        for(int visible=0;visible<ROWS && start+visible<rows.size();visible++) {
            int index=start+visible,y=ROW_Y+visible*ROW_H;
            var row=rows.get(index);
            String role=row.getString("role");
            Component name=row.contains("name")?literal(row.getString("name")):ui.name(role);
            boolean active=index==ui.partnerIndex;
            g.fill(11,y,156,y+21,active?0xffb1f0ee:ui.hit(11,y,145,21)?0xffd8effe:WHITE);
            if(row.getBoolean("carried")) g.fill(14,y+8,18,y+12,0xff18b7b9);
            ui.label(g,name,21,y+3,73,INK);
            ui.label(g,literal(row.getString("shortId")),94,y+5,31,BLUE);
            ui.label(g,literal("Lv."+Bond.level(row.getInt("bond"))),127,y+5,27,BLUE);
        }
        if(rows.isEmpty()) ui.label(g,tr("none"),14,120,139,BLUE);
        if(rows.size()>ROWS) {
            g.fill(154,ROW_Y,157,ROW_Y+ROWS*ROW_H,0xffd3e7f4);
            int thumb=Math.max(16,ROWS*ROW_H*ROWS/rows.size());
            int travel=ROWS*ROW_H-thumb;
            int top=ROW_Y+travel*start/Math.max(1,rows.size()-ROWS);
            g.fill(154,top,157,top+thumb,0xff4ca6c1);
        }
    }
    private void profile(GuiGraphics g,net.minecraft.nbt.CompoundTag r) {
        var total=r.getCompound("total");
        String role=r.getString("role");
        // Keep the profile panel above the tablet footer. The two destructive
        // actions occupy a dedicated bottom row instead of covering metadata.
        g.fill(164,52,363,230,WHITE);
        Component name=r.contains("name")?literal(r.getString("name")):ui.name(role);
        ui.label(g,name,170,57,137,INK);
        ui.label(g,literal("· "+r.getString("shortId")),286,59,70,BLUE);
        ui.doll(g,role,264,89,52,ui.yaw);
        int bond=r.getInt("bond"),level=Bond.level(bond),next=Bond.next(bond);
        g.fill(337,72,357,87,level==5?0xffffd270:0xffc9efff);
        ui.label(g,literal(""+level),338,75,18,INK);
        ui.label(g,tr("bond").copy().append("  Lv."+level+"   "+bond/Bond.UNIT+" / "+next),168,116,190,INK);
        g.fill(170,130,357,134,0xffd9edff);
        g.fill(170,130,170+187*bond/(Bond.UNIT*next),134,0xff18c5ca);
        String serial=r.getString("fullSerial");
        ui.label(g,literal("#"+r.getString("shortId")),168,140,102,BLUE);
        ui.cardButton(g,291,137,65,tr("copySerial"),ui.hit(291,137,65,17));
        ui.label(g,tr("maker"),168,158,56,BLUE);
        ui.label(g,literal(total.contains("maker")?total.getString("maker"):"—"),225,158,132,INK);
        ui.label(g,tr("date"),168,174,56,BLUE);
        ui.label(g,literal(total.contains("date")?total.getString("date"):"—"),225,174,132,INK);
        ui.label(g,tr("time"),168,190,56,BLUE);
        ui.label(g,literal(metric(r,"time")),225,190,132,INK);
        int[] anniversaries=r.getIntArray("anniversaries");
        if(anniversaries.length>0) {
            int day=anniversaries[anniversaries.length-1];
            g.fill(168,198,359,205,0xffdff6f3);
            ui.label(g,tr("anniversary",day),170,199,186,INK);
        } else {
            ui.label(g,tr("worlds").copy().append("  "+total.getInt("dimensions")),168,199,188,BLUE);
        }
        if(ui.hit(291,137,65,17)) ui.tip=literal(serial);
        ui.cardButton(g,168,209,91,tr("eraseRecord"),false);
        ui.cardButton(g,263,209,96,tr("retire"),false);
    }
    private void history(GuiGraphics g,net.minecraft.nbt.CompoundTag r) {
        var mem=r.getCompound("memories");
        var keys=mem.getAllKeys().stream().sorted(Comparator.comparingLong(mem::getLong)
                .reversed().thenComparing(Comparator.naturalOrder())).toList();
        int pages=Math.max(1,(keys.size()+7)/8);
        ui.memoryPage=Math.floorMod(ui.memoryPage,pages);
        for(int i=0;i<8 && ui.memoryPage*8+i<keys.size();i++) {
            String key=keys.get(ui.memoryPage*8+i);
            int y=57+i*18;
            boolean hover=ui.hit(168,y,191,16);
            g.fill(168,y,359,y+16,hover?0xffb1f5f6:0xffedf6ff);
            ui.label(g,tr("day",mem.getLong(key)),170,y+3,66,BLUE);
            ui.label(g,Component.translatable(Bapp.ID+".memory."+key),238,y+3,117,INK);
            if(hover) ui.tip=Component.translatable(Bapp.ID+".memory."+key+".desc");
        }
        ui.cardButton(g,168,204,26,literal("‹"),false);
        ui.label(g,literal((ui.memoryPage+1)+" / "+pages),201,208,120,INK);
        ui.cardButton(g,329,204,26,literal("›"),false);
    }
    private void gifts(GuiGraphics g,net.minecraft.nbt.CompoundTag r) {
        var letters=r.getCompound("total").getList("gifts",net.minecraft.nbt.Tag.TAG_COMPOUND);
        if(letters.isEmpty()) { ui.label(g,tr("noMail"),168,118,190,BLUE); return; }
        ui.memoryPage=Math.floorMod(ui.memoryPage,letters.size());
        var letter=letters.getCompound(ui.memoryPage);
        g.fill(172,62,354,67,RIBBON[letter.getInt("color")&3]);
        ui.label(g,literal(letter.getString("fromName")+" > "+letter.getString("toName")),173,77,180,INK);
        ui.label(g,tr("day",letter.getLong("day")),173,98,180,BLUE);
        ui.paragraph(g,literal(letter.getString("note")),178,119,166,65);
        ui.cardButton(g,168,204,26,literal("‹"),false);
        ui.label(g,literal((ui.memoryPage+1)+" / "+letters.size()),201,208,120,INK);
        ui.cardButton(g,329,204,26,literal("›"),false);
    }
    void companionPage(GuiGraphics g,float partial) {
        var rows=ui.progress.companions();
        g.fill(0,0,W,H,INK);
        g.fill(0,26,W,230,0xffe5f3fc);
        ui.label(g,tr("partners"),9,9,96,WHITE);
        ui.cardButton(g,110,5,57,tr("letters"),ui.stamps);
        ui.cardButton(g,171,5,90,tr("profile"),!ui.history&&!ui.stamps);
        ui.cardButton(g,266,5,90,tr("history"),ui.history);
        ui.partnerSearch.render(g,ui.mx,ui.my,partial);
        ui.cardButton(g,122,34,30,tr("searchGo"),false);
        ui.cardButton(g,155,34,74,tr("order."+order.name().toLowerCase(Locale.ROOT)),false);
        ui.cardButton(g,232,34,63,tr("carriedOnly"),carried);
        ui.cardButton(g,298,34,65,tr("sentOnly"),sent);
        list(g,rows);
        if(rows.isEmpty()) {
            g.fill(164,52,363,222,WHITE);
            ui.label(g,tr("none"),170,117,187,BLUE);
        } else {
            ui.partnerIndex=Math.clamp(ui.partnerIndex,0,rows.size()-1);
            var row=rows.get(ui.partnerIndex);
            if(ui.stamps) gifts(g,row);
            else if(ui.history) history(g,row);
            else profile(g,row);
        }
        ui.cardButton(g,9,235,104,tr("back"),false);
        if(!rows.isEmpty()) {
            int absolute=ui.progress.cursor().partner()/64*64+ui.partnerIndex+1;
            ui.cardButton(g,168,235,26,literal("‹"),false);
            ui.label(g,literal(absolute+" / "+ui.progress.cursor().partners()),197,239,128,WHITE);
            ui.cardButton(g,335,235,26,literal("›"),false);
        }
    }
    boolean partnerClick(int button) {
        if(button!=0) return true;
        if(ui.deleteMode>0) return deleteClick();
        var rows=ui.progress.companions();
        if(!ui.history && !ui.stamps && !rows.isEmpty() && ui.hit(168,209,91,17)) {
            ui.partnerSearch.setFocused(false);
            ui.deleteSerial=rows.get(ui.partnerIndex).getString("fullSerial");
            ui.deleteMode=1;
            return true;
        }
        if(!ui.history && !ui.stamps && !rows.isEmpty() && ui.hit(263,209,96,17)) {
            ui.partnerSearch.setFocused(false);
            ui.deleteSerial=rows.get(ui.partnerIndex).getString("fullSerial");
            ui.deleteMode=2;
            return true;
        }
        ui.partnerSearch.setFocused(ui.hit(9,34,111,17));
        if(ui.hit(9,235,104,17)) ui.partners=false;
        else if(ui.hit(110,5,57,17)) { ui.stamps=true; ui.history=false; ui.memoryPage=0; }
        else if(ui.hit(171,5,90,17)) { ui.stamps=false; ui.history=false; }
        else if(ui.hit(266,5,90,17)) { ui.stamps=false; ui.history=true; ui.memoryPage=0; }
        else if(ui.hit(122,34,30,17)) request(0);
        else if(ui.hit(155,34,74,17)) {
            order=Companions.Order.values()[(order.ordinal()+1)%Companions.Order.values().length];
            request(0);
        } else if(ui.hit(232,34,63,17)) { carried=!carried; request(0); }
        else if(ui.hit(298,34,65,17)) { sent=!sent; request(0); }
        else if(ui.hit(9,34,111,17)) { ui.partnerSearch.setFocused(true); ui.partnerSearch.mouseClicked(ui.mx,ui.my,button); }
        else if(ui.hit(9,ROW_Y,148,ROWS*ROW_H) && !ui.progress.companions().isEmpty()) {
            int row=ui.partnerListStart+(ui.my-ROW_Y)/ROW_H;
            if(row<ui.progress.companions().size()) {
                ui.partnerIndex=row;
                if(!ui.history && !ui.stamps) milestone(ui.progress.companions().get(row));
            }
        } else if(ui.hit(168,204,26,17) && (ui.history||ui.stamps)) ui.memoryPage--;
        else if(ui.hit(329,204,26,17) && (ui.history||ui.stamps)) ui.memoryPage++;
        else if(ui.hit(168,235,26,17)) ui.changePartner(-1);
        else if(ui.hit(335,235,26,17)) ui.changePartner(1);
        else if(ui.hit(291,137,65,17) && !ui.progress.companions().isEmpty())
            Minecraft.getInstance().keyboardHandler.setClipboard(ui.progress.companions().get(ui.partnerIndex).getString("fullSerial"));
        else if(ui.hit(164,52,199,170) && !ui.history && !ui.stamps) ui.dragging=ui.hit(225,62,80,58);
        return true;
    }

    private boolean deleteClick() {
        if(ui.deleteMode==5) return true;
        if(ui.hit(76,169,96,22)) { ui.deleteMode=0; ui.deleteTicket=""; return true; }
        if(!ui.hit(200,169,96,22)) return true;
        if(ui.deleteMode==1) {
            ui.deleteMode=5;
            new PartnerDelete("erase",ui.deleteSerial,"").submit();
        } else if(ui.deleteMode==2) {
            ui.deleteMode=3;
            new PartnerDelete("prepare",ui.deleteSerial,"").submit();
        } else if(ui.deleteMode==4) {
            ui.deleteMode=5;
            new PartnerDelete("confirm",ui.deleteSerial,ui.deleteTicket).submit();
        }
        return true;
    }

    void deleteDialog(GuiGraphics g) {
        g.fill(0,0,W,H,0xb0081d32);
        g.fill(37,62,335,202,WHITE);
        g.fill(37,62,335,84,ui.deleteMode>=2?0xffb72e50:0xff173958);
        String title=switch(ui.deleteMode) {
            case 1 -> "eraseTitle";
            case 2,3 -> "retireTitle";
            case 4 -> "retireFinalTitle";
            default -> "deleting";
        };
        ui.label(g,tr(title),45,67,280,WHITE);
        if(ui.deleteMode==1) {
            ui.label(g,tr("eraseWarning"),48,96,273,INK);
            ui.paragraph(g,tr("eraseDetails"),48,117,272,42);
        } else if(ui.deleteMode==2 || ui.deleteMode==3) {
            ui.label(g,tr("retireWarning"),48,96,273,0xffb72e50);
            ui.paragraph(g,tr("retireDetails"),48,117,272,42);
        } else if(ui.deleteMode==4) {
            ui.label(g,tr("retireFinalWarning"),48,96,273,0xffb72e50);
            ui.paragraph(g,tr("retireFinalDetails"),48,117,272,42);
        } else ui.label(g,tr("deleting"),48,115,273,BLUE);
        ui.cardButton(g,76,169,96,tr("cancel"),false);
        ui.cardButton(g,200,169,96,tr(ui.deleteMode==4?"confirmRetire":ui.deleteMode==2?"continue":"eraseConfirm"),ui.deleteMode>=2);
    }

    static void deleteReply(PartnerDelete packet) {
        var mc=Minecraft.getInstance();
        if(!(mc.screen instanceof HandbookScreen ui) || !ui.partners
                || !ui.deleteSerial.equals(packet.serial())) return;
        switch(packet.action()) {
            case "ticket" -> {
                if(ui.deleteMode==3) { ui.deleteTicket=packet.ticket(); ui.deleteMode=4; }
            }
            case "erased","retired" -> {
                if(ui.deleteMode!=5) return;
                ui.deleteMode=0; ui.deleteTicket="";
                ui.tip=Component.translatable(Bapp.ID+(packet.action().equals("erased")?
                        ".album.eraseDone":".album.retireDone"));
                ui.partnerPage.request(0);
            }
            default -> {
                if(ui.deleteMode==0) return;
                ui.deleteMode=0; ui.tip=Component.translatable(Bapp.ID+".album.deleteFailed");
            }
        }
    }
}
