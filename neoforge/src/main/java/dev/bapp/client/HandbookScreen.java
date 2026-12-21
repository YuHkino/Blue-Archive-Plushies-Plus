package dev.bapp.client;

import com.mojang.math.Axis;
import dev.bapp.*;
import dev.bapp.HandbookItem.Progress.Reply;
import dev.bapp.core.Bond;
import dev.bapp.HandbookRoster.Filter;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import org.lwjgl.glfw.GLFW;

final class HandbookScreen extends Screen {
    private static final int W=372,H=256, INK=0xff173958, BLUE=0xff156292, WHITE=0xffffffff;
    private static final ResourceLocation PANEL=ResourceLocation.fromNamespaceAndPath(Bapp.ID,"textures/gui/handbook.png");
    private final HandbookRoster roster;
    private final HandbookItem.Progress progress;
    private final Map<String,ItemStack> dolls=new HashMap<>();
    private final ItemStack station=new ItemStack(Bapp.MACHINE.get()), pattern=new ItemStack(Bapp.PATTERN.get());
    private final ItemStack wool=new ItemStack(Items.WHITE_WOOL), thread=new ItemStack(Items.STRING);
    private float scale, yaw;
    private int left,top,mx,my;
    private boolean dragging, help;
    private Component tip;
    private net.minecraft.client.gui.components.EditBox search;
    private final Set<String> favorites=new LinkedHashSet<>(Feedback.FAVORITES.get());

    private boolean home=true;
    private long opened;
    private final ItemStack[] apps={new ItemStack(Items.WRITABLE_BOOK),new ItemStack(Items.HEART_OF_THE_SEA),
            new ItemStack(Bapp.GIFT.get()),new ItemStack(Items.ENDER_CHEST),
            new ItemStack(Items.NETHER_STAR),new ItemStack(Items.COMPARATOR)};
    private static final String[] NAV={"roster","partners","compose","office","goals","preferences"};
    private static final int[] ACCENT={0xff24a7ec,0xffff87aa,0xfffaac4a,0xff21bfbc,0xff867de7,0xff5280aa};
    private void homePage(GuiGraphics g) {
        g.fillGradient(0,0,W,H,0xff194575,0xff3d95bc);
        for(int y=30;y<228;y++) {
            int x=166-(y-30)/3;
            g.fill(x,y,W,y+1,0xffdaf3fc);
            g.fill(x-6,y,x-3,y+1,0xff4bd4e5);
        }
        g.fill(0,0,W,30,INK);
        g.fill(0,228,W,H,INK);
        label(g,literal("S C H A L E"),9,11,76,WHITE);
        label(g,title,95,11,180,0xff9df7ff);
        cardButton(g,340,6,23,literal("×"),false);
        String role=progress.companions().isEmpty() ? "hoshino" : progress.companions().getFirst().getString("role");
        if(!dolls.containsKey(role)) role="hoshino";
        label(g,tr("day",minecraft.level.getDayTime()/24000+1),12,48,107,0xffb0fcff);
        g.fill(16,61,115,62,0xff69cdeb);
        float elapsed=(net.minecraft.Util.getMillis()-opened)/1000f;
        doll(g,role,66,115,83,0);
        label(g,name(role),9,171,109,WHITE);
        int count=progress.collected().size();
        label(g,tr("count",count,roster.total()),12,193,101,0xffc4fbff);
        g.fill(16,208,111,211,0xff32678e);
        g.fill(16,208,16+95*count/Math.max(1,roster.total()),211,0xff6df7ea);
        for(int i=0;i<apps.length;i++) {
            int x=162+66*(i%3),y=47+87*(i/3);
            boolean hot=hit(x,y,61,76);
            int offset=(int)(Math.max(0,1-elapsed*6)*5);
            y+=offset;
            g.fill(x,y+3,x+61,y+78,0xff9fcddd);
            g.fill(x,y,x+61,y+76,hot?0xfff2fdff:WHITE);
            g.fill(x,y,x+61,y+4,ACCENT[i]);
            g.fill(x+5,y+8,x+56,y+53,hot?0xffc6f3fa:0xffeaf6fc);
            g.pose().pushPose();
            g.pose().translate(x+30,y+30,0);
            g.pose().scale(1.75f,1.75f,1);
            g.renderItem(apps[i],-8,-8);
            g.pose().popPose();
            label(g,tr(NAV[i]),x+2,y+59,57,INK);
            if(i==3 && !progress.desk().isEmpty()) {
                g.fill(x+42,y+5,x+60,y+19,0xfff56484);
                label(g,literal(""+progress.desk().size()),x+43,y+8,16,WHITE);
            }
        }
        label(g,tr("patterns",progress.learned().size(),roster.total()),8,238,165,WHITE);
        label(g,tr("partners").copy().append("  "+progress.companions().size()),182,238,180,0xff94edff);
    }
    private void goHome() {
        home=true;
        partners=desk=composing=history=stamps=confirm=false;
        search.setFocused(false);
        target.setFocused(false);
        note.setFocused(false);
        opened=net.minecraft.Util.getMillis();
        reset();
    }
    private boolean launch(int button) {
        if(button!=0) return true;
        if(hit(340,6,23,17)) { onClose(); return true; }
        for(int i=0;i<apps.length;i++) if(hit(162+66*(i%3),47+87*(i/3),61,76)) {
            if(i==4) {
                if(minecraft.getConnection()!=null)
                    minecraft.setScreen(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(
                        minecraft.getConnection().getAdvancements(),this));
            } else if(i==5) {
                var mod=net.neoforged.fml.ModList.get().getModContainerById(Bapp.ID).orElseThrow();
                minecraft.setScreen(new net.neoforged.neoforge.client.gui.ConfigurationScreen(mod,this));
            } else {
                home=false;
                partners=i==1;
                desk=i>=2;
                composing=i==2;
            }
            return true;
        }
        return true;
    }
    private boolean desk, composing, stamps, confirm;
    private int rowIndex, color;
    private net.minecraft.client.gui.components.EditBox target, note;
    private static final int[] RIBBON={0xff22b7ef,0xffff83ad,0xff52daba,0xffb495ff};

