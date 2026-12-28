package dev.bapp;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class SewingScreen extends AbstractContainerScreen<SewingMenu> {
    private boolean partner;
    private Component mode() { return Component.translatable(Bapp.ID+(partner?".sew.partner":".sew.plain")); }
    @Override protected void init() {
        super.init();
        addRenderableWidget(net.minecraft.client.gui.components.Button.builder(mode(),button->{
            partner=!partner;
            button.setMessage(mode());
        }).bounds(leftPos+7,topPos+98,58,19).tooltip(
                net.minecraft.client.gui.components.Tooltip.create(Component.translatable(Bapp.ID+".sew.partnerHint"))).build());
        addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.translatable(Bapp.ID+".album.adoptButton"),button->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,SewingMenu.ADOPT))
                .bounds(leftPos+68,topPos+98,101,19).tooltip(
                net.minecraft.client.gui.components.Tooltip.create(Component.translatable(Bapp.ID+".album.adoptDetails"))).build());
    }
    SewingScreen(SewingMenu menu,Inventory inv,Component title) {
        super(menu,inv,title);
        imageHeight=224;
        inventoryLabelY=127;
    }

    private int row;
    private int cell(int x,int y) {
        return SewingGrid.cell(x-leftPos-7,y-topPos-20,row,RoleLifecycle.designs().size());
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        int max=SewingGrid.maxRow(RoleLifecycle.designs().size());
        if(max==0 || vertical==0 || x<leftPos || x>=leftPos+imageWidth || y<topPos+20 || y>=topPos+92)
            return super.mouseScrolled(x,y,horizontal,vertical);
        row=Math.clamp(row+(vertical<0?1:-1),0,max);
        return true;
    }
    private boolean canMake(int i) { return menu.learned(i) || minecraft.player.isCreative(); }

    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int left=leftPos,top=topPos;
        g.fill(left,top,left+imageWidth,top+imageHeight,0xffc6c6c6);
        for(var slot:menu.slots)
            g.fill(left+slot.x-1,top+slot.y-1,left+slot.x+16,top+slot.y+16,0xff868686);
        int size=RoleLifecycle.designs().size(),first=row*SewingGrid.COLUMNS,max=SewingGrid.maxRow(size);
        if(max>0) {
            int thumb=Math.max(5,72*SewingGrid.ROWS/(max+SewingGrid.ROWS));
            int y0=top+20+row*(72-thumb)/max;
            g.fill(left+170,top+20,left+173,top+92,0xff868686);
            g.fill(left+170,y0,left+173,y0+thumb,0xff387aa4);
        }
        for(int i=first;i<Math.min(first+SewingGrid.PAGE,size);i++) {
            String id=RoleLifecycle.designs().get(i);
            int px=left+8+i%9*18,py=top+21+(i-first)/9*18;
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
            text.append(Component.translatable(key+(canMake(i)?"make":"learn"))).append(" · ");
            if(minecraft.player.isCreative()) text.append(Component.translatable(key+"creative"));
            else if(!canMake(i)) text.append(Component.translatable(key+"patternCost"));
            else {
                var cost=menu.price(id);
                for(var need:cost.needs()) {
                    if(need!=cost.first()) text.append(" + ");
                    text.append(need.sample(minecraft.level.getGameTime()).getHoverName()).append(" × "+need.count());
                }
            }
        }
        g.renderTooltip(font,font.split(text,Math.min(180,width-24)),x,y);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        int i=cell((int)x,(int)y);
        if(i<0 || button!=0) return super.mouseClicked(x,y,button);
        if(canMake(i) || !Patterns.special(RoleLifecycle.designs().get(i)))
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,partner && canMake(i)?SewingMenu.PARTNER+i:i*2+(canMake(i)?1:0));
        return true;
    }
}
