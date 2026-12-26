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

final class MailPage {
    private final HandbookScreen ui;
    MailPage(HandbookScreen ui) { this.ui=ui; }

    void deskPage(GuiGraphics g,float partial) {
        var rows=ui.progress.desk();
        g.fill(0,0,W,H,INK);
        g.fill(0,26,W,230,0xffe2f3fc);
        ui.label(g,literal("S C H A L E   /   03"),8,9,98,WHITE);
        ui.cardButton(g,111,5,100,tr("office"),!ui.composing);
        ui.cardButton(g,216,5,98,tr("compose"),ui.composing);
        ui.cardButton(g,319,5,45,tr("refresh"),false);
        ui.cardButton(g,9,235,98,tr("back"),false);
        boolean recent=net.minecraft.Util.getMillis()-ui.opened<5000;
        if(recent && (ui.progress.reply()==Reply.FAILED || ui.progress.reply()==Reply.DONE)) {
            boolean failed=ui.progress.reply()==Reply.FAILED;
            ui.label(g,tr(failed?"failed":"done"),113,239,251,failed?0xffffb497:0xff75f4db);
        } else ui.label(g,tr(ui.composing?"wrapHint":"deskHint"),113,239,251,WHITE);
        g.fill(8,34,137,222,WHITE);
        g.fill(143,34,364,222,WHITE);
        if(ui.composing) {
            var plush=Minecraft.getInstance().player.getOffhandItem();
            if(plush.getItem() instanceof PlushItem) {
                String id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(plush.getItem()).getPath();
                ui.doll(g,id,72,105,88,0);
                ui.label(g,plush.getHoverName(),12,161,121,INK);
            } else {
                ui.paragraph(g,tr("prepare"),18,79,109,80);
            }
            g.fill(16,190,129,196,RIBBON[ui.color]);
            ui.label(g,tr("recipient"),152,45,202,BLUE);
            ui.target.render(g,ui.mx,ui.my,partial);
            ui.label(g,tr("message"),152,85,202,BLUE);
            ui.note.render(g,ui.mx,ui.my,partial);
            for(int i=0;i<4;i++) {
                int x=156+50*i;
                g.fill(x,131,x+44,148,i==ui.color ? INK : 0xffe3f2fb);
                g.fill(x+2,133,x+42,146,RIBBON[i]);
            }
            ui.label(g,tr("boxCost"),151,158,205,INK);
            if(DollKind.standard(plush))
                ui.label(g,Component.translatable(Bapp.ID+".sew.registerFirst"),151,192,205,BLUE);
            else ui.cardButton(g,161,188,184,ui.confirm ? tr("confirm",ui.target.getValue()) : tr("send"),true);
            return;
        }
        if(rows.isEmpty()) {
            g.fill(8,34,364,222,WHITE);
            ui.label(g,tr("noMail"),22,118,328,BLUE);
            return;
        }
        var r=rows.get(ui.rowIndex);
        var state=r.getString("state");
        String role=r.getString("role");
        if(Bapp.PLUSHIES.containsKey(role)) {
            ui.doll(g,role,72,99,83,0);
            ui.label(g,ui.name(role),13,150,119,INK);
        }
        ui.cardButton(g,14,192,25,literal("<"),false);
        ui.cardButton(g,105,192,25,literal(">"),false);
        ui.label(g,literal((ui.progress.cursor().mail()/128*128+ui.rowIndex+1)+" / "+ui.progress.cursor().messages()),40,196,64,INK);
        g.fill(151,41,356,62,r.contains("color")?RIBBON[r.getInt("color")&3]:0xff9eeefe);
        ui.label(g,tr("status."+state),154,47,199,INK);
        if(r.contains("day")) ui.label(g,tr("day",r.getLong("day")),151,72,205,BLUE);
        if(r.contains("fromName")) {
            ui.label(g,literal(r.getString("fromName")+"  >  "+r.getString("toName")),152,92,203,INK);
            ui.paragraph(g,literal(r.getString("note")),155,111,196,65);
        } else {
            ui.label(g,literal(r.getString("world")),151,93,205,INK);
            ui.label(g,literal(r.getString("pos")),151,109,205,INK);
            ui.label(g,literal(r.getString("id")),151,133,205,BLUE);
            ui.cardButton(g,157,154,193,tr("copyId"),false);
        }
        if(state.equals("death")) ui.label(g,tr("deathHint"),148,192,211,BLUE);
        if(state.equals("unknown") || state.equals("transit") || state.equals("conflict"))
            ui.label(g,tr("recoveryWarning"),148,192,211,0xffae3155);
        if(r.contains("ticket")) {
            boolean inbox=state.equals("inbox");
            String label=state.equals("gift")?"withdraw":"claim";
            ui.cardButton(g,157,190,inbox?93:193,tr(label),true);
            if(inbox) ui.cardButton(g,255,190,95,tr("decline"),false);
        }
    }
    private static int sequence;
    private TabletAction pending;