    static void open(HandbookItem.Progress data) {
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(data.reply()==Reply.OPEN) {
            mc.setScreen(new HandbookScreen(data));
            return;
        }
        // A delayed reply must not reopen the tablet or replace another mod's screen.
        if(!(mc.screen instanceof HandbookScreen old) || !old.desk) return;
        var screen=new HandbookScreen(data);
        screen.home=false;
        screen.desk=true;
        screen.rowIndex=Math.min(old.rowIndex,Math.max(0,data.desk().size()-1));
        mc.setScreen(screen);
        if(data.reply()!=Reply.DONE) {
            screen.composing=old.composing;
            screen.target.setValue(old.target.getValue());
            screen.note.setValue(old.note.getValue());
            screen.color=old.color;
        }
    }
    private void bezel(GuiGraphics g) {
        g.fill(-7,-7,W+7,H+7,0xff829fb9);
        g.fill(-6,-6,W+6,H+6,0xff101f35);
        g.fill(144,H+2,228,H+3,0xffa8cedf);
        g.fill(185,-4,188,-2,0xff467b9d);
        g.fill(W+6,45,W+8,70,0xff47d8f9);
    }
    private void deskPage(GuiGraphics g,float partial) {
        var rows=progress.desk();
        g.fill(0,0,W,H,INK);
        g.fill(0,26,W,230,0xffe2f3fc);
        label(g,literal("S C H A L E   /   03"),8,9,98,WHITE);
        cardButton(g,111,5,100,tr("office"),!composing);
        cardButton(g,216,5,98,tr("compose"),composing);
        cardButton(g,319,5,45,tr("refresh"),false);
        cardButton(g,9,235,98,tr("back"),false);
        boolean recent=net.minecraft.Util.getMillis()-opened<5000;
        if(recent && (progress.reply()==Reply.FAILED || progress.reply()==Reply.DONE)) {
            boolean failed=progress.reply()==Reply.FAILED;
            label(g,tr(failed?"failed":"done"),113,239,251,failed?0xffffb497:0xff75f4db);
        } else label(g,tr(composing?"wrapHint":"deskHint"),113,239,251,WHITE);
        g.fill(8,34,137,222,WHITE);
        g.fill(143,34,364,222,WHITE);
        if(composing) {
            var plush=minecraft.player.getOffhandItem();
            if(plush.getItem() instanceof PlushItem) {
                String id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(plush.getItem()).getPath();
                doll(g,id,72,105,88,0);
                label(g,plush.getHoverName(),12,161,121,INK);
            } else {
                paragraph(g,tr("prepare"),18,79,109,80);
            }
            g.fill(16,190,129,196,RIBBON[color]);
            label(g,tr("recipient"),152,45,202,BLUE);
            target.render(g,mx,my,partial);
            label(g,tr("message"),152,85,202,BLUE);
            note.render(g,mx,my,partial);
            for(int i=0;i<4;i++) {
                int x=156+50*i;
                g.fill(x,131,x+44,148,i==color ? INK : 0xffe3f2fb);
                g.fill(x+2,133,x+42,146,RIBBON[i]);
            }
            label(g,tr("boxCost"),151,158,205,INK);
            cardButton(g,161,188,184,confirm ? tr("confirm",target.getValue()) : tr("send"),true);
            return;
        }
        if(rows.isEmpty()) {
            g.fill(8,34,364,222,WHITE);
            label(g,tr("noMail"),22,118,328,BLUE);
            return;
        }
        var r=rows.get(rowIndex);
        var state=r.getString("state");
        String role=r.getString("role");
        if(dolls.containsKey(role)) {
            doll(g,role,72,99,83,0);
            label(g,name(role),13,150,119,INK);
        }
        cardButton(g,14,192,25,literal("<"),false);
        cardButton(g,105,192,25,literal(">"),false);
        label(g,literal((rowIndex+1)+" / "+rows.size()),40,196,64,INK);
        g.fill(151,41,356,62,r.contains("color")?RIBBON[r.getInt("color")&3]:0xff9eeefe);
        label(g,tr("status."+state),154,47,199,INK);
        label(g,tr("day",r.getLong("day")),151,72,205,BLUE);
        if(r.contains("fromName")) {
            label(g,literal(r.getString("fromName")+"  >  "+r.getString("toName")),152,92,203,INK);
            paragraph(g,literal(r.getString("note")),155,111,196,65);
        } else {
            label(g,literal(r.getString("world")),151,93,205,INK);
            label(g,literal(r.getString("pos")),151,109,205,INK);
            label(g,literal(r.getString("id")),151,133,205,BLUE);
            cardButton(g,157,154,193,tr("copyId"),false);
        }
        if(r.contains("ticket")) {
            boolean inbox=state.equals("inbox");
            cardButton(g,157,190,inbox?93:193,tr(state.equals("gift")?"withdraw":"claim"),true);
            if(inbox) cardButton(g,255,190,95,tr("decline"),false);
        }
    }
    private void deskTurn(int step) {
        if(!composing && !progress.desk().isEmpty()) rowIndex=Math.floorMod(rowIndex+step,progress.desk().size());
    }
    private boolean deskClick(int button) {
        target.setFocused(false);
        note.setFocused(false);
        boolean ready=confirm;
        confirm=false;
        if(hit(9,235,98,17)) { desk=false; composing=false; }
        else if(hit(111,5,100,17)) composing=false;
        else if(hit(216,5,98,17)) composing=true;
        else if(hit(319,5,45,17)) new TabletAction("refresh","","","",0).submit();
        else if(composing) {
            for(var field:List.of(target,note)) if(field.isMouseOver(mx,my)) {
                field.setFocused(true);
                field.mouseClicked(mx,my,button);
                return true;
            }
            for(int i=0;i<4;i++) if(hit(156+50*i,131,44,17)) color=i;
            if(button==0 && hit(161,188,184,17) && !progress.offhand().isEmpty() && !target.getValue().isBlank()) {
                if(!ready) confirm=true;
                else new TabletAction("send",progress.offhand(),target.getValue().strip(),note.getValue(),color).submit();
            }
        } else if(!progress.desk().isEmpty() && button==0) {
            var r=progress.desk().get(rowIndex);
            if(hit(14,192,25,17)) deskTurn(-1);
            else if(hit(105,192,25,17)) deskTurn(1);
            else if(!r.contains("fromName") && hit(157,154,193,17)) minecraft.keyboardHandler.setClipboard(r.getString("id"));
            else if(r.contains("ticket")) {
                boolean incoming=r.getString("state").equals("inbox");
                if(hit(157,190,incoming?93:193,17)) new TabletAction("claim",r.getString("ticket"),"","",0).submit();
                else if(incoming && hit(255,190,95,17)) new TabletAction("decline",r.getString("ticket"),"","",0).submit();
            }
        }
        return true;
    }

