package dev.bapp.client;

import dev.bapp.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The UI sends only a choice. Payment, pattern unlocks and stack changes are server-owned. */
public final class SewingScreen extends AbstractContainerScreen<SewingMenu> {
    private static final int INK=0xff203e60, BLUE=0xff146cbc, AQUA=0xff5fe3f3, PAPER=0xfff6fbff;
    private static final int PAGE=18;
    private final List<ItemStack> previews;
    private final ItemStack shard=new ItemStack(Items.AMETHYST_SHARD), string=new ItemStack(Items.STRING);
    private void ingredient(GuiGraphics g,ItemStack icon,int need,int x,int mx,int my) {
        int have=menu.materialCount(icon.getItem());
        ingredient(g,icon,need,have,x,mx,my);
    }
    private void ingredient(GuiGraphics g,ItemStack icon,int need,int have,int x,int mx,int my) {
        boolean enough=have>=need;
        g.fill(x,107,x+55,129,enough ? 0xffd7f8ee : 0xffffe2dd);
        g.renderItem(icon,x+3,110);
        text(g,Component.literal(have+" / "+need),x+20,114,33,enough ? 0xff096650 : 0xffa22726);
        if (hit(x,107,55,22,mx,my)) tooltip=tr("count",icon.getHoverName(),have,need);
    }

