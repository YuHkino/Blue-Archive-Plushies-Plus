package dev.bapp;

import dev.bapp.core.FeedbackPolicy;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;

/** Local accents for visible, active dolls only. No entity queries or network traffic. */
final class FabricParticles {
    private static long last=Long.MIN_VALUE;
    private static int emitted;

    static void observe(PlushEntity doll,long tick) {
        boolean press=doll.press.holding();
        if(!press && (doll.pinned() || doll.clock.beat()<=0 || doll.clock.stop()>=0)) return;
        if(doll.lastParticle==tick) return;
        doll.lastParticle=tick;
        var mc=Minecraft.getInstance();
        if(mc.isPaused() || !doll.getBlockPos().closerToCenterThan(mc.gameRenderer.getMainCamera().getPosition(),16)) return;
        int interval=switch(mc.options.particles().get()) {
            case MINIMAL -> 0;
            case DECREASED -> 2;
            default -> 1;
        };
        if(last!=tick) { last=tick; emitted=0; }
        var pos=doll.getBlockPos();
        if(FeedbackPolicy.Density.STANDARD.allowance(tick+pos.asLong(),interval,emitted,4)==0) return;
        emitted++;
        double y=pos.getY()+(doll.getBlockState().getValue(PlushBlock.LOWERED)?.44:.94);
        var world=doll.getLevel();
        world.addParticle(press?ParticleTypes.HEART:ParticleTypes.NOTE,
                pos.getX()+.35+world.random.nextDouble()*.3,y,pos.getZ()+.5,
                press?0:world.random.nextDouble(),.02,0);
    }
}
