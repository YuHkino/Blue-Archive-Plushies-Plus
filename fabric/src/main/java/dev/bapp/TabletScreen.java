package dev.bapp;

import java.util.*;
import dev.bapp.client.Feedback;
import dev.bapp.core.VoiceSchedule;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import static dev.bapp.TabletNetwork.*;

final class TabletScreen extends Screen {
    static final int W=372,H=256,INK=0xff173958,BLUE=0xff156292,WHITE=0xffffffff;
    static final String[] NAV={"roster","partners","compose","office","goals","preferences"};
    static final int[] COLORS={0xff24a7ec,0xffff87aa,0xfffaac4a,0xff21bfbc,0xff867de7,0xff5280aa};
    private record Hit(int x,int y,int w,int h,Runnable action) {
        boolean has(double a,double b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }
    private final List<Hit> buttons=new ArrayList<>();
    private View view;
    private int app=-1,mx,my;
    private int management;
    private UUID managing;
    private boolean adopting,confirm,starred;
    private boolean listening,missing;
    private int voiceIndex,group,revision=-1;
    private String voiceRole="";
    private List<StudentCatalog.Line> voices=List.of(),filtered=List.of();
    private List<String> groups=List.of();

    private void clearVoice() {
        Feedback.stopPreview();
        voiceRole="";
        group=voiceIndex=0;
        missing=false;
        groups=List.of();
        voices=filtered=List.of();
    }
    @Override public void removed() {
        clearVoice();
        super.removed();
    }
    private void moveVoice(int delta) {
        if(filtered.isEmpty()) return;
        Feedback.stopPreview();
        missing=false;
        voiceIndex=Math.floorMod(voiceIndex+delta,filtered.size());
        scroll=0;
    }
    private Component category(String key) {
        return StudentCatalog.ACTIONS.contains(key)?tr("file."+key):Component.translatable(key);
    }
    private void listen(GuiGraphics g,String role,boolean collected) {
        if(!role.equals(voiceRole) || revision!=Feedback.revision()) {
            clearVoice();
            voiceRole=role;
            revision=Feedback.revision();
            voices=filtered=Feedback.library(role,collected);
            groups=voices.stream().map(StudentCatalog.Line::category).distinct().toList();
        }
        if(filtered.isEmpty()) {
            g.drawWordWrap(font,tr(collected?"file.silent":"file.locked"),151,89,195,INK);
            return;
        }
        button(g,150,65,205,group==0?tr("file.all"):category(groups.get(group-1)),()->{
            group=(group+1)%(groups.size()+1);
            filtered=group==0?voices:voices.stream().filter(l->l.category().equals(groups.get(group-1))).toList();
            voiceIndex=0;
            moveVoice(0);
        });
        var line=filtered.get(voiceIndex);
        var name=line.title().isEmpty()?category(line.category()):Component.translatable(line.title());
        text(g,Component.literal((voiceIndex+1)+"/"+filtered.size()+" · ").append(name),150,91,204,BLUE);
        var caption=line.captions().get(minecraft.getLanguageManager().getSelected());
        details(g,font.split(caption==null?tr("file.untranslated"):Component.literal(caption),200),109,7);
        button(g,149,197,60,tr("file.before"),()->moveVoice(-1));
        String key=Feedback.volume<=0?"muted":missing?"unavailable":Feedback.previewing()?"stop":"play";
        button(g,213,197,77,tr("file."+key),()->{
            if(Feedback.previewing()) Feedback.stopPreview();
            else missing=!Feedback.audition(line);
        });
        button(g,294,197,62,tr("file.after"),()->moveVoice(1));
    }
    private final TabletPreferences preferences=FabricClient.PREFERENCES;

    private void savePreferences() {
        if(!preferences.save()) {
            status=PartnerCommands.text("fabric.save_error");
            statusUntil=net.minecraft.Util.getMillis()+4000;
        }
    }

