package dev.bapp;

import dev.bapp.client.SewingPanel;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class SewingScreen extends SewingPanel<SewingMenu> {
    private final List<String> keys = List.copyOf(PartnerBuffs.choices.keySet());

    SewingScreen(SewingMenu menu, Inventory inv, Component title) {
        super(
                menu,
                inv,
                title,
                PartnerBuffs.choices.values().stream()
                        .map(b -> new Buff(b, b.value().getDisplayName()))
                        .toList(),
                PartnerBuffs.COST.first().count(),
                PartnerBuffs.COST.second().count());
    }

    @Override
    protected boolean known(int i) {
        return menu.learned(i) || minecraft.player.isCreative();
    }

    @Override
    protected SewingCosts.Cost cost(int i) {
        return menu.price(RoleLifecycle.designs().get(i));
    }

    @Override
    protected boolean registration() {
        return PartnerSettings.registration();
    }

    @Override
    protected boolean eligible(ItemStack stack) {
        return menu.eligible(stack);
    }

    @Override
    protected boolean charged(ItemStack stack) {
        return PartnerRescue.charged(stack);
    }

    @Override
    protected boolean unlocked(ItemStack stack) {
        return !"locked".equals(PartnerBuffs.choice(stack));
    }

    @Override
    protected int selected(ItemStack stack) {
        return keys.indexOf(PartnerBuffs.choice(stack));
    }

    @Override
    protected int preferred(ItemStack stack) {
        return PartnerBuffs.preferred(stack);
    }

    @Override
    protected Component recommended(ItemStack stack) {
        var buff = PartnerBuffs.choices.get(PartnerBuffs.recommendation(stack));
        return buff == null ? null : buff.value().getDisplayName();
    }

    @Override
    protected int action(Action intent) {
        return switch (intent) {
            case LEARN -> design * 2;
            case MAKE -> partner ? SewingMenu.PARTNER + design : SewingMenu.batch(design, copies);
            case CHARGE -> SewingMenu.CHARGE;
            case APPLY -> SewingMenu.BUFF + effect;
            case DISABLE -> SewingMenu.DISABLE;
            case ADOPT -> SewingMenu.ADOPT;
        };
    }

    @Override
    protected boolean canPay(Action intent) {
        if (intent == Action.ADOPT) {
            return registration()
                    && FabricPartners.standard(menu.getSlot(SewingMenu.OFFHAND).getItem());
        }
        if (minecraft.player.isCreative()) {
            return true;
        }
        var slots = minecraft.player.getInventory().items;
        return switch (intent) {
            case LEARN -> slots.stream().anyMatch(s -> s.is(Bapp.PATTERN));
            case MAKE -> cost(design).pay(slots, false, copies);
            case APPLY -> unlocked(doll()) || PartnerBuffs.COST.pay(slots, false);
            case CHARGE -> slots.stream().anyMatch(s -> s.is(Items.TOTEM_OF_UNDYING));
            default -> true;
        };
    }

    @Override
    protected void preview() {
        if (menu.servicePreview != null && editing) {
            var service = menu.servicePreview;
            menu.servicePreview = null;
            focusCharge = service.charge();
            int i = keys.indexOf(service.effect());
            if (i >= 0) {
                effect = i;
            }
        } else if (menu.preview >= 0) {
            if (!editing) {
                design = menu.preview;
                copies = 1;
                partner = false;
            }
            menu.preview = -1;
        }
    }

    @Override
    protected void extras(GuiGraphics g, int mx, int my) {
        g.fill(6, 137, 52, 214, 0xfff6fbff);
        text(g, PartnerCommands.text("locate.offhand"), 7, 139, 44, 0xff203e60);
        button(
                g,
                8,
                195,
                42,
                PartnerCommands.text("sew.loadPartner"),
                menu.canLoadOffhand(),
                mx,
                my);
        if (hit(8, 195, 42, 17, mx, my) || (doll().isEmpty() && hit(25, 42, 24, 24, mx, my))) {
            tooltip = PartnerCommands.text("sew.loadHint");
        }
        button(g, 8, 175, 42, PartnerCommands.text("sew.adopt"), canPay(Action.ADOPT), mx, my);
        if (hit(8, 175, 42, 17, mx, my)
                || hit(21, 151, 16, 16, mx, my) && !menu.getSlot(SewingMenu.OFFHAND).hasItem()) {
            tooltip =
                    PartnerCommands.text(registration() ? "album.adoptDetails" : "sew.noRegister");
        }
    }

    @Override
    protected boolean extraClick(int x, int y) {
        if (hit(8, 195, 42, 17, x, y)) {
            if (menu.canLoadOffhand()) {
                minecraft.gameMode.handleInventoryMouseClick(
                        menu.containerId,
                        SewingMenu.OFFHAND,
                        0,
                        ClickType.QUICK_MOVE,
                        minecraft.player);
            }
            return true;
        }
        if (!hit(8, 175, 42, 17, x, y)) {
            return false;
        }
        send(Action.ADOPT);
        return true;
    }
}
