package dev.bapp.client;

import dev.bapp.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The UI sends only a choice. Payment, pattern unlocks and stack changes are server-owned. */
public abstract class SewingPanel<M extends AbstractContainerMenu>
        extends AbstractContainerScreen<M> {
    private static final int INK = 0xff203e60,
            BLUE = 0xff146cbc,
            AQUA = 0xff5fe3f3,
            PAPER = 0xfff6fbff;
    private static final int PAGE = SewingGrid.PAGE;

    protected enum Action {
        LEARN,
        MAKE,
        APPLY,
        CHARGE,
        DISABLE,
        ADOPT
    }

    protected record Buff(Holder<MobEffect> effect, Component label) {
        public Buff {}
    }

    protected final List<Buff> effects;
    protected int design, effect;
    protected boolean editing, partner, focusCharge;
    protected int copies = 1;

    protected final ItemStack doll() {
        return menu.getSlot(0).getItem();
    }

    protected abstract boolean known(int index);

    protected abstract SewingCosts.Cost cost(int index);

    protected abstract boolean registration();

    protected abstract boolean eligible(ItemStack stack);

    protected abstract boolean charged(ItemStack stack);

    protected abstract boolean unlocked(ItemStack stack);

    protected abstract int preferred(ItemStack stack);

    protected abstract int selected(ItemStack stack);

    protected abstract Component recommended(ItemStack stack);

    protected abstract int action(Action action);

    protected abstract boolean canPay(Action action);

    protected abstract void preview();

    protected void extras(GuiGraphics g, int mx, int my) {}

    protected boolean extraClick(int x, int y) {
        return false;
    }

    protected final void send(Action intent) {
        int id = action(intent);
        if (id >= 0 && canPay(intent)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private boolean special(int index) {
        return TabletPlatform.special(RoleLifecycle.designs().get(index));
    }

    private Action primary() {
        return editing ? Action.APPLY : known(design) ? Action.MAKE : Action.LEARN;
    }

    private final List<ItemStack> previews;
    private final int shards, threads;
    private final ItemStack shard = new ItemStack(Items.AMETHYST_SHARD),
            string = new ItemStack(Items.STRING);

    private void ingredient(GuiGraphics g, ItemStack icon, int need, int x, int mx, int my) {
        int have = 0;
        for (var stack : minecraft.player.getInventory().items) {
            if (stack.is(icon.getItem())) {
                have += stack.getCount();
            }
        }
        ingredient(g, icon, need, have, x, mx, my);
    }

    private void ingredient(
            GuiGraphics g, ItemStack icon, int need, int have, int x, int mx, int my) {
        boolean enough = have >= need;
        g.fill(x, 107, x + 55, 129, enough ? 0xffd7f8ee : 0xffffe2dd);
        g.renderItem(icon, x + 3, 110);
        text(
                g,
                Component.literal(have + " / " + need),
                x + 20,
                114,
                33,
                enough ? 0xff096650 : 0xffa22726);
        if (hit(x, 107, 55, 22, mx, my)) {
            tooltip = tr("count", icon.getHoverName(), have, need);
        }
    }

    private void click() {
        minecraft
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
    }

    private ItemStack previous = ItemStack.EMPTY;
    protected Component tooltip;

    protected SewingPanel(
            M menu, Inventory inv, Component title, List<Buff> effects, int shards, int threads) {
        super(menu, inv, title);
        this.effects = effects;
        this.shards = shards;
        this.threads = threads;
        imageWidth = 274;
        imageHeight = 222;
        previews = RoleLifecycle.designs().stream().map(TabletAccess::preview).toList();
    }

    private static Component tr(String suffix, Object... args) {
        return Component.translatable(Bapp.ID + ".sew." + suffix, args);
    }

    private void updateMode() {
        var stack = doll();
        editing = eligible(stack);
        if (!registration()) {
            partner = false;
        }
        if (!ItemStack.matches(stack, previous)) {
            previous = stack.copy();
            focusCharge = false;
            if (editing) {
                effect = Math.max(0, preferred(stack));
            }
        }
        preview();
    }

    protected final void text(GuiGraphics g, Component label, int x, int y, int width, int color) {
        float scale = Math.min(1f, width / (float) Math.max(1, font.width(label)));
        g.pose().pushPose();
        g.pose().translate(x + (width - font.width(label) * scale) / 2, y + (1 - scale) * 4, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popPose();
    }

    protected final boolean hit(int x, int y, int w, int h, int mx, int my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    protected final void button(
            GuiGraphics g, int x, int y, int w, Component title, boolean enabled, int mx, int my) {
        boolean hot = hit(x, y, w, 17, mx, my);
        g.fill(x, y, x + w, y + 17, enabled ? (hot ? 0xff0089b9 : BLUE) : 0xffd6e4ed);
        text(g, title, x + 3, y + 4, w - 6, enabled ? 0xffffffff : 0xff54718b);
    }

    private int gridIndex(int x, int y) {
        if (!editing) {
            return SewingGrid.cell(x - 82, y - 43, design / PAGE, previews.size());
        }
        if (!hit(82, 43, 182, 44, x, y)) {
            return -1;
        }
        int index = (y - 43) / 22 * 7 + (x - 82) / 26;
        return index < effects.size() ? index : -1;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!editing
                && vertical != 0
                && hit(75, 24, 193, 108, (int) x - leftPos, (int) y - topPos)) {
            int page =
                    Math.clamp(
                            design / PAGE + (vertical < 0 ? 1 : -1),
                            0,
                            SewingGrid.lastPage(previews.size()));
            if (page != design / PAGE) {
                design = page * PAGE;
            }
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private boolean canApply() {
        if (!editing && !doll().isEmpty()) {
            return false;
        }
        return editing ? effect != selected(doll()) : known(design) || !special(design);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        updateMode();
        tooltip = null;
        int mx = mouseX - leftPos, my = mouseY - topPos;
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        renderFrame(g);
        var doll = doll();
        int active = editing ? selected(doll) : -1;
        renderWorkArea(g, doll, active, mx, my);
        renderChoiceGrid(g, active, mx, my);
        renderCostAndAction(g, doll, mx, my);
        extras(g, mx, my);
        for (var slot : menu.slots) {
            if (slot.index == 0) {
                continue;
            }
            g.fill(slot.x - 1, slot.y - 1, slot.x + 16, slot.y + 16, 0xffb7cfe2);
            g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, PAPER);
        }
        g.pose().popPose();
    }

    private void renderFrame(GuiGraphics g) {
        g.fill(-2, -2, 276, 224, 0xb010253e);
        g.fill(0, 0, 274, 222, 0xffe3f0fa);
        g.fill(0, 0, 274, 20, INK);
        g.fill(0, 0, 5, 20, AQUA);
        for (int i = 0; i < 3; i++) {
            for (int row = 0; row < 20; row++) {
                int x = 130 + i * 7 - row / 2;
                g.fill(x, row, x + 4, row + 1, i == 2 ? AQUA : 0xff3284bf);
            }
        }
        text(g, title, 7, 6, 108, 0xffffffff);
        text(g, tr(editing ? "upgrade" : "designs"), 158, 6, 109, AQUA);
        g.fill(6, 24, 70, 132, PAPER);
        g.fill(75, 24, 268, 132, PAPER);
        text(g, tr("slot"), 8, 29, 60, INK);
        g.fill(25, 42, 49, 66, 0xff45bdd8);
        g.fill(26, 43, 48, 65, 0xffc3e5f5);
    }

    private void renderWorkArea(GuiGraphics g, ItemStack doll, int active, int mx, int my) {
        if (editing) {
            boolean charged = charged(doll);
            text(g, tr(charged ? "ready" : "empty"), 8, 74, 58, charged ? BLUE : INK);
            button(g, 9, 87, 56, tr("charge"), !charged && canPay(Action.CHARGE), mx, my);
            button(g, 9, 110, 56, tr("remove"), active >= 0, mx, my);
            if (hit(9, 87, 56, 17, mx, my)) {
                tooltip = tr("fuel");
            }
            if (hit(9, 110, 56, 17, mx, my)) {
                tooltip = tr("freeSwitch");
            }
            var hint = recommended(doll);
            if (hint != null) {
                text(g, tr("recommend", hint), 80, 29, 182, BLUE);
            }
            if (focusCharge) {
                g.renderOutline(8, 86, 58, 19, AQUA);
            }
        } else {
            if (!doll.isEmpty()) {
                text(g, tr("take"), 8, 84, 60, BLUE);
            } else {
                boolean enabled = registration();
                button(g, 9, 72, 56, tr(partner ? "partner" : "plain"), enabled, mx, my);
                if (hit(9, 72, 56, 17, mx, my)) {
                    tooltip = tr(enabled ? "partnerHint" : "noRegister");
                }
                button(g, 9, 99, 16, Component.literal("-"), copies > 1, mx, my);
                text(g, Component.literal("" + copies), 26, 103, 22, INK);
                button(g, 49, 99, 16, Component.literal("+"), !partner && copies < 16, mx, my);
            }
            button(g, 81, 25, 20, Component.literal("<"), design >= PAGE, mx, my);
            button(
                    g,
                    242,
                    25,
                    20,
                    Component.literal(">"),
                    (design / PAGE + 1) * PAGE < previews.size(),
                    mx,
                    my);
            text(
                    g,
                    tr("page", design / PAGE + 1, (previews.size() + PAGE - 1) / PAGE),
                    104,
                    29,
                    136,
                    INK);
        }
    }

    private void renderChoiceGrid(GuiGraphics g, int active, int mx, int my) {
        int hot = gridIndex(mx, my), cols = editing ? 7 : 9, step = editing ? 26 : 20;
        int start = editing ? 0 : design / PAGE * PAGE;
        for (int cell = 0; cell < cols * 2; cell++) {
            int i = start + cell;
            if (i >= (editing ? effects.size() : previews.size())) {
                break;
            }
            int x = 82 + cell % cols * step, y = 43 + cell / cols * 22;
            boolean selected = i == (editing ? effect : design);
            boolean owned = editing ? i == active : known(i);
            g.fill(
                    x,
                    y,
                    x + step - 1,
                    y + 21,
                    selected ? BLUE : i == hot ? 0xff39bddd : 0xffcfdfec);
            g.fill(
                    x + 1,
                    y + 1,
                    x + step - 2,
                    y + 20,
                    selected ? 0xffc2edff : owned ? 0xffeefbfa : 0xffe5edf6);
            if (editing) {
                var buff = effects.get(i);
                g.blit(
                        x + 4,
                        y + 2,
                        0,
                        17,
                        17,
                        minecraft.getMobEffectTextures().get(buff.effect()));
                if (hot == i) {
                    tooltip = buff.label();
                }
            } else {
                g.renderItem(previews.get(i), x + 1, y + 2);
                if (hot == i) {
                    tooltip = previews.get(i).getHoverName();
                }
            }
            if (owned) {
                g.fill(x + 2, y + 18, x + step - 3, y + 20, 0xff13bd9b);
            }
        }
    }

    private void renderCostAndAction(GuiGraphics g, ItemStack doll, int mx, int my) {
        Component label =
                editing ? effects.get(effect).label() : previews.get(design).getHoverName();
        text(g, label, 80, 92, 182, INK);
        Component cost;
        if (editing) {
            cost = tr(unlocked(doll) ? "freeSwitch" : "upgradeCost");
        } else if (known(design)) {
            cost = DirectoryPage.costLabel(cost(design), minecraft.player.tickCount, copies);
        } else if (special(design)) {
            cost = TabletPlatform.hint(RoleLifecycle.designs().get(design));
        } else {
            cost = tr("patternCost");
        }
        if (minecraft.player.isCreative()) {
            cost = tr("creative");
        }
        boolean purchase = editing && !minecraft.player.isCreative() && !unlocked(doll);
        if (purchase) {
            ingredient(g, shard, shards, 81, mx, my);
            ingredient(g, string, threads, 140, mx, my);
        } else if (!editing && known(design) && !minecraft.player.isCreative()) {
            var recipe = cost(design);
            int x = 81;
            for (var need : recipe.needs()) {
                int have =
                        minecraft.player.getInventory().items.stream()
                                .filter(s -> !s.isEmpty() && need.options().contains(s.getItem()))
                                .mapToInt(ItemStack::getCount)
                                .sum();
                ingredient(
                        g,
                        need.sample(minecraft.player.tickCount),
                        need.count() * copies,
                        have,
                        x,
                        mx,
                        my);
                x += 59;
            }
        } else {
            text(g, cost, 80, 114, 119, INK);
            if (hit(80, 106, 119, 24, mx, my)) {
                tooltip = cost;
            }
        }
        if (hit(202, 110, 60, 17, mx, my)) {
            tooltip = cost;
        }
        boolean paid = canPay(primary());
        String actionLabel =
                editing
                        ? (canApply() ? (purchase ? "unlock" : "apply") : "applied")
                        : (known(design) ? "make" : special(design) ? "special" : "learn");
        button(
                g,
                202,
                110,
                60,
                tr(canApply() && !paid ? "short" : actionLabel),
                canApply() && paid,
                mx,
                my);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int x, int y) {}

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        if (tooltip != null && menu.getCarried().isEmpty()) {
            g.renderTooltip(font, tooltip, x, y);
        } else {
            renderTooltip(g, x, y);
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int key) {
        updateMode();
        int mx = (int) x - leftPos, my = (int) y - topPos;
        if (key == 0 && menu.getCarried().isEmpty()) {
            if (extraClick(mx, my)) {
                return true;
            }
            if (!editing && doll().isEmpty()) {
                if (hit(9, 72, 56, 17, mx, my) && registration()) {
                    partner = !partner;
                    copies = 1;
                    click();
                    return true;
                }
                if (!partner && (hit(9, 99, 16, 17, mx, my) || hit(49, 99, 16, 17, mx, my))) {
                    copies = Math.clamp(copies + (mx < 26 ? -1 : 1), 1, 16);
                    click();
                    return true;
                }
            }
            int i = gridIndex(mx, my);
            if (i >= 0) {
                if (editing) {
                    effect = i;
                    focusCharge = false;
                } else {
                    design = i;
                }
                click();
                return true;
            }
            if (!editing && hit(81, 25, 20, 17, mx, my) && design >= PAGE) {
                click();
                design = (design / PAGE - 1) * PAGE;
                return true;
            }
            if (!editing
                    && hit(242, 25, 20, 17, mx, my)
                    && (design / PAGE + 1) * PAGE < previews.size()) {
                click();
                design = (design / PAGE + 1) * PAGE;
                return true;
            }
            if (hit(202, 110, 60, 17, mx, my) && canApply()) {
                send(primary());
                return true;
            }
            if (editing && hit(9, 87, 56, 17, mx, my) && !charged(doll())) {
                send(Action.CHARGE);
                return true;
            }
            if (editing && hit(9, 110, 56, 17, mx, my) && selected(doll()) >= 0) {
                send(Action.DISABLE);
                return true;
            }
        }
        return super.mouseClicked(x, y, key);
    }
}