    private boolean visual;
    private void option(GuiGraphics g,int y,String key,Component value,Runnable change) {
        button(g,21,y,330,PartnerCommands.text("configuration."+key).append(" · ").append(value),()->{
            change.run();
            savePreferences();
        });
    }
    private Component on(boolean value) { return Component.translatable(value?"options.on":"options.off"); }
    private void settings(GuiGraphics g) {
        button(g,145,6,102,PartnerCommands.text(visual?"fabric.general":"fabric.visual"),()->visual=!visual);
        if(visual) {
            option(g,37,"musicDance",on(preferences.dance),()->preferences.dance=!preferences.dance);
            option(g,61,"musicRotation",on(preferences.spin),()->preferences.spin=!preferences.spin);
            option(g,85,"sideSqueeze",on(preferences.side),()->preferences.side=!preferences.side);
            option(g,109,"plushRenderDistance",Component.literal(""+preferences.range),
                    ()->preferences.range=preferences.range>=128?16:Math.min(128,preferences.range+16));
            option(g,133,"fullDanceDistance",Component.literal(""+preferences.full),
                    ()->preferences.full=preferences.full>=128?8:Math.min(128,preferences.full+8));
            option(g,157,"bondNotices",on(preferences.bond),()->preferences.bond=!preferences.bond);
            option(g,181,"anniversaryNotices",on(preferences.anniversary),()->preferences.anniversary=!preferences.anniversary);
            option(g,205,"noticeDuration",Component.literal(preferences.duration+"%"),
                    ()->preferences.duration=preferences.duration>=300?50:Math.min(300,preferences.duration+25));
            return;
        }
        text(g,PartnerCommands.text("fabric.display"),22,40,310,INK);
        for(int i=0;i<TabletPreferences.MODES.size();i++) {
            String mode=TabletPreferences.MODES.get(i);
            if(mode.equals(preferences.display)) g.fill(18+112*i,54,130+112*i,77,0xff36dace);
            button(g,21+112*i,57,106,PartnerCommands.text("configuration.serialDisplay."+mode),()->{
                preferences.display=mode;
                savePreferences();
            });
        }
        button(g,21,90,330,PartnerCommands.text("configuration.voiceVolume").append(" · "+Math.round(100*Feedback.volume)+"%"),()->{
            int v=Math.round(Feedback.volume*100);
            Feedback.volume=(v>=100?0:(v/10+1)*10)/100f;
            Feedback.stop();
            savePreferences();
        });
        button(g,21,119,330,PartnerCommands.text("fabric.captions").append(" · ").append(
                Component.translatable(Feedback.captions?"options.on":"options.off")),()->{
            Feedback.captions=!Feedback.captions;
            savePreferences();
        });
        button(g,21,148,330,PartnerCommands.text("configuration.voiceEvents").append(" · ").append(
                Component.translatable(Feedback.events?"options.on":"options.off")),()->{
            Feedback.events=!Feedback.events;
            savePreferences();
        });
        button(g,21,177,330,PartnerCommands.text("configuration.voiceRate").append(" · ").append(
                PartnerCommands.text("configuration.voiceRate."+Feedback.rate.name().toLowerCase(Locale.ROOT))),()->{
            var rates=VoiceSchedule.Rate.values();
            Feedback.rate=rates[(Feedback.rate.ordinal()+1)%rates.length];
            savePreferences();
        });
    }
    private void serial(List<net.minecraft.util.FormattedCharSequence> lines,UUID id) {
        if(!preferences.display.equals("hidden"))
            lines.addAll(font.split(tr("shortId",preferences.display.equals("full")?id.toString():CompanionIdentity.shortId(id)),202));
    }
    private int color=3;
    private net.minecraft.client.gui.components.EditBox recipient,note;
    private Component status;
    private long statusUntil;

