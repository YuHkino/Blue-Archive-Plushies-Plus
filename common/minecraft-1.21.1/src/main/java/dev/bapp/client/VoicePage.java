package dev.bapp.client;

import static dev.bapp.client.TabletScreen.*;

import dev.bapp.*;
import dev.bapp.StudentCatalog.Line;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class VoicePage {
    private static final int ROWS = 5;
    private final TabletScreen ui;
    private List<Line> all = List.of(), visible = List.of();
    private List<String> categories = List.of();
    private final Map<String, Integer> numbers = new HashMap<>();
    private int group, index;
    private boolean owned, loaded, missing;
    private String id;

    VoicePage(TabletScreen ui) {
        this.ui = ui;
    }

    void reset(String id, boolean collected) {
        Feedback.stopPreview();
        this.id = id;
        owned = collected;
        loaded = false;
        missing = false;
        numbers.clear();
        all = visible = List.of();
        categories = List.of();
        group = index = 0;
    }

    private void load() {
        if (loaded || !owned) {
            return;
        }
        loaded = true;
        all = StudentResources.lines(id, ui.roster.base(id), true);
        var counts = new LinkedHashMap<String, Integer>();
        for (var line : all) {
            numbers.put(line.id(), counts.merge(line.category(), 1, Integer::sum));
        }
        categories = new ArrayList<>(counts.keySet());
        visible = all;
    }

    private static Component category(String key) {
        return StudentCatalog.ACTIONS.contains(key)
                ? tr("file." + key)
                : Component.translatable(key);
    }

    private void filter(int step) {
        Feedback.stopPreview();
        missing = false;
        index = 0;
        group = Math.floorMod(group + step, categories.size() + 1);
        visible =
                group == 0
                        ? all
                        : all.stream()
                                .filter(l -> l.category().equals(categories.get(group - 1)))
                                .toList();
    }

    private void play(int next) {
        if (visible.isEmpty()) {
            return;
        }
        index = Math.floorMod(next, visible.size());
        missing = !TabletPlatform.audition(visible.get(index)) && Feedback.audible();
    }

    void toggle() {
        if (Feedback.previewing()) {
            Feedback.stopPreview();
        } else {
            play(index);
        }
    }

    void turn(int delta) {
        if (visible.isEmpty()) {
            return;
        }
        int next = Math.floorMod(index / ROWS + delta, (visible.size() + ROWS - 1) / ROWS);
        if (index / ROWS == next) {
            return;
        }
        Feedback.stopPreview();
        index = next * ROWS;
        missing = false;
    }

    void draw(GuiGraphics g) {
        load();
        if (visible.isEmpty()) {
            ui.paragraph(g, tr(owned ? "file.silent" : "file.locked"), 155, 92, 194, 72, true);
            return;
        }
        ui.cardButton(g, 146, 39, 21, literal("‹"), false);
        ui.cardButton(
                g,
                170,
                39,
                126,
                group == 0 ? tr("file.all") : category(categories.get(group - 1)),
                true);
        ui.cardButton(g, 299, 39, 21, literal("›"), false);
        int page = index / ROWS;
        ui.label(
                g,
                literal((page + 1) + " / " + ((visible.size() + ROWS - 1) / ROWS)),
                322,
                43,
                36,
                BLUE);
        boolean playing = Feedback.previewing();
        for (int i = 0; i < ROWS && i + page * ROWS < visible.size(); i++) {
            int pos = i + page * ROWS, y = 61 + i * 19;
            var row = visible.get(pos);
            boolean active = pos == index;
            g.fill(
                    146,
                    y,
                    358,
                    y + 17,
                    active ? 0xffbaf5f3 : ui.hit(146, y, 212, 17) ? 0xffd7ebfa : 0xffecf6fc);
            if (active) {
                g.fill(146, y, 149, y + 17, 0xff16bdc5);
            }
            if (active && playing) {
                g.fill(155, y + 5, 162, y + 12, INK);
                ui.label(g, tr("file.playing"), 298, y + 4, 56, BLUE);
            } else {
                for (int j = 0; j < 6; j++) {
                    g.fill(155 + j, y + 3 + j, 156 + j, y + 14 - j, BLUE);
                }
            }
            Component name =
                    row.title().isEmpty()
                            ? category(row.category()).copy().append("  " + numbers.get(row.id()))
                            : Component.translatable(row.title());
            ui.label(g, name, 171, y + 4, 124, INK, 0);
        }
        var line = visible.get(index);
        String locale = Minecraft.getInstance().getLanguageManager().getSelected();
        String translation = line.captions().get(locale);
        g.fill(146, 159, 358, 198, 0xffe3f6fe);
        ui.paragraph(
                g,
                translation == null ? tr("file.untranslated") : literal(translation),
                151,
                162,
                202,
                33,
                true);
        ui.cardButton(g, 146, 201, 67, tr("file.before"), false);
        String action =
                !Feedback.audible() ? "muted" : missing ? "unavailable" : playing ? "stop" : "play";
        ui.cardButton(g, 216, 201, 72, tr("file." + action), true);
        ui.cardButton(g, 291, 201, 67, tr("file.after"), false);
    }

    void click() {
        if (visible.isEmpty()) {
            return;
        }
        if (ui.hit(146, 39, 21, 17)) {
            filter(-1);
        } else if (ui.hit(170, 39, 150, 17)) {
            filter(1);
        } else if (ui.hit(322, 39, 36, 17)) {
            turn(1);
        } else if (ui.hit(146, 201, 67, 17)) {
            play(index - 1);
        } else if (ui.hit(291, 201, 67, 17)) {
            play(index + 1);
        } else if (ui.hit(216, 201, 72, 17)) {
            toggle();
        } else if (ui.hit(146, 61, 212, ROWS * 19)) {
            int next = index / ROWS * ROWS + (ui.my - 61) / 19;
            if (next == index) {
                toggle();
            } else if (next < visible.size()) {
                play(next);
            }
        }
    }
}
