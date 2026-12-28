package dev.bapp;

import java.io.*;
import net.minecraft.server.MinecraftServer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class SewingMenu extends AbstractContainerMenu {
    private static SewingCosts.Book costs;

    static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(SewingMenu::reload);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server,manager,success)->{
            if(success) reload(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->costs=null);
    }

    private static void reload(MinecraftServer server) {
        try(var reader=server.getResourceManager().openAsReader(Bapp.id("sewing.json"))) {
            costs=SewingCosts.read(reader);
        } catch(IOException | RuntimeException invalid) {
            costs=null;
            com.mojang.logging.LogUtils.getLogger().warn("Sewing disabled: invalid sewing data",invalid);
        }
    }

    private final ContainerLevelAccess access;
    private final Player owner;
    private final ContainerData known=new SimpleContainerData(RoleLifecycle.designs().size());

    SewingMenu(int id,Inventory inventory) { this(id,inventory,ContainerLevelAccess.NULL); }
    SewingMenu(int id,Inventory inventory,ContainerLevelAccess access) {
        super(Bapp.menu,id);
        this.access=access;
        owner=inventory.player;
        addDataSlots(known);
        for(int i=0;i<36;i++) addSlot(new Slot(inventory,(i+9)%36,8+i%9*18,118+i/9*18+(i>=27?4:0)));
        refresh();
    }
    private void refresh() {
        if(owner.level().isClientSide) return;
        for(int i=0;i<known.getCount();i++)
            known.set(i,Patterns.known(owner,RoleLifecycle.designs().get(i))?1:0);
    }
    boolean learned(int i) { return known.get(i)!=0; }
    @Override public void broadcastChanges() { refresh(); super.broadcastChanges(); }
    @Override public boolean stillValid(Player p) {
        return p==owner && stillValid(access,p,Bapp.STATION);
    }
    @Override public ItemStack quickMoveStack(Player p,int index) { return ItemStack.EMPTY; }

    // Each action encodes both role and intent. A repeated learn packet cannot spend wool.
    @Override public boolean clickMenuButton(Player p,int button) {
        var roles=RoleLifecycle.designs();
        if(button<0 || button>=2*roles.size() || p.level().isClientSide || p.isSpectator()
                || !p.isAlive() || !stillValid(p)) return false;
        String role=roles.get(button/2);
        var slots=p.getInventory().items;
        if(button%2==0) {
            if(Patterns.known(p,role) || Patterns.special(role)) return false;
            var paper=slots.stream().filter(s->s.is(Bapp.PATTERN)).findFirst();
            if(!p.isCreative() && paper.isEmpty()) return missing(p);
            if(!p.isCreative()) paper.orElseThrow().shrink(1);
            Patterns.learn(p,role);
        } else {
            if(!p.isCreative()) {
                if(!Patterns.known(p,role)) return false;
                if(costs==null || !costs.forId(role).pay(slots,true)) return missing(p);
            }
            p.getInventory().placeItemBackInInventory(new ItemStack(Bapp.PLUSHIES.get(role)));
        }
        p.getInventory().setChanged();
        broadcastChanges();
        return true;
    }
    private boolean missing(Player p) {
        p.displayClientMessage(Component.translatable(Bapp.ID+".sew.missing"),true);
        return false;
    }
}