    private void compose(GuiGraphics g,float delta) {
        if(!data.hasUUID("partner")) {
            g.drawWordWrap(font,tr("prepare"),26,74,312,INK);
            return;
        }
        text(g,role(data.getString("role")),22,40,320,INK);
        text(g,tr("recipient"),22,57,321,INK);
        text(g,tr("message"),22,95,321,INK);
        if(!confirm) {
            recipient.render(g,mx,my,delta);
            note.render(g,mx,my,delta);
        } else {
            text(g,tr("confirm",recipient.getValue()),22,72,320,BLUE);
            g.drawWordWrap(font,Component.literal(note.getValue()),22,108,320,BLUE);
        }
        for(int i=0;i<16;i++) {
            int index=i,x=22+i*20;
            if(i==color) g.fill(x-2,140,x+18,160,INK);
            g.fill(x,142,x+16,158,0xff000000|net.minecraft.world.item.DyeColor.byId(i).getTextureDiffuseColor());
            if(!confirm) buttons.add(new Hit(x,142,16,16,()->color=index));
        }
        g.drawWordWrap(font,tr("boxCost"),22,168,318,INK);
        if(confirm) button(g,22,202,91,tr("cancel"),()->confirm=false);
        button(g,confirm?193:22,202,confirm?151:164,confirm?tr("send"):tr("confirm",recipient.getValue()),()->{
            if(!confirm) {
                if(recipient.getValue().isBlank()) return;
                recipient.setFocused(false);
                note.setFocused(false);
                confirm=true;
            } else {
                confirm=false;
                send(Op.SEND,data.getUUID("partner"),0,recipient.getValue(),note.getValue(),color);
            }
        });
    }

    private void mailbox(GuiGraphics g) {
        var rows=data.getList("rows",10);
        boolean history=data.getBoolean("history");
        if(history) button(g,145,6,102,PartnerCommands.text(sentOnly?"fabric.sent":"fabric.all"),()->{
            sentOnly=!sentOnly;
            page(Op.HISTORY,0);
        });
        var names=new ArrayList<Component>();
        for(int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            names.add(history?Component.literal(row.getString("sender")+" → "+row.getString("recipient")):
                    Component.literal(row.getBoolean("incoming")?"↓ ":"↑ ").append(role(row.getString("role"))));
        }
        list(g,names,41,10);
        pager(g,history?Op.HISTORY:Op.MAIL);
        button(g,170,233,186,tr(history?"office":"letters"),()->page(history?Op.MAIL:Op.HISTORY,0));
        if(selected>=rows.size()) return;
        var row=rows.getCompound(selected);
        var id=row.getUUID("id");
        boolean incoming=row.getBoolean("incoming"),gift=row.getBoolean("gift"),pending=row.getBoolean("pending");
        var lines=new ArrayList<net.minecraft.util.FormattedCharSequence>();
        serial(lines,id);
        if(!history) lines.addAll(font.split(tr("status."+(pending?"transit":!gift?"safe":incoming?"inbox":"gift")),202));
        if(!row.getString("sender").isEmpty()) {
            lines.addAll(font.split(Component.literal(row.getString("sender")+" → "+row.getString("recipient")),202));
            lines.addAll(font.split(Component.translatable("color.minecraft."+row.getString("color")),202));
            lines.addAll(font.split(Component.literal(row.getString("note")),202));
        }
        details(g,lines,44,13);
        if(!history) {
            if(incoming) button(g,148,200,95,tr("claim"),()->act(Op.CLAIM,id));
            if(gift && !pending) button(g,249,200,110,tr(incoming?"decline":"withdraw"),
                    ()->act(incoming?Op.RETURN:Op.RECALL,id));
        }
    }
    private void act(Op op,UUID id) {
        resetList();
        send(op,id,0,"","",0);
    }

    private List<net.minecraft.client.gui.components.EditBox> fields() {
        if(app==0 || app==1) return List.of(search);
        if(app==2 && !confirm && data.hasUUID("partner")) return List.of(recipient,note);
        return List.of();
    }

