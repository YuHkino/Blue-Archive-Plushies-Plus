package dev.bapp;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class SewingScreen extends AbstractContainerScreen<SewingMenu> {
    private boolean partner,upgrade,focusCharge;
    private int copies=1,effect;
    private net.minecraft.world.item.ItemStack observed=net.minecraft.world.item.ItemStack.EMPTY;
    private void syncEffect() {
        var current=menu.getSlot(0).getItem();
        if(!net.minecraft.world.item.ItemStack.matches(observed,current)) {
            observed=current.copy();
            effect=PartnerBuffs.preferred(current);
            focusCharge=false;
            controls();
        }
    }
    private Component tr(String key) { return PartnerCommands.text("sew."+key); }
    private void click(int button) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId,button); }
    private void button(int x,int y,int w,Component text,Component hint,Runnable action) {
        addRenderableWidget(net.minecraft.client.gui.components.Button.builder(text,b->action.run())
                .bounds(leftPos+x,topPos+y,w,18).tooltip(net.minecraft.client.gui.components.Tooltip.create(hint)).build());
    }
    @Override protected void init() {
        super.init();
        controls();
    }
    private void controls() {
        clearWidgets();
        var tab=tr(upgrade?"designs":"upgrade");
        button(7,118,117,tab,tr("insertHint"),()->{ upgrade=!upgrade; focusCharge=false; controls(); });
        if(!upgrade) {
            button(7,97,59,tr(partner?"partner":"plain"),tr("partnerHint"),()->{ partner=!partner; controls(); });
            if(!partner) {
                button(68,97,15,Component.literal("−"),tr("make"),()->copies=Math.max(1,copies-1));
                button(100,97,15,Component.literal("+"),tr("make"),()->copies=Math.min(16,copies+1));
            }
            button(117,97,52,PartnerCommands.text("album.adoptButton"),PartnerCommands.text("album.adoptDetails"),
                    ()->click(SewingMenu.ADOPT));
            return;
        }
        int size=PartnerBuffs.choices.size();
        var name=java.util.List.copyOf(PartnerBuffs.choices.values()).get(effect).value().getDisplayName();
        button(7,40,20,Component.literal("<"),name,()->{focusCharge=false; effect=(effect+size-1)%size;controls();});
        button(29,40,118,name,tr("upgradeCost"),()->click(SewingMenu.BUFF+effect));
        button(149,40,20,Component.literal(">"),name,()->{focusCharge=false; effect=(effect+1)%size;controls();});
        button(7,63,79,tr("apply"),tr("upgradeCost"),()->click(SewingMenu.BUFF+effect));
        button(89,63,80,tr("remove"),tr("freeSwitch"),()->click(SewingMenu.DISABLE));
        button(7,87,79,tr("charge"),tr("fuel"),()->click(SewingMenu.CHARGE));
    }
    SewingScreen(SewingMenu menu,Inventory inv,Component title) {
        super(menu,inv,title);
        imageHeight=224;
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        if(!upgrade) g.drawString(font,title,titleLabelX,titleLabelY,0xff263849,false);
    }

    private int row,highlight=-1;
    private int cell(int x,int y) {
        if(upgrade) return -1;
        return SewingGrid.cell(x-leftPos-7,y-topPos-20,row,RoleLifecycle.designs().size());
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        int max=SewingGrid.maxRow(RoleLifecycle.designs().size());
        if(upgrade || max==0 || vertical==0 || x<leftPos || x>=leftPos+imageWidth || y<topPos+20 || y>=topPos+92)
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
        if(!upgrade && !partner) g.drawCenteredString(font,""+copies,left+91,top+102,0xff203e60);
        if(upgrade) {
            if(focusCharge) g.renderOutline(left+6,top+86,81,20,0xff0054aa);
            var stack=menu.getSlot(0).getItem();
            var recommended=PartnerBuffs.choices.get(PartnerBuffs.recommendation(stack));
            if(recommended!=null) {
                var hint=PartnerCommands.text("sew.recommend",recommended.value().getDisplayName());
                g.drawString(font,font.plainSubstrByWidth(hint.getString(),161),left+8,top+13,0xff146cbc,false);
            }
            var buff=PartnerBuffs.choices.get(PartnerBuffs.choice(stack));
            var active=!FabricPartners.numbered(stack)?tr("insertHint"):
                    buff==null?tr(PartnerBuffs.choice(stack).equals("locked")?"locked":"off"):
                    tr("applied").copy().append(" ").append(buff.value().getDisplayName());
            g.drawString(font,font.plainSubstrByWidth(active.getString(),161),left+8,top+24,0xff263849,false);
            g.drawString(font,font.plainSubstrByWidth(tr(PartnerRescue.charged(stack)?"ready":"empty").getString(),78),left+90,top+92,0xff263849,false);
            return;
        }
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
            if(highlight==i) g.renderOutline(px-1,py-1,18,18,0xff0054aa);
            g.renderItem(Bapp.PLUSHIES.get(id).getDefaultInstance(),px,py);
        }
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        syncEffect();
        if(menu.servicePreview!=null) {
            var service=menu.servicePreview;
            menu.servicePreview=null;
            upgrade=true;
            focusCharge=service.charge();
            if(!focusCharge) effect=java.util.List.copyOf(PartnerBuffs.choices.keySet()).indexOf(service.effect());
            controls();
        } else if(menu.preview>=0) {
            highlight=menu.preview;
            menu.preview=-1;
            row=Math.min(highlight/SewingGrid.COLUMNS,SewingGrid.maxRow(RoleLifecycle.designs().size()));
            upgrade=partner=false;
            copies=1;
            controls();
        }
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
        int i=cell(x,y);
        if(i<0) {
            if(hoveredSlot!=null && !hoveredSlot.hasItem()) {
                if(hoveredSlot.index==0) g.renderTooltip(font,tr("slot"),x,y);
                if(hoveredSlot.index==37) g.renderTooltip(font,PartnerCommands.text("album.adoptButton"),x,y);
            }
            return;
        }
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
                    int have=0;
                    for(var stack:minecraft.player.getInventory().items)
                        if(!stack.isEmpty() && need.options().contains(stack.getItem())) have+=stack.getCount();
                    text.append("\n").append(PartnerCommands.text("sew.count",
                            need.sample(minecraft.level.getGameTime()).getHoverName(),have,need.count()*(partner?1:copies)));
                }
            }
        }
        g.renderTooltip(font,font.split(text,Math.min(180,width-24)),x,y);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        int i=cell((int)x,(int)y);
        if(i<0 || button!=0) return super.mouseClicked(x,y,button);
        if(canMake(i) || !Patterns.special(RoleLifecycle.designs().get(i)))
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,partner && canMake(i)?SewingMenu.PARTNER+i:canMake(i)?SewingMenu.batch(i,copies):i*2);
        return true;
    }
}
