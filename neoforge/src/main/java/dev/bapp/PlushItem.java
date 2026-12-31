package dev.bapp;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class PlushItem extends BlockItem {
    public PlushItem(PlushBlock block) {
        super(block, new Item.Properties().stacksTo(16));
    }

    @Override
    public Component getName(ItemStack stack) {
        return RoleLifecycle.legacy(Companions.role(stack))
                ? Component.translatable(Bapp.ID + ".archived")
                : super.getName(stack);
    }

    @Override
    public boolean canBeHurtBy(
            ItemStack stack, net.minecraft.world.damagesource.DamageSource source) {
        if (DollKind.standard(stack)) return super.canBeHurtBy(stack, source);
        return !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.CACTUS)
                && !source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                && super.canBeHurtBy(stack, source);
    }

    @Override
    public boolean onEntityItemUpdate(
            ItemStack stack, net.minecraft.world.entity.item.ItemEntity drop) {
        if (DollKind.standard(stack)) return false;
        if (!(drop.level() instanceof net.minecraft.server.level.ServerLevel server)) return false;
        boolean lost = drop.getY() < server.getMinBuildHeight() - 32;
        if (!lost && drop.tickCount % 20 != 0) return false;
        var ledger = CompanionLedger.get(server);
        var owner = ServiceDesk.owner(drop);
        if (lost && owner != null) {
            if (ledger.recover(drop, owner, "void")) return true;
            // A held identity or failed journal must not fall through to vanilla void destruction.
            drop.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            drop.setPos(drop.getX(), server.getMinBuildHeight() + 1, drop.getZ());
            return true;
        }
        ledger.desk.drops.watch(drop, stack, owner);
        return false;
    }

    @Override
    public void verifyComponentsAfterLoad(ItemStack stack) {
        super.verifyComponentsAfterLoad(stack);
        DollKind.initialize(stack);
    }

    public static boolean squeezing(Player player, InteractionHand hand) {
        return player != null
                && player.isUsingItem()
                && player.getUsedItemHand() == hand
                && player.getUseItem().getItem() instanceof PlushItem;
    }

    @Override
    public EquipmentSlot getEquipmentSlot(ItemStack stack) {
        return EquipmentSlot.HEAD;
    }

    @Override
    public void inventoryTick(
            ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (!level.isClientSide && entity instanceof Player player) {
            if (DollKind.standard(stack)) return;
            Companions.acquire(player, stack);
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() != null
                && !ServiceDesk.permitted(context.getPlayer(), context.getItemInHand()))
            return InteractionResult.FAIL;
        if (context.getClickedFace() != Direction.UP) return InteractionResult.PASS;
        return super.useOn(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!RoleLifecycle.interactive(Companions.role(stack)))
            return InteractionResultHolder.fail(stack);
        if (!ServiceDesk.permitted(player, stack)) return InteractionResultHolder.fail(stack);
        var other =
                player.getItemInHand(
                        hand == InteractionHand.MAIN_HAND
                                ? InteractionHand.OFF_HAND
                                : InteractionHand.MAIN_HAND);
        if (player.isShiftKeyDown() && other.is(Items.TOTEM_OF_UNDYING)) {
            if (!DollKind.upgradeable(stack)) {
                if (!level.isClientSide)
                    player.displayClientMessage(
                            Component.translatable(Bapp.ID + ".sew.registerFirst"), true);
                return InteractionResultHolder.fail(stack);
            }
            boolean chargedNow = Rescue.charge(player, stack, other);
            if (!level.isClientSide)
                player.displayClientMessage(
                        Component.translatable(
                                Bapp.ID + (chargedNow ? ".charged" : ".already_charged")),
                        true);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            java.util.List<Component> lines,
            TooltipFlag flags) {
        super.appendHoverText(stack, context, lines, flags);
        if (Companions.id(stack) != null)
            lines.add(
                    Component.translatable(
                                    Bapp.ID + ".album.shortId",
                                    Companions.shortId(Companions.id(stack)))
                            .withStyle(net.minecraft.ChatFormatting.AQUA));
        if (PosePin.pinned(stack))
            lines.add(
                    Component.translatable(Bapp.ID + ".pin.lock")
                            .withStyle(net.minecraft.ChatFormatting.AQUA));
        if (DollKind.standard(stack)) {
            lines.add(
                    Component.translatable(Bapp.ID + ".sew.standard")
                            .withStyle(net.minecraft.ChatFormatting.GRAY));
            return;
        }
        boolean charged = Rescue.charged(stack);
        lines.add(
                Component.translatable(Bapp.ID + (charged ? ".charged" : ".charge_hint"))
                        .withStyle(
                                charged
                                        ? net.minecraft.ChatFormatting.AQUA
                                        : net.minecraft.ChatFormatting.GRAY));
        HeldBuffs.Buff buff = HeldBuffs.forStack(stack);
        if (buff != null)
            lines.add(
                    Component.translatable(Bapp.ID + ".buff", buff.label())
                            .withStyle(net.minecraft.ChatFormatting.BLUE));
        else
            lines.add(
                    Component.translatable(
                                    Bapp.ID
                                            + (HeldBuffs.unlocked(stack)
                                                    ? ".sew.off"
                                                    : ".sew.locked"))
                            .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (getUseDuration(stack, user) - remaining == 12) Cue.send(user, this, "hold");
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        int duration = getUseDuration(stack, user) - remaining;
        if (duration >= 4
                && user instanceof Player player
                && !level.isClientSide
                && ServiceDesk.permitted(player, stack)) {
            Companions.reactivate(player, stack);
            Companions.event(player, stack, "hug");
            VariantUnlocks.signalBase(player, Companions.role(stack), "squeeze", "");
        }
        Cue.send(user, this, duration < 4 ? "chat" : "release");
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