    private boolean partners,history;
    private int partnerIndex,memoryPage;
    private void changePartner(int step) {
        if(!progress.companions().isEmpty())
            partnerIndex=Math.floorMod(partnerIndex+step,progress.companions().size());
        memoryPage=0;
        yaw=0;
    }
    private void cardButton(GuiGraphics g,int x,int y,int w,Component text,boolean active) {
        g.fill(x,y,x+w,y+17,active ? 0xff63e5eb : hit(x,y,w,17) ? BLUE : 0xff305477);
        label(g,text,x+3,y+4,w-6,active ? INK : WHITE);
    }
    private String metric(net.minecraft.nbt.CompoundTag tag,String key) {
        long v=tag.getLong(key);
        return switch(key) {
            case "time" -> String.format(Locale.ROOT,"%d:%02d:%02d",v/3600,v/60%60,v%60);
            case "meters" -> v+" m";
            default -> Long.toString(v);
        };
    }
    private void companionPage(GuiGraphics g) {
        var list=progress.companions();
        g.fill(0,0,W,H,INK);
        g.fill(0,26,W,230,0xffe5f3fc);
        g.fill(9,34,157,222,WHITE);
        g.fill(164,34,363,222,WHITE);
        label(g,tr("partners"),9,9,99,WHITE);
        cardButton(g,110,5,57,tr("letters"),stamps);
        cardButton(g,171,5,90,tr("profile"),!history && !stamps);
        cardButton(g,266,5,90,tr("history"),history);
        cardButton(g,9,235,104,tr("back"),false);
        label(g,tr("guide"),119,239,245,0xffa9e7ff);
        if(list.isEmpty()) {
            g.fill(9,34,363,222,WHITE);
            label(g,tr("none"),20,118,332,INK);
            return;
        }
        var r=list.get(partnerIndex);
        var total=r.getCompound("total");
        String role=r.getString("role");
        if(dolls.containsKey(role)) {
            label(g,r.contains("name") ? literal(r.getString("name")) : name(role),14,43,138,INK);
            doll(g,role,83,101,85,yaw);
        }
        label(g,literal("#"+r.getString("serial")),15,149,136,BLUE);
        int u=r.getInt("bond"),max=Bond.next(u);
        label(g,tr("bond").copy().append("  Lv."+Bond.level(u)+"   "+u/Bond.UNIT+" / "+max),14,165,138,INK);
        g.fill(18,179,148,183,0xffd9edff);
        g.fill(18,179,18+130*u/(Bond.UNIT*max),183,0xff18c5ca);
        cardButton(g,16,195,26,literal("<"),false);
        cardButton(g,124,195,26,literal(">"),false);
        label(g,literal((partnerIndex+1)+" / "+list.size()),43,199,80,INK);
        int rank=Bond.level(u);
        g.fill(16,56,48,70,rank==5?0xffffd270:0xffc9efff);
        label(g,literal(rank==5?"★ 5":"Lv."+rank),17,59,30,INK);
        if(hit(16,56,32,14) || hit(14,163,138,21)) tip=tr("rank"+rank);
        if(stamps) {
            var letters=total.getList("gifts",net.minecraft.nbt.Tag.TAG_COMPOUND);
            if(letters.isEmpty()) { label(g,tr("noMail"),169,111,188,BLUE); return; }
            memoryPage=Math.floorMod(memoryPage,letters.size());
            var letter=letters.getCompound(memoryPage);
            g.fill(172,46,354,51,RIBBON[letter.getInt("color")&3]);
            label(g,literal(letter.getString("fromName")+" > "+letter.getString("toName")),173,63,180,INK);
            label(g,tr("day",letter.getLong("day")),173,81,180,BLUE);
            paragraph(g,literal(letter.getString("note")),178,103,166,75);
            cardButton(g,172,195,26,literal("<"),false);
            cardButton(g,329,195,26,literal(">"),false);
            label(g,literal((memoryPage+1)+" / "+letters.size()),202,199,123,INK);
            return;
        }
        if(history) {
            var mem=r.getCompound("memories");
            var keys=mem.getAllKeys().stream().sorted(Comparator.comparingLong(mem::getLong)
                    .reversed().thenComparing(Comparator.naturalOrder())).toList();
            int pages=Math.max(1,(keys.size()+7)/8);
            memoryPage=Math.floorMod(memoryPage,pages);
            for(int i=0;i<8 && memoryPage*8+i<keys.size();i++) {
                String key=keys.get(memoryPage*8+i);
                int y=40+i*19;
                boolean hover=hit(168,y,191,17);
                g.fill(168,y,359,y+17,hover ? 0xffb1f5f6 : 0xffedf6ff);
                label(g,tr("day",mem.getLong(key)),170,y+4,66,BLUE);
                label(g,Component.translatable(Bapp.ID+".memory."+key),238,y+4,117,INK);
                if(hover) tip=Component.translatable(Bapp.ID+".memory."+key+".desc");
            }
            cardButton(g,172,195,26,literal("<"),false);
            cardButton(g,329,195,26,literal(">"),false);
            label(g,literal((memoryPage+1)+" / "+pages),202,199,123,INK);
            return;
        }
        int y=42;
        for(String k:List.of("maker","date","worlds")) {
            label(g,tr(k),168,y,67,BLUE);
            label(g,literal(k.equals("worlds") ? ""+total.getInt("dimensions") :
                    total.contains(k) ? total.getString(k) : "—"),237,y,119,INK);
            y+=17;
        }
        g.fill(168,95,359,112,0xffdaf5fa);
        label(g,tr("mine"),230,99,63,BLUE);
        label(g,tr("total"),294,99,63,BLUE);
        y=119;
        for(String k:List.of("time","meters","hug","music","rescue")) {
            label(g,tr(k.equals("music")?"sessions":k),168,y,60,BLUE);
            label(g,literal(metric(r,k)),230,y,63,INK);
            label(g,literal(metric(total,k)),294,y,63,INK);
            y+=20;
        }
    }
    private boolean partnerClick() {
        if(hit(9,235,104,17)) partners=false;
        else if(hit(110,5,57,17)) { stamps=true; history=false; memoryPage=0; }
        else if(hit(171,5,90,17)) { stamps=false; history=false; }
        else if(hit(266,5,90,17)) { stamps=false; history=true; memoryPage=0; }
        else if(hit(16,195,26,17)) changePartner(-1);
        else if(hit(124,195,26,17)) changePartner(1);
        else if((history || stamps) && hit(172,195,26,17)) memoryPage--;
        else if((history || stamps) && hit(329,195,26,17)) memoryPage++;
        else dragging=hit(14,55,138,93);
        return true;
    }