    static Component costLabel(SewingCosts.Cost cost,long ticks) { return costLabel(cost,ticks,1); }
    private static Component costLabel(SewingCosts.Cost cost,long ticks,int copies) {
        var text=Component.empty();
        for(var need:cost.needs()) {
            if(!text.getSiblings().isEmpty()) text.append(" + ");
            text.append(need.sample(ticks).getHoverName()).append(" ×"+need.count()*copies);
            int n=need.options().size();
            if(n>1) text.append(" ("+(Math.floorMod(ticks/24,n)+1)+"/"+n+")");
        }
        return text;
    }
    private void click() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK,1.2f));
    }
    private int design, effect;
    private boolean editing, partner;
    private int copies=1;
    private int makeAction() { return SewingMenu.production(design,copies,partner); }
    private ItemStack previous = ItemStack.EMPTY;
    private Component tooltip;

    SewingScreen(SewingMenu menu, Inventory inv, Component title) {
        super(menu,inv,title);
        imageWidth=274;
        imageHeight=222;
        previews=menu.designs.stream().map(id -> new ItemStack(Bapp.PLUSHIES.get(id).get())).toList();
    }

    private static Component tr(String suffix,Object... args) {
        return Component.translatable(Bapp.ID+".sew."+suffix,args);
    }

    private void updateMode() {
        var stack=menu.doll();
        editing=DollKind.upgradeable(stack);
        if(!CompanionEvents.registrationAllowed()) partner=false;
        if (editing && !ItemStack.matches(stack,previous)) {
            var selected=HeldBuffs.forStack(stack);
            effect=Math.max(0,menu.effects.indexOf(selected==null ? HeldBuffs.recommended(stack) : selected));
        }
        if (!ItemStack.matches(stack,previous)) previous=stack.copy();
        var selection=menu.takePreview();
        if (selection!=null) {
            if (!editing && selection.design()>=0) design=selection.design();
            if (editing && selection.effect()>=0) effect=selection.effect();
        }
    }

    private void text(GuiGraphics g, Component label,int x,int y,int width,int color) {
        float scale=Math.min(1f,width/(float)Math.max(1,font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x+(width-font.width(label)*scale)/2,y+(1-scale)*4,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,label,0,0,color,false);
        g.pose().popPose();
    }

    private boolean hit(int x,int y,int w,int h,int mx,int my) {
        return mx>=x && mx<x+w && my>=y && my<y+h;
    }

    private void button(GuiGraphics g,int x,int y,int w,Component title,boolean enabled,int mx,int my) {
        boolean hot=hit(x,y,w,17,mx,my);
        g.fill(x,y,x+w,y+17,enabled ? (hot ? 0xff0089b9 : BLUE) : 0xffd6e4ed);
        text(g,title,x+3,y+4,w-6,enabled ? 0xffffffff : 0xff54718b);
    }

    private int gridIndex(int x,int y) {
        int columns=editing ? 7 : 9;
        int step=editing ? 26 : 20;
        if (!hit(82,43,columns*step,44,x,y)) return -1;
        int index=(y-43)/22*columns+(x-82)/step+(editing ? 0 : design/PAGE*PAGE);
        return index<(editing ? menu.effects.size() : previews.size()) ? index : -1;
    }

    private boolean canApply() {
        if(!editing && !menu.doll().isEmpty()) return false;
        return editing ? !menu.effects.get(effect).equals(HeldBuffs.forStack(menu.doll()))
                : menu.known(design) || !menu.special(design);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY) {
        updateMode();
        tooltip=null;
        int mx=mouseX-leftPos,my=mouseY-topPos;
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(-2,-2,276,224,0xb010253e);
        g.fill(0,0,274,222,0xffe3f0fa);
        g.fill(0,0,274,20,INK);
        g.fill(0,0,5,20,AQUA);
        for (int i=0;i<3;i++) for (int row=0;row<20;row++) {
            int x=130+i*7-row/2;
            g.fill(x,row,x+4,row+1,i==2 ? AQUA : 0xff3284bf);
        }
        g.drawString(font,title,11,6,0xffffffff,false);
        text(g,tr(editing ? "upgrade" : "designs"),158,6,109,AQUA);
        g.fill(6,24,70,132,PAPER);
        g.fill(75,24,268,132,PAPER);
        text(g,tr("slot"),8,29,60,INK);
        g.fill(25,42,49,66,0xff45bdd8);
        g.fill(26,43,48,65,0xffc3e5f5);
        var doll=menu.doll();
        if (editing) {
            boolean charged=Rescue.charged(doll);
            text(g,tr(charged?"ready":"empty"),8,74,58,charged?BLUE:INK);
            button(g,9,87,56,tr("charge"),!charged && menu.canPay(SewingMenu.CHARGE),mx,my);
            button(g,9,110,56,tr("remove"),HeldBuffs.forStack(doll)!=null,mx,my);
            if (hit(9,87,56,17,mx,my)) tooltip=tr("fuel");
            if (hit(9,110,56,17,mx,my)) tooltip=tr("freeSwitch");
            if(HeldBuffs.recommended(doll)!=null) text(g,tr("recommend",HeldBuffs.recommended(doll).label()),80,29,182,BLUE);
        } else {
            if(!doll.isEmpty()) text(g,tr("take"),8,84,60,BLUE);
            else {
                boolean enabled=CompanionEvents.registrationAllowed();
                button(g,9,72,56,tr(partner?"partner":"plain"),enabled,mx,my);
                if(hit(9,72,56,17,mx,my)) tooltip=tr(enabled?"partnerHint":"noRegister");
                button(g,9,99,16,Component.literal("-"),copies>1,mx,my);
                text(g,Component.literal(""+copies),26,103,22,INK);
                button(g,49,99,16,Component.literal("+"),!partner && copies<16,mx,my);
            }
            button(g,81,25,20,Component.literal("<"),design>=PAGE,mx,my);
            button(g,242,25,20,Component.literal(">"),(design/PAGE+1)*PAGE<previews.size(),mx,my);
            text(g,tr("page",design/PAGE+1,(previews.size()+PAGE-1)/PAGE),104,29,136,INK);
        }
        int hot=gridIndex(mx,my), cols=editing ? 7 : 9, step=editing ? 26 : 20;
        int start=editing ? 0 : design/PAGE*PAGE;
        for (int cell=0;cell<cols*2;cell++) {
            int i=start+cell;
            if (i>=(editing ? menu.effects.size() : previews.size())) break;
            int x=82+cell%cols*step,y=43+cell/cols*22;
            boolean selected=i==(editing ? effect : design);
            boolean owned=editing ? menu.effects.get(i).equals(HeldBuffs.forStack(doll)) : menu.known(i);
            g.fill(x,y,x+step-1,y+21,selected?BLUE:i==hot?0xff39bddd:0xffcfdfec);
            g.fill(x+1,y+1,x+step-2,y+20,selected?0xffc2edff:owned?0xffeefbfa:0xffe5edf6);
            if (editing) {
                var buff=menu.effects.get(i);
                g.blit(x+4,y+2,0,17,17,minecraft.getMobEffectTextures().get(buff.effect()));
                if (hot==i) tooltip=buff.label();
            } else {
                g.renderItem(previews.get(i),x+1,y+2);
                if (hot==i) tooltip=previews.get(i).getHoverName();
            }
            if (owned) g.fill(x+2,y+18,x+step-3,y+20,0xff13bd9b);
        }
        Component label=editing ? menu.effects.get(effect).label() : previews.get(design).getHoverName();
        text(g,label,80,92,182,INK);
        Component cost;
        if (editing) cost=tr(HeldBuffs.unlocked(doll)?"freeSwitch":"upgradeCost");
        else if (menu.known(design)) cost=costLabel(menu.cost(design),minecraft.player.tickCount,copies);
        else if (menu.special(design)) {
            String base=HeldBuffs.variants().get(menu.designs.get(design));
            cost=tr("dance",Bapp.PLUSHIES.get(base).get().getDescription());
        } else cost=tr("patternCost");
        if (minecraft.player.isCreative()) cost=tr("creative");
        boolean purchase=editing && !minecraft.player.isCreative() && !HeldBuffs.unlocked(doll);
        if (purchase) {
            var recipe=SewingRecipes.Kind.UPGRADE;
            ingredient(g,shard,recipe.materialCount,81,mx,my);
            ingredient(g,string,recipe.stringCount,140,mx,my);
        } else if (!editing && menu.known(design) && !minecraft.player.isCreative()) {
            var recipe=menu.cost(design);
            int x=81;
            for(var need:recipe.needs()) {
                int have=minecraft.player.getInventory().items.stream().filter(s->!s.isEmpty() && need.options().contains(s.getItem()))
                    .mapToInt(ItemStack::getCount).sum();
                ingredient(g,need.sample(minecraft.player.tickCount),need.count()*copies,have,x,mx,my);
                x+=59;
            }
        } else {
            text(g,cost,80,114,119,INK);
            if (hit(80,106,119,24,mx,my)) tooltip=cost;
        }
        if (hit(202,110,60,17,mx,my)) tooltip=cost;
        boolean paid = menu.canPay(editing ? SewingMenu.INSTALL : menu.known(design) ? makeAction() : SewingMenu.LEARN);
        String actionLabel = editing ? (canApply()?(purchase?"unlock":"apply"):"applied") :
                (menu.known(design)?"make":menu.special(design)?"special":"learn");
        button(g,202,110,60,tr(canApply() && !paid ? "short" : actionLabel),canApply() && paid,mx,my);
        for (var slot:menu.slots) {
            if (slot.index==0) continue;
            g.fill(slot.x-1,slot.y-1,slot.x+16,slot.y+16,0xffb7cfe2);
            g.fill(slot.x,slot.y,slot.x+16,slot.y+16,PAPER);
        }
        g.pose().popPose();
    }

    @Override protected void renderLabels(GuiGraphics graphics,int x,int y) {}

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        super.render(g,x,y,partial);
        if (tooltip!=null && menu.getCarried().isEmpty()) g.renderTooltip(font,tooltip,x,y);
        else renderTooltip(g,x,y);
    }

    @Override public boolean mouseClicked(double x,double y,int key) {
        updateMode();
        int mx=(int)x-leftPos,my=(int)y-topPos;
        if (key==0 && menu.getCarried().isEmpty()) {
            if(!editing && menu.doll().isEmpty()) {
                if(hit(9,72,56,17,mx,my) && CompanionEvents.registrationAllowed()) {
                    partner=!partner;
                    copies=1;
                    click();
                    return true;
                }
                if(!partner && (hit(9,99,16,17,mx,my) || hit(49,99,16,17,mx,my))) {
                    copies=Math.clamp(copies+(mx<26?-1:1),1,16);
                    click();
                    return true;
                }
            }
            int i=gridIndex(mx,my);
            if (i>=0) {
                if (editing) effect=i; else design=i;
                click();
                return true;
            }
            if (!editing && hit(81,25,20,17,mx,my) && design>=PAGE) {
                click();
                design=(design/PAGE-1)*PAGE;
                return true;
            }
            if (!editing && hit(242,25,20,17,mx,my) && (design/PAGE+1)*PAGE<previews.size()) {
                click();
                design=(design/PAGE+1)*PAGE;
                return true;
            }
            int action=-1;
            if (hit(202,110,60,17,mx,my) && canApply())
                action=editing ? SewingMenu.INSTALL+effect : menu.known(design)?makeAction():SewingMenu.LEARN+design;
            if (editing && hit(9,87,56,17,mx,my) && !Rescue.charged(menu.doll())) action=SewingMenu.CHARGE;
            if (editing && hit(9,110,56,17,mx,my) && HeldBuffs.forStack(menu.doll())!=null) action=SewingMenu.DISABLE;
            if (action>=0 && (action==SewingMenu.DISABLE || menu.canPay(action))) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
                return true;
            }
        }
        return super.mouseClicked(x,y,key);
    }
}