    private void pager(GuiGraphics g,Op op) {
        int page=data.getInt("page");
        if(page>0) button(g,9,233,25,Component.literal("‹"),()->page(op,page-1));
        if(data.getBoolean("more")) button(g,74,233,25,Component.literal("›"),()->page(op,page+1));
        text(g,Component.literal(""+(page+1)),45,237,27,WHITE);
        button(g,105,233,52,tr("refresh"),()->page(op,page));
    }
    private void page(Op op,int page) {
        resetList();
        send(op,NONE,page,"","",0);
    }
    private Component role(String id) {
        var item=Bapp.PLUSHIES.get(id);
        return item==null?tr("unknownPartner"):item.getDescription();
    }
    private int order=preferences.order;
    private boolean carried=preferences.carried,gifted=preferences.sent;
    private String submitted="";
    private boolean sentOnly;
    private void filter() {
        adopting=false;
        submitted=search.getValue().trim();
        search.setFocused(false);
        preferences.order=order;
        preferences.carried=carried;
        preferences.sent=gifted;
        savePreferences();
        page(Op.PARTNERS,0);
    }
    private void partners(GuiGraphics g,float delta) {
        var label=switch(order) {
            case 1->tr("order.recent"); case 2->tr("order.bond"); case 3->tr("order.time");
            case 4->tr("order.met"); default->PartnerCommands.text("fabric.all");
        };
        button(g,145,6,102,label,()->{order=(order+1)%5;filter();});
        search.render(g,mx,my,delta);
        button(g,137,39,46,tr("searchGo"),this::filter);
        button(g,187,39,83,Component.literal(carried?"✓ ":"").append(tr("carriedOnly")),()->{carried=!carried;filter();});
        button(g,274,39,85,Component.literal(gifted?"✓ ":"").append(tr("sentOnly")),()->{gifted=!gifted;filter();});
        var rows=data.getList("rows",10);
        var names=new ArrayList<Component>();
        for(int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            var id=row.getUUID("id");
            names.add(Component.literal(data.hasUUID("partner") && data.getUUID("partner").equals(id)?"◆ ":"")
                    .append(row.getString("name").isBlank()?role(row.getString("role")):Component.literal(row.getString("name"))).append(preferences.display.equals("hidden")?"":" "+CompanionIdentity.shortId(id)));
        }
        list(g,names,64,9);
        pager(g,Op.PARTNERS);
        if(data.contains("adopt")) button(g,166,233,194,tr(adopting?"adoptConfirm":"adoptButton"),()->{
            if(!adopting) adopting=true;
            else {
                adopting=false;
                send(Op.ADOPT,NONE,0,data.getString("adopt"),"",0);
                resetList();
            }
        });
        if(adopting) {
            text(g,role(data.getString("adopt")),151,65,200,INK);
            g.drawWordWrap(font,tr("adoptDetails"),151,82,198,INK);
            button(g,151,169,95,tr("cancel"),()->adopting=false);
            return;
        }
        if(selected>=rows.size()) return;
        var row=rows.getCompound(selected);
        var id=row.getUUID("id");
        if(management!=0 && id.equals(managing)) {
            String key=management==1?"erase":management==2?"retire":"retireFinal";
            text(g,tr(key+"Title"),149,64,206,BLUE);
            g.drawWordWrap(font,tr(key+"Warning").copy().append(" ").append(tr(key+"Details")),149,84,201,INK);
            button(g,149,198,87,tr("cancel"),()->management=0);
            button(g,239,198,117,tr(management==1?"eraseConfirm":"retire"),()->{
                if(management==2) { management++; return; }
                send(management==1?Op.ERASE:Op.RETIRE,id,data.getInt("page"),"","",0);
                resetList();
            });
            return;
        }
        if(!data.contains("adopt") && !row.getBoolean("away")) {
            button(g,162,233,94,tr("eraseRecord"),()->{ managing=id; management=1; });
            button(g,259,233,97,tr("retire"),()->{ managing=id; management=2; });
        }
        int units=row.getInt("bond");
        var lines=new ArrayList<net.minecraft.util.FormattedCharSequence>();
        if(!row.getString("name").isBlank()) lines.addAll(font.split(Component.literal(row.getString("name")),202));
        lines.addAll(font.split(role(row.getString("role")),202));
        serial(lines,id);
        lines.addAll(font.split(tr("bond").copy().append("  "+units/dev.bapp.core.Bond.UNIT+" · ")
                .append(tr("rank"+dev.bapp.core.Bond.level(units))),202));
        lines.addAll(font.split(tr("time").copy().append("  "+row.getLong("time")+" s · "+(long)row.getDouble("meters")+" m"),202));
        if(row.getBoolean("history")) {
            if(!row.getString("maker").isEmpty()) lines.addAll(font.split(tr("maker").copy()
                    .append(" "+row.getString("maker")+" · "+row.getString("made")),202));
            lines.addAll(font.split(tr("total").copy().append(" "+row.getLong("totalTime")+" s · "+(long)row.getDouble("totalMeters")+" m"),202));
            lines.addAll(font.split(tr("hug").copy().append(" "+row.getLong("hug")+" · ").append(tr("sessions"))
                    .append(" "+row.getLong("music")+" · ").append(tr("rescue")).append(" "+row.getLong("rescue")),202));
            lines.addAll(font.split(PartnerCommands.text("fabric.gifts",row.getLong("gifts")),202));
            for(String key:List.of("wither","end_city")) if(row.getLong("legacy_"+key)>0)
                lines.addAll(font.split(tr("total").copy().append(" · ").append(tr("day",row.getLong("legacy_"+key)))
                        .append(" · ").append(PartnerCommands.text("fabric."+key)),202));
            for(String key:List.of("wither","end_city")) if(row.getLong(key)>0)
                lines.addAll(font.split(tr("day",row.getLong(key)).copy().append(" · ").append(PartnerCommands.text("fabric."+key)),202));
        }
        var events=row.getCompound("memories");
        var keys=new ArrayList<>(events.getAllKeys());
        keys.sort(Comparator.comparingLong(events::getLong).thenComparing(k->k));
        for(var key:keys) lines.addAll(font.split(tr("day",events.getLong(key)).copy().append(" · ")
                .append(PartnerCommands.text("memory."+key)),202));
        details(g,lines,64,12);
        button(g,148,200,101,tr("copySerial"),()->minecraft.keyboardHandler.setClipboard(id.toString()));
        if(row.getBoolean("away")) text(g,tr("sentOnly"),254,205,104,BLUE);
        else button(g,254,200,104,tr("locate"),()->send(Op.LOCATE,id,data.getInt("page"),"","",0));
    }
    private float scale,left,top;
    private long waiting;
    private CompoundTag data;
    private final TabletRoster roster=new TabletRoster();
    private int offset,selected,scroll,lastScroll,lastOffset;
    private net.minecraft.client.gui.components.EditBox search;

