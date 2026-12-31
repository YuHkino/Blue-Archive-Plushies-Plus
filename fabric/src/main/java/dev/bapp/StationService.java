package dev.bapp;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Client preview only. No minted serials, inventory edits or payments. */
record StationService(String effect) {
    static final StationService CHARGE = new StationService("");

    static List<StationService> buffs() {
        return PartnerBuffs.choices.keySet().stream().map(StationService::new).toList();
    }

    boolean charge() {
        return effect.isEmpty();
    }

    String path() {
        return charge() ? "charge/totem" : "upgrade/" + effect;
    }

    Component label() {
        return charge()
                ? PartnerCommands.text("sew.ready")
                : PartnerBuffs.choices.get(effect).value().getDisplayName();
    }

    Component hint() {
        return charge()
                ? PartnerCommands.text("viewer.guardian")
                : PartnerCommands.text("viewer.choice", label());
    }

    List<ItemStack> inputs() {
        return RoleLifecycle.designs().stream()
                .map(id -> new ItemStack(Bapp.PLUSHIES.get(id)))
                .toList();
    }

    List<ItemStack> outputs() {
        var results = inputs();
        for (var stack : results) {
            stack.set(
                    DataComponents.CUSTOM_NAME,
                    stack.getHoverName().copy().append(" · ").append(label()));
        }
        return results;
    }

    List<ItemStack> materials() {
        if (charge()) {
            return List.of(new ItemStack(Items.TOTEM_OF_UNDYING));
        }
        return PartnerBuffs.COST.needs().stream()
                .map(need -> need.sample(0).copyWithCount(need.count()))
                .toList();
    }

    record Plan(int slot, String error) {}

    Plan plan(SewingMenu menu, Player player) {
        if (!menu.getCarried().isEmpty()) {
            return new Plan(-1, "viewer.cursor");
        }
        var stack = menu.doll();
        int move = -1;
        if (stack.isEmpty()) {
            for (int i = 1; i < menu.slots.size(); i++) {
                var candidate = menu.getSlot(i).getItem();
                if (!menu.eligible(candidate)) {
                    continue;
                }
                if (move >= 0) {
                    return new Plan(-1, "viewer.choose");
                }
                move = i;
                stack = candidate;
            }
        }
        return new Plan(move, error(player, stack));
    }

    String error(Player p, ItemStack stack) {
        if (!FabricPartners.numbered(stack)) {
            return "viewer.insert";
        }
        if (!p.getUUID().equals(CompanionIdentity.read(stack, CompanionIdentity.HOLDER))) {
            return "fabric.owner";
        }
        if (charge()) {
            return PartnerRescue.charged(stack) ? "viewer.charged" : null;
        }
        if (!PartnerBuffs.choices.containsKey(effect)) {
            return "fabric.preview";
        }
        return PartnerBuffs.choice(stack).equals(effect) ? "viewer.active" : null;
    }
}
