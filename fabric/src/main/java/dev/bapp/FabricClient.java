package dev.bapp;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bapp.core.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

public final class FabricClient implements ClientModInitializer {
    @Override public void onInitializeClient() {
        TabletScreen.register();
        MenuScreens.register(Bapp.menu,SewingScreen::new);
        BlockEntityRendererRegistry.register(Bapp.type,context->FabricClient::placed);
        for(var item:Bapp.PLUSHIES.values())
            BuiltinItemRendererRegistry.INSTANCE.register(item,FabricClient::held);
    }

    private static void held(ItemStack stack,ItemDisplayContext context,PoseStack pose,
                             MultiBufferSource buffers,int light,int overlay) {
        var player=Minecraft.getInstance().player;
        float height=1;
        if(player!=null && player.isUsingItem() && player.getUseItem()==stack
                && (context.firstPerson() || context==ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND))
            height=Squeeze.sample(Squeeze.Kind.PRESS,player.getTicksUsingItem()/20.0,-1).height();
        draw(((PlushItem)stack.getItem()).getBlock().defaultBlockState(),pose,buffers,light,overlay,
                0,(float)(1/Math.sqrt(height)),height);
    }

    private static void placed(PlushEntity doll,float partial,PoseStack pose,MultiBufferSource buffers,
                               int light,int overlay) {
        long tick=doll.getLevel().getGameTime();
        var dance=doll.clock.sample(tick,partial);
        var press=doll.press.squash(tick,partial);
        var state=doll.getBlockState();
        draw(state,pose,buffers,light,overlay,dance.degrees()-22.5f*state.getValue(PlushBlock.ROTATION),
                dance.width()*press.width(),dance.height()*press.height());
    }

    private static void draw(BlockState state,PoseStack pose,MultiBufferSource buffers,int light,int overlay,
                             float yaw,float width,float height) {
        var mc=Minecraft.getInstance();
        pose.pushPose();
        try {
            pose.translate(.5,state.getValue(PlushBlock.LOWERED)?-.5:0,.5);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.scale(width,height,width);
            pose.translate(-.5,0,-.5);
            var model=mc.getBlockRenderer().getBlockModel(state);
            var renderType=state.is(Bapp.PLUSHIES.get("koyuki-ice").getBlock())
                    ? RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)
                    : RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS);
            mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(renderType),
                    state,model,1,1,1,light,overlay);
        } finally { pose.popPose(); }
    }
}