    @Override protected void init() {
        if(search==null) {
            recipient=field(22,69,320,16,tr("recipient"));
            note=field(22,107,320,80,tr("message"));
            search=field(12,40,119,64,tr("search"));
            search.setResponder(s->{ if(app==0) resetList(); });
        }
    }
    private net.minecraft.client.gui.components.EditBox field(int x,int y,int w,int max,Component hint) {
        var box=new net.minecraft.client.gui.components.EditBox(font,x,y,w,16,hint);
        box.setMaxLength(max);
        box.setHint(hint);
        return box;
    }
    private void resetList() { management=0; clearVoice(); offset=selected=scroll=lastOffset=lastScroll=0; }
    private void list(GuiGraphics g,List<Component> labels,int y,int rows) {
        lastOffset=Math.max(0,labels.size()-rows);
        offset=Math.min(lastOffset,offset);
        for(int i=offset;i<Math.min(offset+rows,labels.size());i++) {
            int at=y+18*(i-offset),index=i;
            var h=new Hit(10,at,124,17,()->{ management=0; clearVoice(); selected=index; scroll=0; });
            buttons.add(h);
            g.fill(10,at,134,at+17,i==selected?BLUE:h.has(mx,my)?0xffa3efff:WHITE);
            text(g,labels.get(i),14,at+4,116,i==selected?WHITE:INK);
        }
        if(labels.isEmpty()) text(g,tr("empty"),12,y+5,120,INK);
        if(lastOffset>0) g.fill(135,y+offset*(rows*18-14)/lastOffset,137,y+offset*(rows*18-14)/lastOffset+14,BLUE);
    }

