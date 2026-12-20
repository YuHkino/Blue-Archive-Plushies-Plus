package dev.bapp.client;

import com.mojang.math.Axis;
import dev.bapp.*;
import dev.bapp.HandbookRoster.Filter;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import org.lwjgl.glfw.GLFW;

final class HandbookScreen extends Screen {
    private static final int W=372,H=230, INK=0xff173958, BLUE=0xff156292, WHITE=0xffffffff;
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

    HandbookScreen(HandbookItem.Progress data) {
        super(Bapp.HANDBOOK.get().getDescription());
        progress=data;
        roster=new HandbookRoster(data);
        Bapp.PLUSHIES.forEach((id,item) -> dolls.put(id,new ItemStack(item.get())));
    }

    @Override protected void init() {
        scale=Math.min(1.5f,Math.min((width-8f)/W,(height-8f)/H));
        if (scale>1 && scale<1.5f) scale=1;
        left=Math.round((width-W*scale)/2);
        top=Math.round((height-H*scale)/2);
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
        g.blit(PANEL,0,0,0f,0f,W,H,W,H);
        label(g,title,29,9,72,WHITE);
        g.fill(106,5,122,21,help || hit(106,5,16,16) ? 0xff118ec5 : 0xff183c62);
        label(g,literal("?"),106,9,16,WHITE);
        if (hit(106,5,16,16)) tip=tr("help");
        int count=progress.collected().size(),total=roster.total();
        label(g,tr("count",count,total),155,6,85,WHITE);
        label(g,tr("patterns",progress.learned().size(),total),246,6,92,0xff91edff);
        g.fill(155,18,338,21,0xff405775);
        g.fill(155,18,155+183*count/Math.max(1,total),21,0xff48ebdf);
        if (hit(155,2,183,23)) tip=tr("record");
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
            int x=8+44*filter.ordinal();
            boolean active=filter==roster.filter();
            g.fill(x,34,x+42,50,active ? INK : hit(x,34,42,16) ? 0xff96e5ff : WHITE);
            if (active) g.fill(x,48,x+42,50,0xff4aeaff);
            label(g,tr(filter.name().toLowerCase(Locale.ROOT)),x+2,38,38,active ? WHITE : INK);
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
                tr(learned ? "repeat" : progress.free() ? "first" : "learn");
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
        if (button==0 && hit(346,0,26,26)) { onClose(); return true; }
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
        for (var f:Filter.values()) if (hit(8+44*f.ordinal(),34,42,16)) {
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
        if (dy!=0) turn(dy>0 ? -1 : 1);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) {
            turn(key==GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (key==GLFW.GLFW_KEY_ESCAPE && help) { help=false; return true; }
        if (minecraft.options.keyInventory.matches(key,scan)) { onClose(); return true; }
        return super.keyPressed(key,scan,mods);
    }
}
