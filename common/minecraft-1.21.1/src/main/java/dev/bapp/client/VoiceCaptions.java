package dev.bapp.client;

import dev.bapp.StudentCatalog;
import dev.bapp.TabletAccess;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** One local world voice. Auditions use the transcript inside the tablet instead. */
final class VoiceCaptions {
    private static StudentCatalog.Line line;
    private static SoundInstance sound;
    private static String language;
    private static int width;
    private static List<FormattedCharSequence> lines = List.of();

    static void clear() {
        sound = null;
        line = null;
        language = null;
        lines = List.of();
    }

    static void start(String role, String clip, SoundInstance instance) {
        clear();
        if (!Feedback.captionsEnabled()) {
            return;
        }
        for (var candidate : StudentResources.lines(role, TabletAccess.base(role), true)) {
            if (candidate.sound().equals(clip) && !candidate.captions().isEmpty()) {
                line = candidate;
                sound = instance;
                return;
            }
        }
    }

    static void tick(Minecraft mc) {
        if (sound != null
                && (!Feedback.captionsEnabled()
                        || !Feedback.audible()
                        || !mc.getSoundManager().isActive(sound))) {
            clear();
        }
    }

    static void render(GuiGraphics g) {
        if (sound == null) {
            return;
        }
        var mc = Minecraft.getInstance();
        if (mc.player == null
                || mc.options.hideGui
                || mc.screen != null
                || !Feedback.captionsEnabled()
                || !Feedback.audible()
                || !mc.getSoundManager().isActive(sound)) {
            return;
        }
        String locale = mc.getLanguageManager().getSelected();
        int available = Math.clamp(g.guiWidth() - 24, 1, 340);
        if (width != available || !locale.equals(language)) {
            language = locale;
            width = available;
            String text = line.captions().get(locale);
            lines =
                    text == null || text.isBlank()
                            ? List.of()
                            : mc.font.split(Component.literal(text), width);
        }
        int y = Math.max(6, g.guiHeight() - 68 - lines.size() * 11);
        for (var row : lines) {
            int w = mc.font.width(row);
            int x = (g.guiWidth() - w) / 2;
            g.fill(x - 4, y - 1, x + w + 4, y + 10, 0xb0112338);
            g.drawString(mc.font, row, x, y, 0xffffffff, false);
            y += 11;
        }
    }
}