    private void details(GuiGraphics g,List<net.minecraft.util.FormattedCharSequence> lines,int y,int rows) {
        lastScroll=Math.max(0,lines.size()-rows);
        scroll=Math.min(lastScroll,scroll);
        for(int i=scroll;i<Math.min(scroll+rows,lines.size());i++)
            g.drawString(font,lines.get(i),149,y+11*(i-scroll),INK,false);
        if(lastScroll>0) {
            int at=y+scroll*(rows*11-15)/lastScroll;
            g.fill(358,y,360,y+rows*11,0xffc4e8f2);
            g.fill(358,at,360,at+15,BLUE);
        }
    }

    private void directory(GuiGraphics g,float delta) {
        search.render(g,mx,my,delta);
        var owned=data.getCompound("owned");
        var learned=data.getCompound("learned");
        String query=search.getValue().toLowerCase(Locale.ROOT).trim();
        var ids=new ArrayList<String>();
        var labels=new ArrayList<Component>();
        for(var id:RoleLifecycle.designs()) {
            if(starred && !preferences.favorites.contains(id)) continue;
            var name=Bapp.PLUSHIES.get(id).getDescription();
            if(!(id+" "+name.getString()).toLowerCase(Locale.ROOT).contains(query)) continue;
            ids.add(id);
            labels.add(Component.literal(owned.contains(id)?"◆ ":"◇ ").append(name));
        }
        list(g,labels,60,9);
        button(g,10,233,135,starred?tr("all"):PartnerCommands.text("fabric.filter"),()->{
            starred=!starred;
            resetList();
        });
        if(selected>=ids.size()) return;
        String id=ids.get(selected);
        button(g,154,233,205,tr(preferences.favorites.contains(id)?"unstar":"star"),()->{
            if(!preferences.favorites.add(id)) preferences.favorites.remove(id);
            savePreferences();
            if(starred) resetList();
        });
        g.fill(142,39,363,221,WHITE);
        g.renderItem(new ItemStack(Bapp.PLUSHIES.get(id)),149,44);
        text(g,Bapp.PLUSHIES.get(id).getDescription(),170,49,187,INK);
        button(g,145,6,102,tr(listening?"profile":"file.voice"),()->{
            clearVoice();
            listening=!listening;
            scroll=lastScroll=0;
        });
        if(listening) listen(g,id,owned.contains(id));
        else details(g,roster.lines(id,owned.contains(id),learned.contains(id)),65,14);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        int step=dy<0?1:-1;
        if((x-left)/scale<140) offset=Math.clamp(offset+step,0,lastOffset);
        else scroll=Math.clamp(scroll+step*2,0,lastScroll);
        return true;
    }
    @Override public boolean charTyped(char c,int mods) {
        for(var box:fields()) if(box.isFocused()) return box.charTyped(c,mods);
        return super.charTyped(c,mods);
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(View.TYPE,(packet,context)->{
            var game=context.client();
            if(packet.open()) game.setScreen(new TabletScreen(packet));
            else if(game.screen instanceof TabletScreen screen && screen.waiting!=0) screen.update(packet);
        });
    }
    TabletScreen(View packet) {
        super(Bapp.TABLET.getDescription());
        update(packet);
    }
    private void update(View packet) {
        view=packet;
        data=packet.data();
        waiting=0;
        buttons.clear();
        status=data.contains("result")?tr(data.getString("result")):null;
        if(data.contains("location") && minecraft!=null && minecraft.player!=null)
            status=Component.Serializer.fromJson(data.getString("location"),minecraft.player.registryAccess());
        statusUntil=net.minecraft.Util.getMillis()+4000;
        if(app==2 && "done".equals(data.getString("result"))) {
            recipient.setValue("");
            note.setValue("");
        }
    }

