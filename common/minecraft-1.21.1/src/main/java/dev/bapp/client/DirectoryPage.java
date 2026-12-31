package dev.bapp.client;

import static dev.bapp.client.TabletScreen.*;

import dev.bapp.*;
import dev.bapp.TabletRoster.Filter;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

final class DirectoryPage {
    private int familyOffset;

    void resetFamily() {
        familyOffset = 0;
    }

    boolean selectFamily() {
        var related = ui.roster.related();
        if (related.size() > 3 && ui.hit(338, 199, 20, 20)) {
            familyOffset = familyOffset + 2 >= related.size() ? 0 : familyOffset + 2;
            return true;
        }
        for (int i = 0; i < visibleCount(related.size()); i++) {
            if (ui.hit(iconX(i, related.size()) - 2, 199, 20, 20)) {
                ui.jumpTo(related.get(familyOffset + i));
                return true;
            }
        }
        return false;
    }

    private int visibleCount(int count) {
        return Math.min(count > 3 ? 2 : 3, count - familyOffset);
    }

    private int iconX(int index, int count) {
        return (count > 3 ? 317 : 340) - index * 23;
    }

    private final TabletScreen ui;

    DirectoryPage(TabletScreen ui) {
        this.ui = ui;
    }

    void directory(GuiGraphics g) {
        for (var filter : Filter.values()) {
            int x = 8 + 35 * filter.ordinal();
            boolean active = filter == ui.roster.filter();
            g.fill(x, 34, x + 33, 50, active ? INK : ui.hit(x, 34, 33, 16) ? 0xff96e5ff : WHITE);
            if (active) {
                g.fill(x, 48, x + 33, 50, 0xff4aeaff);
            }
            ui.label(
                    g,
                    tr(filter.name().toLowerCase(Locale.ROOT)),
                    x + 2,
                    38,
                    29,
                    active ? WHITE : INK);
        }
        var cards = ui.roster.cards();
        for (int i = 0; i < cards.size(); i++) {
            String id = cards.get(i);
            int x = 8 + i % 4 * 44, y = 55 + i / 4 * 48;
            boolean selected = id.equals(ui.roster.selected()) && !ui.help;
            boolean hot = ui.hit(x, y, 42, 45), owned = ui.progress.collected().contains(id);
            g.fill(x, y + 2, x + 42, y + 46, 0xffb3cddd);
            g.fill(x, y, x + 42, y + 45, selected ? 0xff0da6db : hot ? 0xff5adffa : WHITE);
            g.fill(x + 2, y + 2, x + 40, y + 32, owned ? 0xffe4f8ff : 0xffedf0f6);
            g.fill(x + 2, y + 2, x + 5, y + 14, 0xff000000 | Bapp.COLORS.get(id));
            if (!ui.roster.base(id).equals(id)) {
                g.fill(x + 33, y + 2, x + 40, y + 10, 0xffffd551);
                ui.label(g, literal("V"), x + 33, y + 2, 7, INK);
            }
            if (owned) {
                g.fill(x + 3, y + 25, x + 10, y + 32, 0xff0da996);
                g.fill(x + 5, y + 28, x + 7, y + 30, WHITE);
                g.fill(x + 7, y + 26, x + 9, y + 28, WHITE);
            }
            if (ui.favorites.contains(id)) {
                g.fill(x + 34, y + 26, x + 39, y + 31, 0xffffad16);
            }
            ui.doll(g, id, x + 21, y + 17, 27, 0);
            ui.label(g, ui.name(id), x + 2, y + 34, 38, selected ? WHITE : INK);
            if (hot) {
                ui.tip = ui.preview(id).getHoverName();
            }
        }
        ui.label(
                g,
                literal((ui.roster.page() + 1) + "  /  " + ui.roster.pages()),
                45,
                208,
                100,
                INK);
    }

