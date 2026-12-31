package dev.bapp;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.BabyEntitySpawnEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Subscribe only for configured, discoverable rules. No partner history or registration required.
 */
final class UnlockSignals {
    private UnlockSignals() {}

    static void register(IEventBus bus) {
        if (VariantUnlocks.listens("trade")) {
            bus.addListener(UnlockSignals::trade);
        }
        if (VariantUnlocks.listens("craft")) {
            bus.addListener(UnlockSignals::craft);
        }
        if (VariantUnlocks.listens("smelt")) {
            bus.addListener(UnlockSignals::smelt);
        }
        if (VariantUnlocks.listens("travel")) {
            bus.addListener(UnlockSignals::travel);
        }
        if (VariantUnlocks.listens("eat") || VariantUnlocks.listens("drink")) {
            bus.addListener(UnlockSignals::finish);
        }
        if (VariantUnlocks.listens("fish")) {
            bus.addListener(EventPriority.LOWEST, UnlockSignals::fish);
        }
        if (VariantUnlocks.listens("tame")) {
            bus.addListener(EventPriority.LOWEST, UnlockSignals::tame);
        }
        if (VariantUnlocks.listens("breed")) {
            bus.addListener(EventPriority.LOWEST, UnlockSignals::breed);
        }
        if (VariantUnlocks.listens("kill")) {
            bus.addListener(EventPriority.LOWEST, UnlockSignals::kill);
        }
        if (VariantUnlocks.listens("mine")) {
            bus.addListener(EventPriority.LOWEST, UnlockSignals::mine);
        }
    }

    private static String item(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static String type(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    static void craft(PlayerEvent.ItemCraftedEvent e) {
        VariantUnlocks.signal(e.getEntity(), "craft", item(e.getCrafting()));
    }

    static void smelt(PlayerEvent.ItemSmeltedEvent e) {
        VariantUnlocks.signal(e.getEntity(), "smelt", item(e.getSmelting()));
    }

    static void trade(TradeWithVillagerEvent e) {
        VariantUnlocks.signal(e.getEntity(), "trade", "");
    }

    static void travel(PlayerEvent.PlayerChangedDimensionEvent e) {
        VariantUnlocks.signal(e.getEntity(), "travel", "");
    }

    static void finish(LivingEntityUseItemEvent.Finish e) {
        if (!(e.getEntity() instanceof Player p)) {
            return;
        }
        var stack = e.getItem();
        UseAnim anim = stack.getUseAnimation();
        if (anim == UseAnim.EAT) {
            VariantUnlocks.signal(p, "eat", item(stack));
        }
        if (anim == UseAnim.DRINK) {
            VariantUnlocks.signal(p, "drink", item(stack));
        }
    }

    static void fish(ItemFishedEvent e) {
        if (!e.isCanceled() && e.getDrops().stream().anyMatch(stack -> !stack.isEmpty())) {
            VariantUnlocks.signal(e.getEntity(), "fish", "");
        }
    }

    static void tame(AnimalTameEvent e) {
        if (!e.isCanceled()) {
            VariantUnlocks.signal(e.getTamer(), "tame", type(e.getAnimal()));
        }
    }

    static void breed(BabyEntitySpawnEvent e) {
        if (!e.isCanceled() && e.getChild() != null) {
            VariantUnlocks.signal(e.getCausedByPlayer(), "breed", type(e.getChild()));
        }
    }

    static void kill(LivingDeathEvent e) {
        if (!e.isCanceled()
                && e.getSource().getEntity() instanceof Player p
                && p != e.getEntity()) {
            VariantUnlocks.signal(p, "kill", type(e.getEntity()));
        }
    }

    static void mine(BlockEvent.BreakEvent e) {
        if (!e.isCanceled()) {
            VariantUnlocks.signal(
                    e.getPlayer(),
                    "mine",
                    BuiltInRegistries.BLOCK.getKey(e.getState().getBlock()).toString());
        }
    }
}