    private void send(Op op,UUID id,int page,String name,String message,int color) {
        if(waiting!=0) return;
        waiting=net.minecraft.Util.getMillis();
        var roles=new BitSet();
        if(app==1) {
            color=order|(carried?8:0)|(gifted?16:0);
            message=submitted;
            if(!submitted.isEmpty()) {
                String text=submitted.toLowerCase(Locale.ROOT);
                var designs=RoleLifecycle.designs();
                for(int i=0;i<designs.size();i++)
                    if(role(designs.get(i)).getString().toLowerCase(Locale.ROOT).contains(text)) roles.set(i);
            }
        }
        if(op==Op.HISTORY) color=sentOnly?1:0;
        if(op==Op.LOCATE) LocationHint.select(id);
        ClientPlayNetworking.send(new Request(view.token(),op,id,page,name,message,color,roles));
    }
    private void ask(Op op) { send(op,NONE,0,"","",0); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() {
        var p=minecraft.player;
        if(p==null || !p.isAlive() || !p.isHolding(Bapp.TABLET)
                || waiting!=0 && net.minecraft.Util.getMillis()-waiting>10000) onClose();
    }

    static Component tr(String key,Object... args) { return PartnerCommands.text("album."+key,args); }
    private void launch(int index) {
        buttons.clear();
        if(index==4 && minecraft.getConnection()!=null) {
            minecraft.setScreen(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(
                    minecraft.getConnection().getAdvancements(),this));
            return;
        }
        submitted="";
        app=index;
        listening=false;
        resetList();
        search.setFocused(false);
        search.setValue("");
        adopting=confirm=false;
        note.setFocused(false);
        recipient.setFocused(false);
        if(index==3) ask(Op.MAIL);
        if(index==1) ask(Op.PARTNERS);
        if(index<0) ask(Op.HOME);
    }
    private void text(GuiGraphics g,Component c,int x,int y,int w,int color) {
        var line=font.substrByWidth(c,w);
        g.drawString(font,net.minecraft.locale.Language.getInstance().getVisualOrder(line),x,y,color,false);
    }
    private void button(GuiGraphics g,int x,int y,int w,Component label,Runnable action) {
        var h=new Hit(x,y,w,17,action);
        buttons.add(h);
        g.fill(x,y,x+w,y+17,h.has(mx,my)?0xff22aadd:BLUE);
        text(g,label,x+Math.max(3,(w-font.width(label))/2),y+4,w-5,WHITE);
    }

    private void home(GuiGraphics g) {
        g.fill(9,41,141,215,INK);
        text(g,Component.literal("S C H A L E"),22,55,108,0xff81e7ff);
        var preview=minecraft.player.getOffhandItem();
        if(!(preview.getItem() instanceof PlushItem)) {
            var ids=RoleLifecycle.designs();
            preview=new ItemStack(ids.isEmpty()?Bapp.TABLET:Bapp.PLUSHIES.get(ids.get(0)));
        }
        g.pose().pushPose();
        g.pose().translate(26,77,0);
        g.pose().scale(6,6,1);
        g.renderItem(preview,0,0);
        g.pose().popPose();
        text(g,preview.getHoverName(),19,188,114,WHITE);
        for(int i=0;i<NAV.length;i++) {
            int x=155+70*(i%3),y=41+91*(i/3),index=i;
            var h=new Hit(x,y,64,82,()->launch(index));
            buttons.add(h);
            g.fill(x,y+3,x+64,y+85,0xffa9cdda);
            g.fill(x,y,x+64,y+82,h.has(mx,my)?0xffb4f1ff:WHITE);
            g.fill(x,y,x+64,y+4,COLORS[i]);
            g.blit(Bapp.id("textures/gui/apps/"+NAV[i]+".png"),x+10,y+9,44,44,0f,0f,120,120,120,120);
            var lines=font.split(tr(NAV[i]),60);
            for(int j=0;j<Math.min(2,lines.size());j++)
                g.drawString(font,lines.get(j),x+32-font.width(lines.get(j))/2,y+57+j*10,INK,false);
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        scale=Math.min(1f,Math.min((width-8f)/W,(height-8f)/H));
        left=(width-W*scale)/2;
        top=(height-H*scale)/2;
        mx=(int)((x-left)/scale);
        my=(int)((y-top)/scale);
        buttons.clear();
        g.fill(0,0,width,height,0x94091529);
        g.pose().pushPose();
        g.pose().translate(left,top,0);
        g.pose().scale(scale,scale,1);
        g.fill(-3,-3,W+3,H+3,0xff85e9fd);
        g.fill(0,0,W,H,0xffe2f4fb);
        g.fill(0,0,W,30,INK);
        g.fill(0,227,W,H,INK);
        text(g,app<0?title:tr(NAV[app]),12,11,app==1?128:220,WHITE);
        button(g,338,6,24,Component.literal("×"),this::onClose);
        if(app>=0) button(g,253,6,80,PartnerCommands.text("fabric.home"),()->launch(-1));
        if(waiting!=0) text(g,Component.literal("…"),178,120,32,BLUE);
        else if(app<0) home(g);
        else if(app==0) directory(g,delta);
        else if(app==1) partners(g,delta);
        else if(app==2) compose(g,delta);
        else if(app==3) mailbox(g);
        else if(app==5) settings(g);
        if(app<0) {
            text(g,tr("count",data.getCompound("owned").size(),RoleLifecycle.designs().size()),10,237,166,WHITE);
            text(g,tr("patterns",data.getCompound("learned").size(),RoleLifecycle.designs().size()),187,237,175,0xff94edff);
        }
        if(status!=null && net.minecraft.Util.getMillis()<statusUntil) {
            g.fill(4,228,368,255,INK);
            g.drawWordWrap(font,status,11,233,350,WHITE);
            buttons.removeIf(h->h.y>=228);
        }
        g.pose().popPose();
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if(button!=0 || scale<=0) return false;
        if(waiting!=0) return true;
        for(var box:fields()) box.setFocused(box.isMouseOver((x-left)/scale,(y-top)/scale));
        for(var box:fields()) if(box.isFocused()) return box.mouseClicked((x-left)/scale,(y-top)/scale,button);
        for(var h:buttons) if(h.has((x-left)/scale,(y-top)/scale)) {
            h.action.run();
            buttons.clear();
            return true;
        }
        return false;
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(app==1 && waiting==0 && search.isFocused() && (key==257 || key==335)) {
            filter();
            return true;
        }
        if(key==256 && app>=0 && waiting==0) {
            if(management!=0) { management=0; buttons.clear(); }
            else if(confirm || adopting) { confirm=adopting=false; buttons.clear(); }
            else launch(-1);
            return true;
        }
        if(key==258 && app==2 && !fields().isEmpty()) {
            boolean focusNote=recipient.isFocused();
            note.setFocused(focusNote);
            recipient.setFocused(!focusNote);
            return true;
        }
        for(var box:fields()) if(box.isFocused()) return box.keyPressed(key,scan,modifiers);
        return super.keyPressed(key,scan,modifiers);
    }
}
