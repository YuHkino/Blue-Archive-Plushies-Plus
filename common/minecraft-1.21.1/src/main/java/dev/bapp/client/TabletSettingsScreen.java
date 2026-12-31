package dev.bapp.client;

import dev.bapp.*;
import dev.bapp.client.TabletSettingsDefinition.Binding;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Small native controls keep keyboard navigation, narration and language changes intact. */
public final class TabletSettingsScreen extends Screen {
    private record Option(Supplier<Component> label, Runnable change) {}

    private final Screen parent;
    private final List<Option> options = new ArrayList<>();
    private int page;

    TabletSettingsScreen(Screen parent) {
        super(TabletScreen.tr("preferences"));
        this.parent = parent;
        TabletSettingsDefinition.register(this);
    }

    public void add(Supplier<Component> label, Runnable change) {
        options.add(new Option(label, change));
    }

    private Component label(String key) {
        return Component.translatable(Bapp.ID + "." + key);
    }

    public void toggle(String key, Binding<Boolean> binding) {
        var get = binding.get();
        var set = binding.set();
        add(
                () ->
                        label(key)
                                .copy()
                                .append(" · ")
                                .append(
                                        Component.translatable(
                                                get.get() ? "options.on" : "options.off")),
                () -> set.accept(!get.get()));
    }

    public void number(
            String key, Binding<Integer> binding, int min, int max, int step, String unit) {
        var get = binding.get();
        var set = binding.set();
        add(
                () -> label("configuration." + key).copy().append(" · " + get.get() + unit),
                () -> {
                    int value = get.get();
                    set.accept(value >= max ? min : Math.min(max, (value / step + 1) * step));
                });
    }

    public <T extends Enum<T>> void cycle(String key, String prefix, Binding<T> binding) {
        var get = binding.get();
        var set = binding.set();
        add(
                () ->
                        label("configuration." + key)
                                .copy()
                                .append(" · ")
                                .append(label(prefix + get.get().name().toLowerCase(Locale.ROOT))),
                () -> {
                    T current = get.get();
                    T[] values = current.getDeclaringClass().getEnumConstants();
                    set.accept(values[(current.ordinal() + 1) % values.length]);
                });
    }

    @Override
    protected void init() {
        int count = Math.clamp((height - 68) / 22, 1, 8);
        int pages = Math.max(1, (options.size() + count - 1) / count);
        page = Math.clamp(page, 0, pages - 1);
        int w = Math.min(310, width - 16),
                x = (width - w) / 2,
                y = (height - count * 22 - 48) / 2 + 24;
        for (int i = 0; i < count && page * count + i < options.size(); i++) {
            var option = options.get(page * count + i);
            addRenderableWidget(
                    Button.builder(
                                    option.label.get(),
                                    button -> {
                                        option.change.run();
                                        button.setMessage(option.label.get());
                                    })
                            .bounds(x, y + 22 * i, w, 20)
                            .build());
        }
        int bottom = y + count * 22 + 4;
        addRenderableWidget(
                                Button.builder(
                                                Component.literal("<"),
                                                b -> {
                                                    page--;
                                                    rebuildWidgets();
                                                })
                                        .bounds(x, bottom, 35, 20)
                                        .build())
                        .active =
                page > 0;
        addRenderableWidget(
                Button.builder(
                                TabletScreen.tr("back")
                                        .copy()
                                        .append("  " + (page + 1) + " / " + pages),
                                b -> onClose())
                        .bounds(x + 39, bottom, w - 78, 20)
                        .build());
        addRenderableWidget(
                                Button.builder(
                                                Component.literal(">"),
                                                b -> {
                                                    page++;
                                                    rebuildWidgets();
                                                })
                                        .bounds(x + w - 35, bottom, 35, 20)
                                        .build())
                        .active =
                page + 1 < pages;
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        g.drawCenteredString(font, title, width / 2, 9, TabletScreen.WHITE);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
