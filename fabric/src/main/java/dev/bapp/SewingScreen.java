package dev.bapp;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class SewingScreen extends AbstractContainerScreen<SewingMenu> {
    SewingScreen(SewingMenu menu,Inventory inv,Component title) {
        super(menu,inv,title);
        imageHeight=202;
        inventoryLabelY=105;
    }

    private int cell(int x,int y) {
        int dx=x-leftPos-7,dy=y-topPos-20;
        if(dx<0 || dx>=162 || dy<0 || dy>=72) return -1;
        int index=dx/18+9*(dy/18);
        return index<RoleLifecycle.designs().size()?index:-1;
    }
    private boolean canMake(int i) { return menu.learned(i) || minecraft.player.isCreative(); }

    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int left=leftPos,top=topPos;
        g.fill(left,top,left+imageWidth,top+imageHeight,0xffc6c6c6);
        for(var slot:menu.slots)
            g.fill(left+slot.x-1,top+slot.y-1,left+slot.x+16,top+slot.y+16,0xff868686);
        for(int i=0;i<RoleLifecycle.designs().size();i++) {
            String id=RoleLifecycle.designs().get(i);
            int px=left+8+i%9*18,py=top+21+i/9*18;
            int color=canMake(i)?0xff9bdccb:Patterns.special(id)?0xffc8b1da:0xff939393;
            g.fill(px-1,py-1,px+16,py+16,cell(x,y)==i?0xffffffff:color);
            g.renderItem(Bapp.PLUSHIES.get(id).getDefaultInstance(),px,py);
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
        int i=cell(x,y);
        if(i<0) return;
        String id=RoleLifecycle.designs().get(i);
        var text=Bapp.PLUSHIES.get(id).getDescription().copy().append("\n");
        if(!canMake(i) && Patterns.special(id)) text.append(Patterns.hint(id));
        else {
            String key=Bapp.ID+".sew.";
            text.append(Component.translatable(key+(canMake(i)?"make":"learn"))).append(" · ")
                    .append(Component.translatable(key+(minecraft.player.isCreative()?"creative":
                            canMake(i)?"craftCost":"patternCost")));
        }
        g.renderTooltip(font,font.split(text,Math.min(180,width-24)),x,y);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        int i=cell((int)x,(int)y);
        if(i<0 || button!=0) return super.mouseClicked(x,y,button);
        if(canMake(i) || !Patterns.special(RoleLifecycle.designs().get(i)))
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,i*2+(canMake(i)?1:0));
        return true;
    }
}
