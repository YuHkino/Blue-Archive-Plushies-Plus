package dev.bapp.mixin;

import dev.bapp.HeldBuffs;
import dev.bapp.PlushItem;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Inspect the original saved tag before assigning the dev.11 recommendation.
 * New stacks, network copies and deliberately disabled slots must not get a free upgrade. */
@Mixin(ItemStack.class)
abstract class PlushMigrationMixin {
    @Inject(method="parse", at=@At("RETURN"))
    private static void bapp$loadLegacy(HolderLookup.Provider registries, Tag saved,
                                        CallbackInfoReturnable<Optional<ItemStack>> result) {
        ItemStack stack = result.getReturnValue().orElse(null);
        if (stack != null && stack.getItem() instanceof PlushItem && saved instanceof CompoundTag tag)
            HeldBuffs.migrate(stack,tag);
    }
}
