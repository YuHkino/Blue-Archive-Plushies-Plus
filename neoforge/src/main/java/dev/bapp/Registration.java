package dev.bapp;

import java.util.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Short-lived tablet offer, not a serial. Nothing is written to a standard doll. */
final class Registration {
    private record Offer(String token,ItemStack source,long deadline) {}
    private static final Map<Player,Offer> offers=new WeakHashMap<>();
    private Registration() {}

    static String preview(Player player) {
        offers.remove(player);
        var stack=player.getOffhandItem();
        if(!DollKind.standard(stack)) return Objects.toString(Companions.id(stack),"");
        if(!CompanionEvents.registrationAllowed()) return "";
        String token="+"+UUID.randomUUID().toString().replace("-","");
        offers.put(player,new Offer(token,stack.copy(),player.level().getGameTime()+1200));
        return token;
    }

    static boolean confirm(Player player,String token) {
        var offer=offers.remove(player);
        var source=player.getOffhandItem();
        if(offer==null || !offer.token.equals(token) || player.level().getGameTime()>offer.deadline
                || !CompanionEvents.registrationAllowed() || !DollKind.standard(source)
                || !ItemStack.matches(source,offer.source) || source.getCount()>source.getMaxStackSize()
                || !player.containerMenu.getCarried().isEmpty()) return false;
        if(source.getCount()==1) return Companions.adopt(player,source);
        var inventory=player.getInventory();
        int free=inventory.getFreeSlot();
        if(free<0) return false;
        var single=source.copyWithCount(1);
        if(!Companions.adopt(player,single)) return false;
        source.shrink(1);
        inventory.setItem(free,single);
        inventory.setChanged();
        return true;
    }
}
