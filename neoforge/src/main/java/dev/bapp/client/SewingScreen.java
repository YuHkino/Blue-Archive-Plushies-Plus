package dev.bapp.client;

import dev.bapp.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class SewingScreen extends SewingPanel<SewingMenu> {
    SewingScreen(SewingMenu menu, Inventory inv, Component title) {
        super(
                menu,
                inv,
                title,
                menu.effects.stream().map(b -> new Buff(b.effect(), b.label())).toList(),
                SewingRecipes.Kind.UPGRADE.materialCount,
                SewingRecipes.Kind.UPGRADE.stringCount);
    }

    @Override
    protected boolean known(int i) {
        return menu.known(i);
    }

    @Override
    protected SewingCosts.Cost cost(int i) {
        return menu.cost(i);
    }

    @Override
    protected boolean registration() {
        return CompanionEvents.registrationAllowed();
    }

    @Override
    protected boolean eligible(ItemStack stack) {
        return DollKind.upgradeable(stack);
    }

    @Override
    protected boolean charged(ItemStack stack) {
        return Rescue.charged(stack);
    }

    @Override
    protected boolean unlocked(ItemStack stack) {
        return HeldBuffs.unlocked(stack);
    }

    @Override
    protected int selected(ItemStack stack) {
        var buff = HeldBuffs.forStack(stack);
        return buff == null ? -1 : menu.effects.indexOf(buff);
    }

    @Override
    protected Component recommended(ItemStack stack) {
        var buff = HeldBuffs.recommended(stack);
        return buff == null ? null : buff.label();
    }

    @Override
    protected int preferred(ItemStack stack) {
        var buff = HeldBuffs.forStack(stack);
        return menu.effects.indexOf(buff == null ? HeldBuffs.recommended(stack) : buff);
    }

    @Override
    protected int action(Action intent) {
        return switch (intent) {
            case LEARN -> SewingMenu.LEARN + design;
            case MAKE -> SewingMenu.production(design, copies, partner);
            case CHARGE -> SewingMenu.CHARGE;
            case APPLY -> SewingMenu.INSTALL + effect;
            case DISABLE -> SewingMenu.DISABLE;
            case ADOPT -> -1;
        };
    }

    @Override
    protected boolean canPay(Action intent) {
        return intent == Action.DISABLE || menu.canPay(action(intent));
    }

    @Override
    protected void preview() {
        var selection = menu.takePreview();
        if (selection != null) {
            if (!editing && selection.design() >= 0) {
                design = selection.design();
            }
            if (editing && selection.effect() >= 0) {
                effect = selection.effect();
            }
        }
    }
}
