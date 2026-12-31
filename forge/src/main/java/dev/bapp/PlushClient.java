package dev.bapp;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bapp.core.Press;
import dev.bapp.core.Squeeze;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

final class PlushClient {
    private static final int REFRESH_TICKS = 3;
    private static ClientLevel world;
    private static BlockPos pressed;
    private static int countdown;
    private static Grip grip;

    static void register(IEventBus bus) {
        bus.addListener(PlushClient::renderers);
        bus.addListener(
                (FMLClientSetupEvent event) ->
                        event.enqueueWork(
                                () -> MenuScreens.register(Bapp.MENU.get(), SewingScreen::new)));
        MinecraftForge.EVENT_BUS.addListener(PlushClient::tick);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Bapp.PLUSH.get(), ctx -> PlushClient::render);
    }

    private static void render(
            PlushEntity doll,
            float partial,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            int overlay) {
        var state = doll.getBlockState();
        if (doll.getLevel() == null || !(state.getBlock() instanceof PlushBlock)) {
            return;
        }
        var shape = doll.press().squash(doll.getLevel().getGameTime(), partial);
        poses.pushPose();
        poses.translate(.5, state.getValue(PlushBlock.LOWERED) ? -.5 : 0, .5);
        poses.mulPose(Axis.YP.rotationDegrees(-22.5f * state.getValue(PlushBlock.ROTATION)));
        poses.scale(shape.width(), shape.height(), shape.width());
        poses.translate(-.5, 0, -.5);
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        dispatcher
                .getModelRenderer()
                .renderModel(
                        poses.last(),
                        buffers.getBuffer(Sheets.cutoutBlockSheet()),
                        state,
                        dispatcher.getBlockModel(state),
                        1,
                        1,
                        1,
                        light,
                        overlay);
        poses.popPose();
    }

    private static void tick(TickEvent.ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (world != mc.level || player == null) {
            world = mc.level;
            grip = null;
            pressed = null;
        }
        if (world == null || player == null || mc.isPaused()) {
            return;
        }
        updateGrip(player);
        BlockPos target = null;
        if (mc.screen == null
                && mc.mouseHandler.isMouseGrabbed()
                && mc.options.keyUse.isDown()
                && !player.isShiftKeyDown()
                && player.getMainHandItem().isEmpty()
                && !player.isUsingItem()
                && mc.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK
                && world.getBlockState(hit.getBlockPos()).getBlock() instanceof PlushBlock) {
            target = hit.getBlockPos();
        }
        if (pressed != null && !pressed.equals(target)) {
            new PlushPress(pressed, false).send();
            pressed = null;
        }
        if (target != null && (pressed == null || --countdown <= 0)) {
            pressed = target;
            countdown = REFRESH_TICKS;
            new PlushPress(target, true).send();
        }
    }

    private record Grip(
            InteractionHand hand, ItemStack stack, Squeeze.Kind kind, int start, int stop) {}

    private static void updateGrip(LocalPlayer player) {
        int now = player.tickCount;
        if (grip != null
                && (grip.stack != player.getItemInHand(grip.hand)
                        || now < grip.start
                        || (grip.stop >= 0 && now - grip.stop >= Press.RELEASE_TICKS))) {
            grip = null;
        }
        if (PlushItem.squeezing(player, player.getUsedItemHand())) {
            var hand = player.getUsedItemHand();
            if (grip == null || grip.hand != hand || grip.stop >= 0) {
                grip =
                        new Grip(
                                hand,
                                player.getItemInHand(hand),
                                Squeeze.choose(player.getRandom().nextInt(4)),
                                now,
                                -1);
            }
        } else if (grip != null && grip.stop < 0) {
            grip = new Grip(grip.hand, grip.stack, grip.kind, grip.start, now);
        }
    }

    static final class Hand implements IClientItemExtensions {
        @Override
        public boolean applyForgeHandTransform(
                PoseStack poses,
                LocalPlayer player,
                HumanoidArm arm,
                ItemStack stack,
                float partial,
                float equip,
                float swing) {
            var hand =
                    player.getMainArm() == arm
                            ? InteractionHand.MAIN_HAND
                            : InteractionHand.OFF_HAND;
            if (grip == null || grip.hand != hand || !grip.stack.is(stack.getItem())) {
                return false;
            }
            double now = player.tickCount + partial;
            double held = (grip.stop < 0 ? now : grip.stop) - grip.start;
            var pose =
                    Squeeze.sample(
                            grip.kind, held / 20, grip.stop < 0 ? -1 : (now - grip.stop) / 20);
            float width = (float) (1 / Math.sqrt(pose.height()));
            poses.mulPose(Axis.ZP.rotation(pose.radians()));
            poses.scale(width, pose.height(), width);
            return false;
        }
    }
}