    private void refine(HandbookRoster.School school) {
        String q=search.getValue().strip().toLowerCase(Locale.ROOT);
        roster.refine(school,id -> q.isEmpty() || id.contains(q)
                || name(id).getString().toLowerCase(Locale.ROOT).contains(q),favorites);
        reset();
    }

    private void toolbar(GuiGraphics g,float partial) {
        g.fill(0,230,W,H,INK);
        search.render(g,mx,my,partial);
        g.fill(168,235,266,251,hit(168,235,98,16) ? BLUE : 0xff31547b);
        label(g,tr(roster.school().name().toLowerCase(Locale.ROOT)),170,239,94,WHITE);
        String id=roster.selected();
        if (id!=null) {
            g.fill(271,235,364,251,hit(271,235,93,16) ? 0xffffefac : 0xffffd55b);
            label(g,tr(favorites.contains(id) ? "unstar" : "star"),273,239,89,INK);
        }
    }

    HandbookScreen(HandbookItem.Progress data) {
        super(Bapp.HANDBOOK.get().getDescription());
        progress=data;
        roster=new HandbookRoster(data);
        Bapp.PLUSHIES.forEach((id,item) -> dolls.put(id,new ItemStack(item.get())));
    }

    @Override protected void init() {
        opened=net.minecraft.Util.getMillis();
        scale=Math.min(1.5f,Math.min(width/(W+20f),height/(H+20f)));
        if (scale>1 && scale<1.5f) scale=1;
        left=Math.round((width-W*scale)/2);
        top=Math.round((height-H*scale)/2);
        String old=search==null ? "" : search.getValue();
        search=new net.minecraft.client.gui.components.EditBox(font,9,235,153,16,tr("search"));
        target=new net.minecraft.client.gui.components.EditBox(font,156,59,194,17,target,tr("recipient"));
        String draft=note==null ? "" : note.getValue();
        note=new net.minecraft.client.gui.components.EditBox(font,156,99,194,17,tr("message"));
        target.setMaxLength(16);
        note.setMaxLength(80);
        note.setValue(draft);
        confirm=false;
        search.setHint(tr("search"));
        search.setMaxLength(48);
        search.setValue(old);
        search.setResponder(query -> refine(roster.school()));
        refine(roster.school());
    }

