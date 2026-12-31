package dev.bapp.mixin;

import dev.bapp.LocationHint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
abstract class SlotHighlight {
    @Inject(method = "renderSlot", at = @At("TAIL"))
    private void bapp$highlight(GuiGraphics g, Slot slot, CallbackInfo ci) {
        if (LocationHint.active(slot)) {
            g.renderOutline(slot.x - 1, slot.y - 1, 18, 18, 0xff16dfea);
        }
    }
}
