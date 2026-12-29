package dev.bapp;

import java.io.*;
import net.minecraft.server.MinecraftServer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class SewingMenu extends AbstractContainerMenu {
    static final int PARTNER=2*Bapp.MAX_DESIGNS, ADOPT=3*Bapp.MAX_DESIGNS;
    private static SewingCosts.Book costs;
    private final SewingCosts.Book prices;

    static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf,SewingCosts.Book>
            CODEC=net.minecraft.network.codec.StreamCodec.of((b,book)->{
        b.writeUtf(RoleLifecycle.protocol(),64);
        SewingWire.write(b,book);
    },b->{
        if(!RoleLifecycle.protocol().equals(b.readUtf(64)))
            throw new IllegalArgumentException("BAPP catalogue mismatch");
        return SewingWire.read(b);
    });

    static net.minecraft.world.MenuProvider provider(Component title,ContainerLevelAccess access) {
        var snapshot=costs;
        return new net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory<SewingCosts.Book>() {
            public Component getDisplayName() { return title; }
            public SewingCosts.Book getScreenOpeningData(net.minecraft.server.level.ServerPlayer p) { return snapshot; }
            public SewingMenu createMenu(int id,Inventory inv,Player p) {
                if(snapshot==null || snapshot!=costs) return null;
                PartnerLife.award(p,"station");
                return new SewingMenu(id,inv,access,snapshot);
            }
        };
    }

    SewingCosts.Cost price(String id) { return prices.forId(id); }


    static void init() {
        net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(Prices.TYPE,Prices.CODEC);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register(
                (handler,sender,server)->Prices.send(handler.player,costs));
        ServerLifecycleEvents.SERVER_STARTED.register(SewingMenu::reload);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server,manager,success)->{
            if(success) {
                reload(server);
                server.getPlayerList().getPlayers().forEach(p->Prices.send(p,costs));
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->costs=null);
    }

    private static void reload(MinecraftServer server) {
        try(var reader=server.getResourceManager().openAsReader(Bapp.id("sewing.json"))) {
            var next=SewingCosts.read(reader);
            int entries=0;
            for(var cost:next.overrides().values())
                entries+=cost.first().options().size()+cost.second().options().size();
            if(entries>100000 || next.overrides().size()>Bapp.MAX_DESIGNS)
                throw new IllegalArgumentException("Sewing snapshot too large");
            costs=next;
        } catch(IOException | RuntimeException invalid) {
            costs=null;
            com.mojang.logging.LogUtils.getLogger().warn("Sewing disabled: invalid sewing data",invalid);
        }
    }

    private final ContainerLevelAccess access;
    private final Player owner;
    private final ContainerData known=new SimpleContainerData(RoleLifecycle.designs().size());

    SewingMenu(int id,Inventory inventory,SewingCosts.Book snapshot) {
        this(id,inventory,ContainerLevelAccess.NULL,snapshot);
    }
    SewingMenu(int id,Inventory inventory,ContainerLevelAccess access) {
        this(id,inventory,access,costs);
    }
    private SewingMenu(int id,Inventory inventory,ContainerLevelAccess access,SewingCosts.Book snapshot) {
        super(Bapp.menu,id);
        prices=snapshot;
        this.access=access;
        owner=inventory.player;
        addDataSlots(known);
        for(int i=0;i<36;i++) addSlot(new Slot(inventory,(i+9)%36,8+i%9*18,140+i/9*18+(i>=27?4:0)));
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
        return p==owner && prices!=null && (p.level().isClientSide || prices==costs) && stillValid(access,p,Bapp.STATION);
    }
    @Override public ItemStack quickMoveStack(Player p,int index) { return ItemStack.EMPTY; }

    // Each action encodes both role and intent. A repeated learn packet cannot spend wool.
    @Override public boolean clickMenuButton(Player p,int button) {
        var roles=RoleLifecycle.designs();
        if(button<0 || p.level().isClientSide || p.isSpectator() || !p.isAlive() || !stillValid(p)) return false;
        if(button==ADOPT) {
            boolean ok=FabricPartners.adopt(p);
            p.displayClientMessage(Component.translatable(Bapp.ID+(ok?".album.adoptDone":".album.adoptFailed")),true);
            broadcastChanges();
            return ok;
        }
        boolean partner=button>=PARTNER;
        int index=partner?button-PARTNER:button/2;
        if(index>=roles.size()) return false;
        String role=roles.get(index);
        var slots=p.getInventory().items;
        if(!partner && button%2==0) {
            if(Patterns.known(p,role) || Patterns.special(role)) return false;
            var paper=slots.stream().filter(s->s.is(Bapp.PATTERN)).findFirst();
            if(!p.isCreative() && paper.isEmpty()) return missing(p);
            if(!p.isCreative()) paper.orElseThrow().shrink(1);
            Patterns.learn(p,role);
        } else {
            if(!p.isCreative() && !Patterns.known(p,role)) return false;
            var result=new ItemStack(Bapp.PLUSHIES.get(role));
            if(partner) {
                int free=p.getInventory().getFreeSlot();
                if(free<0) {
                    p.displayClientMessage(Component.translatable(Bapp.ID+".album.adoptFailed"),true);
                    return false;
                }
                var payment=p.isCreative()?new int[slots.size()]:price(role).allocate(slots);
                if(payment==null) return missing(p);
                var enrolled=FabricPartners.enroll(p,result,true);
                if(enrolled.isEmpty()) return false;
                for(int i=0;i<payment.length;i++) if(payment[i]>0) slots.get(i).shrink(payment[i]);
                p.getInventory().setItem(free,enrolled);
            } else {
                if(!p.isCreative() && !price(role).pay(slots,true)) return missing(p);
                PartnerLife.award(p,"sewn");
                Patterns.collect(p,result);
                p.getInventory().placeItemBackInInventory(result);
            }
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