    @Override public boolean isPauseScreen() { return false; }
    private static Component tr(String key,Object... args) {
        return Component.translatable(Bapp.ID+".album."+key,args);
    }
    private static Component literal(String value) { return Component.literal(value); }
    private Component name(String id) {
        String full=dolls.get(id).getHoverName().getString();
        String suffix=tr("suffix").getString();
        return literal(!suffix.isBlank() && full.endsWith(suffix) ? full.substring(0,full.length()-suffix.length()).strip() : full);
    }
    private void mouse(double x,double y) {
        mx=(int)Math.floor((x-left)/scale);
        my=(int)Math.floor((y-top)/scale);
    }
    private boolean hit(int x,int y,int w,int h) { return mx>=x && my>=y && mx<x+w && my<y+h; }

    private void label(GuiGraphics g,Component text,int x,int y,int w,int color) {
        float size=Math.max(1,font.width(text));
        float fit=Math.min(1,w/size);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+(w-size*fit)*.5f,y+(1-fit)*4,0);
        pose.scale(fit,fit,1);
        g.drawString(font,text,0,0,color,false);
        pose.popPose();
    }

    private void paragraph(GuiGraphics g,Component text,int x,int y,int w,int h) {
        float fit=1;
        var lines=font.split(text,w);
        while (lines.size()*10*fit>h && fit>.45f) {
            fit-=.05f;
            lines=font.split(text,(int)(w/fit));
        }
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.pose().scale(fit,fit,1);
        for (int i=0;i<lines.size();i++) g.drawString(font,lines.get(i),0,i*10,INK,false);
        g.pose().popPose();
    }

    private void doll(GuiGraphics g,String id,int cx,int cy,float size,float angle) {
        var pose=g.pose();
        pose.pushPose();
        // GuiGraphics draws at z=150. Rotate around the model center, not the screen origin.
        pose.translate(cx,cy,150);
        if (angle!=0) pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.scale(size/16,size/16,size/16);
        pose.translate(0,0,-150);
        g.renderItem(dolls.get(id),-8,-8);
        pose.popPose();
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        mouse(x,y);
        tip=null;
        g.fill(0,0,width,height,0xa0102136);
        g.pose().pushPose();
        g.pose().translate(left,top,0);
        g.pose().scale(scale,scale,1);
        g.fill(-2,-2,W+2,H+3,0x660a2440);
        bezel(g);
        if(home || partners || desk) {
            if(home) homePage(g);
            else if(desk) deskPage(g,partial);
            else companionPage(g);
            g.pose().popPose();
            if(tip!=null) g.renderTooltip(font,font.split(tip,Math.min(200,width/2)),x,y);
            return;
        }
        g.blit(PANEL,0,0,0f,0f,W,230,W,230);
        toolbar(g,partial);
        label(g,title,29,9,72,WHITE);
        g.fill(106,5,122,21,help || hit(106,5,16,16) ? 0xff118ec5 : 0xff183c62);
        label(g,literal("?"),106,9,16,WHITE);
        if (hit(106,5,16,16)) tip=tr("help");
        int count=progress.collected().size(),total=roster.total();
        cardButton(g,126,5,69,tr("partners"),true);
        cardButton(g,198,5,81,tr("office").copy().append(" "+progress.desk().size()),false);
        label(g,literal(count+" / "+total),282,5,55,WHITE);

        g.fill(282,18,338,21,0xff405775);
        g.fill(282,18,282+56*count/Math.max(1,total),21,0xff48ebdf);
        if (hit(282,2,56,23)) tip=tr("patterns",progress.learned().size(),total);
        directory(g);
        if (help) guide(g);
        else if (roster.selected()!=null) detail(g,roster.selected());
        else {
            g.fill(191,53,363,219,WHITE);
            label(g,tr("empty"),196,83,161,INK);
            paragraph(g,tr("record"),201,113,152,75);
        }
        g.pose().popPose();
        if (tip!=null) g.renderTooltip(font,font.split(tip,Math.min(200,width/2)),x,y);
    }

    private void directory(GuiGraphics g) {
        for (var filter:Filter.values()) {
            int x=8+35*filter.ordinal();
            boolean active=filter==roster.filter();
            g.fill(x,34,x+33,50,active ? INK : hit(x,34,33,16) ? 0xff96e5ff : WHITE);
            if (active) g.fill(x,48,x+33,50,0xff4aeaff);
            label(g,tr(filter.name().toLowerCase(Locale.ROOT)),x+2,38,29,active ? WHITE : INK);
        }
        var cards=roster.cards();
        for (int i=0;i<cards.size();i++) {
            String id=cards.get(i);
            int x=8+i%4*44,y=55+i/4*48;
            boolean selected=id.equals(roster.selected()) && !help;
            boolean hot=hit(x,y,42,45),owned=progress.collected().contains(id);
            g.fill(x,y+2,x+42,y+46,0xffb3cddd);
            g.fill(x,y,x+42,y+45,selected ? 0xff0da6db : hot ? 0xff5adffa : WHITE);
            g.fill(x+2,y+2,x+40,y+32,owned ? 0xffe4f8ff : 0xffedf0f6);
            g.fill(x+2,y+2,x+5,y+14,0xff000000 | Bapp.COLORS.get(id));
            if (HeldBuffs.variants().containsKey(id)) {
                g.fill(x+33,y+2,x+40,y+10,0xffffd551);
                label(g,literal("V"),x+33,y+2,7,INK);
            }
            if (owned) {
                g.fill(x+3,y+25,x+10,y+32,0xff0da996);
                g.fill(x+5,y+28,x+7,y+30,WHITE);
                g.fill(x+7,y+26,x+9,y+28,WHITE);
            }
            if (favorites.contains(id)) g.fill(x+34,y+26,x+39,y+31,0xffffad16);
            doll(g,id,x+21,y+17,27,0);
            label(g,name(id),x+2,y+34,38,selected ? WHITE : INK);
            if (hot) tip=dolls.get(id).getHoverName();
        }
        label(g,literal((roster.page()+1)+"  /  "+roster.pages()),45,208,100,INK);
    }

    private void detail(GuiGraphics g,String id) {
        boolean learned=progress.learned().contains(id),owned=progress.collected().contains(id);
        boolean variant=HeldBuffs.variants().containsKey(id);
        label(g,dolls.get(id).getHoverName(),196,39,162,INK);
        doll(g,id,232,89,60,yaw);
        if (hit(192,52,78,74) && !dragging) tip=tr("drag");
        g.fill(272,57,357,72,owned ? 0xff128d89 : 0xff53718c);
        label(g,tr(owned ? "owned" : "missing"),274,61,81,WHITE);
        label(g,tr(learned ? "learned" : "locked"),272,79,85,INK);
        var buff=HeldBuffs.forDoll(id);
        g.blit(273,96,0,17,17,minecraft.getMobEffectTextures().get(buff.effect()));
        label(g,buff.label(),293,101,63,BLUE);
        if (hit(272,93,85,25)) tip=Component.translatable(Bapp.ID+".sew.recommend",buff.label());
        label(g,Component.translatable(Bapp.ID+".guide"),201,131,92,WHITE);
        label(g,tr(variant ? "variant" : "normal"),295,131,64,variant ? 0xffffde66 : 0xff84ebff);
        var hint=variant ? tr("dance",name(roster.base(id))) :
                tr(learned ? "repeat" : "learn");
        paragraph(g,hint,197,148,161,46);
        g.renderItem(station,195,201);
        g.renderItem(wool,219,201);
        g.renderItem(thread,254,201);
        label(g,literal("x"+SewingRecipes.Kind.SEW.materialCount),235,206,16,INK);
        label(g,literal("x"+SewingRecipes.Kind.SEW.stringCount),270,206,16,INK);
        if (hit(194,198,21,22)) tip=tr("help");
        if (hit(217,198,71,22)) tip=tr("cost");
        var family=roster.related();
        for (int i=0;i<family.size();i++) {
            int x=340-i*23;
            g.fill(x-2,199,x+18,219,hit(x-2,199,20,20) ? 0xff83e3ff : 0xffdef1fc);
            doll(g,family.get(i),x+8,209,16,0);
            if (hit(x-2,199,20,20)) tip=tr("related",name(family.get(i)));
        }
    }

    private void guide(GuiGraphics g) {
        g.fill(191,52,363,220,WHITE);
        label(g,tr("help"),195,39,147,INK);
        label(g,literal("x"),343,39,16,BLUE);
        ItemStack[] icons={station,pattern,wool,new ItemStack(Items.JUKEBOX)};
        String[] notes={"station","paper","cost","music"};
        for (int i=0;i<4;i++) {
            int y=54+i*41;
            g.fill(195,y,358,y+39,i%2==0 ? 0xffe6f6ff : 0xfff3f8fc);
            g.renderItem(icons[i],198,y+11);
            paragraph(g,tr(notes[i]),218,y+3,137,34);
        }
    }

    private void reset() { help=false; dragging=false; yaw=0; }
    private void turn(int step) {
        if (roster.page()+step>=0 && roster.page()+step<roster.pages()) {
            roster.turn(step);
            reset();
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        mouse(x,y);
        if(home) return launch(button);
        if(button==0 && hit(144,H,84,7)) { goHome(); return true; }
        if(desk) return deskClick(button);
        if(partners) return button==0 && partnerClick();
        if(button==0 && hit(198,5,81,17)) {
            search.setFocused(false);
            desk=true;
            reset();
            return true;
        }
        if(button==0 && hit(126,5,69,17)) {
            search.setFocused(false);
            partners=true;
            reset();
            return true;
        }
        boolean typing=hit(9,235,153,16);
        search.setFocused(typing);
        if (typing) {
            if (button==1) search.setValue("");
            else search.mouseClicked(mx,my,button);
            return true;
        }
        if (hit(168,235,98,16)) {
            var options=HandbookRoster.School.values();
            refine(options[Math.floorMod(roster.school().ordinal()+(button==1?-1:1),options.length)]);
            return true;
        }
        if (button==0 && hit(271,235,93,16) && roster.selected()!=null) {
            String id=roster.selected();
            if (!favorites.add(id)) favorites.remove(id);
            Feedback.FAVORITES.set(List.copyOf(favorites));
            Feedback.FAVORITES.save();
            refine(roster.school());
            return true;
        }
        if (button==0 && hit(346,0,26,26)) { goHome(); return true; }
        if (!help && roster.selected()!=null && hit(192,52,78,74)) {
            if (button==1) yaw=0;
            else if (button==0) dragging=true;
            return true;
        }
        if (button!=0) return false;
        if (hit(106,5,16,16) || (help && hit(340,34,23,18)) ||
                (!help && roster.selected()!=null && hit(194,198,21,22))) {
            help=!help;
            dragging=false;
            return true;
        }
        for (var f:Filter.values()) if (hit(8+35*f.ordinal(),34,33,16)) {
            roster.filter(f);
            reset();
            return true;
        }
        for (int i=0;i<roster.cards().size();i++) if (hit(8+i%4*44,55+i/4*48,42,45)) {
            roster.select(i);
            reset();
            return true;
        }
        if (!help) {
            var related=roster.related();
            for (int i=0;i<related.size();i++) if (hit(338-i*23,199,20,20)) {
                search.setValue("");
                roster.jump(related.get(i));
                reset();
                return true;
            }
        }
        if (hit(8,202,32,20)) { turn(-1); return true; }
        if (hit(150,202,32,20)) { turn(1); return true; }
        return false;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (!dragging || button!=0) return false;
        yaw=(yaw+(float)dx*3/scale)%360;
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        dragging=false;
        return super.mouseReleased(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(home) return true;
        if(desk) { if(dy!=0) deskTurn(dy>0 ? -1 : 1); return true; }
        if(partners && dy!=0) {
            if((history || stamps) && mx>=164) memoryPage+=dy>0 ? -1 : 1;
            else changePartner(dy>0 ? -1 : 1);
            return true;
        }
        if (dy!=0) turn(dy>0 ? -1 : 1);
        return true;
    }
    @Override public boolean charTyped(char c,int mods) {
        if(desk && composing) return target.charTyped(c,mods) || note.charTyped(c,mods);
        return search.isFocused() && search.charTyped(c,mods);
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(home) return super.keyPressed(key,scan,mods);
        if(desk && key==GLFW.GLFW_KEY_ESCAPE) { goHome(); return true; }
        if(desk && composing && (target.isFocused() || note.isFocused())) {
            (target.isFocused()?target:note).keyPressed(key,scan,mods);
            return true;
        }
        if(desk && (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT)) {
            deskTurn(key==GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if(partners && key==GLFW.GLFW_KEY_ESCAPE) { goHome(); return true; }
        if(partners && (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT)) {
            changePartner(key==GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (search.isFocused()) {
            if (key==GLFW.GLFW_KEY_ESCAPE || key==GLFW.GLFW_KEY_ENTER) search.setFocused(false);
            else search.keyPressed(key,scan,mods);
            return true;
        }
        if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) {
            turn(key==GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (key==GLFW.GLFW_KEY_ESCAPE && help) { help=false; return true; }
        if(key==GLFW.GLFW_KEY_ESCAPE) { goHome(); return true; }
        if (minecraft.options.keyInventory.matches(key,scan)) { onClose(); return true; }
        return super.keyPressed(key,scan,mods);
    }
}
