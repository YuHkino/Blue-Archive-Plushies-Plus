package dev.bapp.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;

/** A bright outlined note or a four-point glint. Only the short tail fades. */
public final class AccentParticle extends TextureSheetParticle {
    public AccentParticle(
            ClientLevel level,
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz,
            SpriteSet sprites,
            boolean star,
            float scale) {
        super(level, x, y, z);
        pickSprite(sprites);
        lifetime = star ? 19 : 27;
        hasPhysics = false;
        xd = vx;
        yd = vy;
        zd = vz;
        friction = .974f;
        quadSize = (star ? .102f : .125f) * scale;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partial) {
        return 0xf000f0;
    }

    @Override
    public void tick() {
        super.tick();
        oRoll = roll;
        roll = (float) Math.sin(age * .28) * .18f;
        alpha = Math.clamp((lifetime - age) / 6f, 0, 1);
    }

    @Override
    public float getQuadSize(float partial) {
        float t = (age + partial) / lifetime;
        return quadSize * Math.clamp(Math.min(t * 6, (1 - t) * 4), 0, 1);
    }

    public static void tint(Particle particle, int rgb) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        float hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b));
        float saturation = Math.min(2.4f, .75f / Math.max(.01f, hi - lo));
        particle.setColor(
                1 - (hi - r) * saturation, 1 - (hi - g) * saturation, 1 - (hi - b) * saturation);
    }

    public static void burst(SimpleParticleType star, int entity, int rgb, int amount) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        var player = mc.level.getEntity(entity);
        if (player == null || mc.player.distanceToSqr(player) > 32 * 32) {
            return;
        }
        int count =
                switch (mc.options.particles().get()) {
                    case ALL -> amount;
                    case DECREASED -> amount / 2;
                    case MINIMAL -> 0;
                };
        for (int i = 0; i < count; i++) {
            double a = i * 2 * Math.PI / count;
            double x = Math.cos(a), z = Math.sin(a);
            var p =
                    mc.particleEngine.createParticle(
                            star,
                            player.getX() + .54 * x,
                            player.getY() + .68 + .18 * Math.sin(2 * a),
                            player.getZ() + .54 * z,
                            .036 * x,
                            .048 + .016 * (i % 3),
                            .036 * z);
            if (p != null) {
                tint(p, i % 4 == 0 ? 0xffcd50 : rgb);
            }
        }
    }
}
