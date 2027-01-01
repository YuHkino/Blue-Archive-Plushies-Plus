package dev.bapp;

import static dev.bapp.CompanionIdentity.*;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Registration is explicit. Carrying a partner does not grant or transfer ownership. */
final class Partners {
    private Partners() {}

    static UUID id(ItemStack stack) {
        return read(stack, SERIAL);
    }

    static String role(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    static boolean numbered(ItemStack stack) {
        return stack.getItem() instanceof PlushItem
                && stack.getMaxStackSize() == 1
                && CompanionIdentity.numbered(
                        stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                                .getUnsafe(),
                        stack.getCount());
    }

    // Ordinary Forge stacks have no BAPP fields. Never re-mint partial or damaged
    // identities.
    static boolean standard(ItemStack stack) {
        if (!(stack.getItem() instanceof PlushItem)
                || stack.isEmpty()
                || stack.getCount() > stack.getMaxStackSize()) {
            return false;
        }
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        for (String key : tag.getAllKeys()) {
            if (key.startsWith(PREFIX)) {
                if (key.equals(PosePin.ANGLE)
                        && tag.contains(key, 5)
                        && Float.isFinite(tag.getFloat(key))) {
                    continue;
                }
                if (key.equals(Motions.SELECTED)
                        && tag.contains(key, 8)
                        && Motions.catalogue()
                                .wheel()
                                .resolve(role(stack), tag.getString(key))
                                .id()
                                .equals(tag.getString(key))) {
                    continue;
                }
                if (key.equals(PREFIX + "plain") && tag.getBoolean(key)) {
                    continue;
                }
                if (key.equals(PREFIX + "ability") && "locked".equals(tag.getString(key))) {
                    continue;
                }
                return false;
            }
        }
        return true;
    }

    static ItemStack enroll(Player p, ItemStack source, boolean sewn) {
        if (!(p.level() instanceof ServerLevel world)
                || p.isSpectator()
                || !p.isAlive()
                || !PartnerSettings.registration()
                || !standard(source)
                || !RoleLifecycle.interactive(role(source))) {
            return ItemStack.EMPTY;
        }
        var ledger = PartnerLedger.get(world);
        var result = source.copyWithCount(1);
        var id = UUID.randomUUID();
        protect(result);
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                result,
                tag -> {
                    tag.putUUID(SERIAL, id);
                    tag.putUUID(HOLDER, p.getUUID());
                    tag.putString(PREFIX + "ability", "locked");
                    if (sewn) {
                        tag.putString(PREFIX + "maker", p.getGameProfile().getName());
                        tag.putString(PREFIX + "made", LocalDate.now(ZoneOffset.UTC).toString());
                    }
                });
        ledger.register(id, p.getUUID(), role(result));
        PartnerLife.met(p, result);
        if (sewn) {
            PartnerLife.award(p, "sewn");
        }
        Patterns.collect(p, role(result));
        ledger.flush(world);
        return result;
    }

    static boolean inEnderChest(Player p, UUID id) {
        var chest = p.getEnderChestInventory();
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (id.equals(id(chest.getItem(i)))) {
                return true;
            }
        }
        return false;
    }

    static boolean manage(Player p, UUID id, boolean unlink) {
        if (!(p.level() instanceof ServerLevel world) || !p.isAlive() || p.isSpectator()) {
            return false;
        }
        var ledger = PartnerLedger.get(world);
        if (!ledger.contains(id)
                || !ledger.identity(id).getUUID("owner").equals(p.getUUID())
                || ledger.parcels.contains(id.toString())) {
            return false;
        }
        if (!unlink) {
            var row = ledger.identity(id);
            row.getCompound("profiles").remove(p.getUUID().toString());
            row.putUUID("erasedFor", p.getUUID());
            ledger.setDirty();
            return true;
        }
        var stack = p.getOffhandItem();
        if (!id.equals(id(stack))
                || !canPlace(world, p, stack)
                || !PartnerLife.owned(p, stack)
                || PartnerRescue.charged(stack)
                || !"locked".equals(PartnerBuffs.choice(stack))) {
            return false;
        }
        var plain = plainCopy(stack);
        if (!standard(plain)) {
            return false;
        }
        ledger.unlink(id);
        ledger.flush(world);
        p.setItemInHand(InteractionHand.OFF_HAND, plain);
        return true;
    }

    static ItemStack creativeCopy(Player player, ItemStack original) {
        var plain = plainCopy(original);
        if (!PartnerLife.owned(player, original) || !PartnerSettings.registration()) {
            return plain;
        }
        var copy = enroll(player, plain, false);
        return copy.isEmpty() ? plain : copy;
    }

    static ItemStack plainCopy(ItemStack stack) {
        var plain = stack.copy();
        CustomData.update(
                DataComponents.CUSTOM_DATA,
                plain,
                t -> {
                    for (String key :
                            List.of(
                                    SERIAL,
                                    HOLDER,
                                    PREFIX + "maker",
                                    PREFIX + "made",
                                    PREFIX + "charged",
                                    PREFIX + "receipt",
                                    PREFIX + "ability",
                                    PREFIX + "erased_for")) {
                        t.remove(key);
                    }
                });
        plain.set(DataComponents.MAX_STACK_SIZE, stack.getItem().getDefaultMaxStackSize());
        plain.remove(DataComponents.FIRE_RESISTANT);
        return plain;
    }

    static boolean adopt(Player p) {
        var stack = p.getOffhandItem();
        if (!standard(stack)) {
            return false;
        }
        int free = p.getInventory().getFreeSlot();
        if (stack.getCount() > 1 && free < 0) {
            return false;
        }
        var registered = enroll(p, stack, false);
        if (registered.isEmpty()) {
            return false;
        }
        if (stack.getCount() > 1) {
            p.getInventory().setItem(free, stack.copyWithCount(stack.getCount() - 1));
        }
        p.setItemInHand(InteractionHand.OFF_HAND, registered);
        p.getInventory().setChanged();
        return true;
    }

    static boolean duplicate(Player p, UUID serial, ItemStack source) {
        var inv = p.getInventory();
        boolean skipped = false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (stack == source && !skipped) {
                skipped = true;
                continue;
            }
            if (stack.getItem() instanceof PlushItem && serial.equals(id(stack))) {
                return true;
            }
        }
        if (p.containerMenu instanceof SewingMenu menu
                && menu.doll() != source
                && serial.equals(id(menu.doll()))) {
            return true;
        }
        return serial.equals(id(p.containerMenu.getCarried())) || inEnderChest(p, serial);
    }

    static boolean canPlace(ServerLevel world, Player p, ItemStack stack) {
        if (standard(stack)) {
            return true;
        }
        if (!numbered(stack) || p == null || p.isSpectator() || !p.isAlive()) {
            return false;
        }
        return available(world, p, stack);
    }

    // During LivingDeathEvent the player is already at zero health.
    static boolean available(ServerLevel world, Player p, ItemStack stack) {
        var ledger = PartnerLedger.get(world);
        var serial = id(stack);
        if (!PartnerSettings.allowed(p, stack)
                || !ledger.matches(stack)
                || ledger.framed(serial)
                || ledger.placed(serial)
                || conflict(world, p, serial, stack)) {
            return false;
        }
        return true;
    }

    static boolean conflict(ServerLevel world, Player p, UUID id, ItemStack source) {
        if (duplicate(p, id, source)) {
            return true;
        }
        for (var other : world.getServer().getPlayerList().getPlayers()) {
            if (other != p && duplicate(other, id, null)) {
                return true;
            }
        }
        return false;
    }
}