    private void submit(String action,String ticket,String target,String note,int color) {
        if(++sequence==0) ++sequence;
        pending=new TabletAction(action,ticket,target,note,color,sequence);
        pending.submit();
    }

    boolean accepts(HandbookItem.Progress data) {
        if(pending==null || pending.request()!=data.cursor().request()) return false;
        var sent=pending;
        pending=null;
        if(data.reply()==Reply.BUSY) {
            var player=Minecraft.getInstance().player;
            if(player!=null) player.displayClientMessage(tr("failed"),true);
            return false;
        }
        if(!sent.expects(data.reply(),data.cursor().request())) return false;
        if(sent.action().equals("send")) return ui.composing && sent.target().equals(ui.target.getValue().strip())
            && sent.message().equals(ui.note.getValue()) && sent.color()==ui.color;
        if(sent.action().equals("refresh")) return true;
        if(ui.composing) return false;
        if(sent.action().equals("mail")) return true;
        var rows=ui.progress.desk();
        return ui.rowIndex<rows.size() && sent.ticket().equals(rows.get(ui.rowIndex).getString("ticket"));
    }

    void cancel() { pending=null; }
    void enter() { submit("mail","","","",0); }
    void deskTurn(int step) {
        var cursor=ui.progress.cursor();
        if(ui.composing || ui.progress.desk().isEmpty() || cursor.messages()==0) return;
        int next=Math.floorMod(cursor.mail()/128*128+ui.rowIndex+step,cursor.messages());
        if(next/128==cursor.mail()/128) { pending=null; ui.rowIndex=next%128; }
        else submit("mail","","","",next);
    }
    boolean deskClick(int button) {
        ui.target.setFocused(false);
        ui.note.setFocused(false);
        boolean ready=ui.confirm;
        ui.confirm=false;
        if(ui.hit(9,235,98,17)) { cancel(); ui.desk=false; ui.composing=false; }
        else if(ui.hit(111,5,100,17)) {
            ui.composing=false;
            enter();
        }
        else if(ui.hit(216,5,98,17)) { pending=null; ui.composing=true; }
        else if(ui.hit(319,5,45,17)) submit("refresh","","","",0);
        else if(ui.composing) {
            for(var field:List.of(ui.target,ui.note)) if(field.isMouseOver(ui.mx,ui.my)) {
                field.setFocused(true);
                field.mouseClicked(ui.mx,ui.my,button);
                return true;
            }
            for(int i=0;i<4;i++) if(ui.hit(156+50*i,131,44,17)) ui.color=i;
            if(button==0 && ui.hit(161,188,184,17) && ui.progress.offhand().length()==36 && !ui.target.getValue().isBlank()) {
                if(!ready) ui.confirm=true;
                else submit("send",ui.progress.offhand(),ui.target.getValue().strip(),ui.note.getValue(),ui.color);
            }
        } else if(!ui.progress.desk().isEmpty() && button==0) {
            var r=ui.progress.desk().get(ui.rowIndex);
            if(ui.hit(14,192,25,17)) deskTurn(-1);
            else if(ui.hit(105,192,25,17)) deskTurn(1);
            else if(!r.contains("fromName") && ui.hit(157,154,193,17)) Minecraft.getInstance().keyboardHandler.setClipboard(r.getString("id"));
            else if(r.contains("ticket")) {
                boolean incoming=r.getString("state").equals("inbox");
                if(ui.hit(157,190,incoming?93:193,17)) {
                    String ticket=r.getString("ticket");
                    submit("claim",ticket,"","",0);
                }
                else if(incoming && ui.hit(255,190,95,17)) submit("decline",r.getString("ticket"),"","",0);
            }
        }
        return true;
    }
}
