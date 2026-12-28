package dev.bapp;

import static dev.bapp.CompanionIdentity.*;
import java.time.*;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Registration is explicit. Carrying a partner does not grant or transfer ownership. */
final class FabricPartners {
    private FabricPartners() {}
    static UUID id(ItemStack stack) { return read(stack,SERIAL); }
    static String role(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(); }

    static boolean numbered(ItemStack stack) {
        return stack.getItem() instanceof PlushItem && stack.getMaxStackSize()==1
                && CompanionIdentity.numbered(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe(),stack.getCount());
    }

    // Earlier Fabric standard stacks have no BAPP fields. Never re-mint partial or damaged identities.
    static boolean standard(ItemStack stack) {
        if(!(stack.getItem() instanceof PlushItem) || stack.isEmpty() || stack.getCount()>stack.getMaxStackSize()) return false;
        var tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).getUnsafe();
        for(String key:tag.getAllKeys()) if(key.startsWith(PREFIX)) {
            if(key.equals(Motions.SELECTED) && tag.contains(key,8)
                    && Motions.catalogue().wheel().resolve(role(stack),tag.getString(key)).id().equals(tag.getString(key))) continue;
            if(key.equals(PREFIX+"plain") && tag.getBoolean(key)) continue;
            if(key.equals(PREFIX+"ability") && "locked".equals(tag.getString(key))) continue;
            return false;
        }
        return true;
    }

    static ItemStack enroll(Player p,ItemStack source,boolean sewn) {
        if(!(p.level() instanceof ServerLevel world) || p.isSpectator() || !p.isAlive()
                || !standard(source) || !RoleLifecycle.interactive(role(source))) return ItemStack.EMPTY;
        var ledger=FabricLedger.get(world);
        var result=source.copyWithCount(1);
        var id=UUID.randomUUID();
        protect(result);
        CustomData.update(DataComponents.CUSTOM_DATA,result,tag->{
            tag.putUUID(SERIAL,id);
            tag.putUUID(HOLDER,p.getUUID());
            tag.putString(PREFIX+"ability","locked");
            if(sewn) {
                tag.putString(PREFIX+"maker",p.getGameProfile().getName());
                tag.putString(PREFIX+"made",LocalDate.now(ZoneOffset.UTC).toString());
            }
        });
        ledger.register(id,p.getUUID(),role(result));
        PartnerLife.met(p,result);
        if(sewn) PartnerLife.award(p,"sewn");
        Patterns.collect(p,result);
        return result;
    }

    static boolean adopt(Player p) {
        var stack=p.getOffhandItem();
        if(!standard(stack)) return false;
        int free=p.getInventory().getFreeSlot();
        if(stack.getCount()>1 && free<0) return false;
        var registered=enroll(p,stack,false);
        if(registered.isEmpty()) return false;
        if(stack.getCount()>1) p.getInventory().setItem(free,stack.copyWithCount(stack.getCount()-1));
        p.setItemInHand(InteractionHand.OFF_HAND,registered);
        p.getInventory().setChanged();
        return true;
    }

    static boolean duplicate(Player p,UUID serial,ItemStack source) {
        var inv=p.getInventory();
        boolean skipped=false;
        for(int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if(stack==source && !skipped) { skipped=true; continue; }
            if(stack.getItem() instanceof PlushItem && serial.equals(id(stack))) return true;
        }
        return serial.equals(id(p.containerMenu.getCarried()));
    }

    static boolean canPlace(ServerLevel world,Player p,ItemStack stack) {
        if(standard(stack)) return true;
        if(!numbered(stack) || p==null || p.isSpectator() || !p.isAlive()) return false;
        var ledger=FabricLedger.get(world);
        var serial=id(stack);
        if(!ledger.matches(stack) || ledger.placed(serial) || duplicate(p,serial,stack)) return false;
        for(var other:world.getServer().getPlayerList().getPlayers())
            if(other!=p && duplicate(other,serial,null)) return false;
        return true;
    }
}