    void detail(GuiGraphics g, String id) {
        boolean learned = ui.progress.learned().contains(id),
                owned = ui.progress.collected().contains(id);
        boolean variant = !ui.roster.base(id).equals(id);
        ui.label(g, ui.name(id), 196, 39, 87, INK);
        ui.cardButton(g, 286, 35, 71, tr("file.open"), true);
        ui.doll(g, id, 232, 89, 60, ui.yaw);
        if (ui.hit(192, 52, 78, 74) && !ui.dragging) {
            ui.tip = tr("drag");
        }
        g.fill(272, 57, 357, 72, owned ? 0xff128d89 : 0xff53718c);
        ui.label(g, tr(owned ? "owned" : "missing"), 274, 61, 81, WHITE);
        ui.label(g, tr(learned ? "learned" : "locked"), 272, 79, 85, INK);
        var buff = TabletPlatform.effect(id);
        g.blit(273, 96, 0, 17, 17, Minecraft.getInstance().getMobEffectTextures().get(buff));
        ui.label(g, buff.value().getDisplayName(), 293, 101, 63, BLUE);
        if (ui.hit(272, 93, 85, 25)) {
            ui.tip =
                    Component.translatable(
                            Bapp.ID + ".sew.recommend", buff.value().getDisplayName());
        }
        ui.label(g, Component.translatable(Bapp.ID + ".guide"), 201, 131, 92, WHITE);
        ui.label(
                g,
                tr(variant ? "variant" : "normal"),
                295,
                131,
                64,
                variant ? 0xffffde66 : 0xff84ebff);
        var hint =
                TabletPlatform.special(id)
                        ? TabletPlatform.hint(id)
                        : tr(learned ? "repeat" : "learn");
        ui.paragraph(g, hint, 197, 148, 161, 46);
        if (ui.hit(197, 148, 161, 46)) {
            ui.tip = hint;
        }
        g.renderItem(ui.station, 195, 201);
        var cost = TabletPlatform.cost(id);
        long tick = Minecraft.getInstance().player.tickCount;
        for (int i = 0; cost != null && i < 2; i++) {
            var need = cost.needs().get(i);
            g.renderItem(need.sample(tick), 219 + i * 35, 201);
            ui.label(g, literal("x" + need.count()), 235 + i * 35, 206, 16, INK);
        }
        if (ui.hit(194, 198, 21, 22)) {
            ui.tip = tr("help");
        }
        if (ui.hit(217, 198, 71, 22)) {
            ui.tip = costLabel(cost, tick);
        }
        var family = ui.roster.related();
        if (family.size() > 3) {
            ui.cardButton(g, 338, 199, 20, literal(">"), false);
        }
        for (int i = 0; i < visibleCount(family.size()); i++) {
            int x = iconX(i, family.size());
            var relative = family.get(familyOffset + i);
            g.fill(x - 2, 199, x + 18, 219, ui.hit(x - 2, 199, 20, 20) ? 0xff83e3ff : 0xffdef1fc);
            ui.doll(g, relative, x + 8, 209, 16, 0);
            if (ui.hit(x - 2, 199, 20, 20)) {
                ui.tip = tr("related", ui.name(relative));
            }
        }
    }

    void guide(GuiGraphics g) {
        g.fill(191, 52, 363, 220, WHITE);
        ui.label(g, tr("help"), 195, 39, 147, INK);
        ui.label(g, literal("x"), 343, 39, 16, BLUE);
        ItemStack[] icons = {ui.station, ui.pattern, ui.wool, new ItemStack(Items.JUKEBOX)};
        String[] notes = {"station", "paper", "cost", "music"};
        for (int i = 0; i < 4; i++) {
            int y = 54 + i * 41;
            g.fill(195, y, 358, y + 39, i % 2 == 0 ? 0xffe6f6ff : 0xfff3f8fc);
            g.renderItem(icons[i], 198, y + 11);
            Component description;
            if (i == 2 && ui.roster.selected() != null) {
                description =
                        costLabel(
                                TabletPlatform.cost(ui.roster.selected()),
                                Minecraft.getInstance().player.tickCount);
            } else {
                description = tr(notes[i]);
            }
            ui.paragraph(g, description, 218, y + 3, 137, 34);
        }
    }

    private static Component costLabel(SewingCosts.Cost cost, long ticks) {
        return cost == null ? Component.literal("—") : costLabel(cost, ticks, 1);
    }

    static Component costLabel(SewingCosts.Cost cost, long ticks, int copies) {
        var text = Component.empty();
        for (var need : cost.needs()) {
            if (!text.getSiblings().isEmpty()) {
                text.append(" + ");
            }
            text.append(need.sample(ticks).getHoverName()).append(" ×" + need.count() * copies);
            int n = need.options().size();
            if (n > 1) {
                text.append(" (" + (Math.floorMod(ticks / 24, n) + 1) + "/" + n + ")");
            }
        }
        return text;
    }
}
