package dev.bapp.client;

import dev.bapp.SewingCosts;
import net.minecraft.network.chat.Component;

/** Material summary only, until the full tablet directory is available. */
final class DirectoryPage {
    private DirectoryPage() {}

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
