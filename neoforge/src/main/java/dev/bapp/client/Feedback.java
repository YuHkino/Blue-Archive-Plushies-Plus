package dev.bapp.client;

import com.google.gson.*;
import dev.bapp.*;
import dev.bapp.core.FeedbackPolicy;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import com.mojang.logging.LogUtils;

final class Feedback {
    private static final ModConfigSpec.Builder CONFIG = new ModConfigSpec.Builder();
    static final ModConfigSpec.BooleanValue DANCE=CONFIG.define("musicDance",true);
    static final ModConfigSpec.BooleanValue SPIN=CONFIG.define("musicRotation",true);
    static final ModConfigSpec.BooleanValue SIDE=CONFIG.define("sideSqueeze",true);
    static final ModConfigSpec.IntValue RANGE=CONFIG.defineInRange("plushRenderDistance",64,16,128);
    static final ModConfigSpec.BooleanValue RESCUE=CONFIG.define("rescueParticles",true);
    static final ModConfigSpec.DoubleValue SIZE=CONFIG.defineInRange("particleSize",1.,.5,2.);
    static final ModConfigSpec.ConfigValue<List<? extends String>> FAVORITES=CONFIG.defineListAllowEmpty(
            "favorites",List.<String>of(),() -> "hoshino",v -> v instanceof String s && s.matches("[a-z0-9_-]+"));
    private static final ModConfigSpec.BooleanValue VOICES=CONFIG.define("voices",true);
    private static final ModConfigSpec.BooleanValue MUSIC = CONFIG.define("musicParticles",true);
    private static final ModConfigSpec.DoubleValue VOLUME = CONFIG.defineInRange("voiceVolume",.85,0.,1.);
    private static final Map<String,List<String>> pools = new HashMap<>();
    private static FeedbackPolicy policy = new FeedbackPolicy();
    private static final Map<BlockPos,PlushEntity> visible = new LinkedHashMap<>();
    private static final List<Particle> live = new ArrayList<>();
    private static ClientLevel world;
    private static SoundInstance playing;
    private static long ticks;
    private static int cursor;
    private static boolean sampling;

    static void init(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT,CONFIG.build());
        Cue.receive = Feedback::cue;
        RescueBurst.receive=AccentParticle::burst;
    }

    static void reload(ResourceManager manager) {
        pools.clear();
        policy = new FeedbackPolicy();
        // One file per model lets optional packs override individual outfits.
        for (String doll : Bapp.PLUSHIES.keySet()) {
            var file = ResourceLocation.fromNamespaceAndPath(Bapp.ID,"voices/"+doll+".json");
            var resource = manager.getResource(file);
            if (resource.isEmpty()) continue;
            try (var reader = resource.get().openAsReader()) {
                var data = JsonParser.parseReader(reader).getAsJsonObject();
                for (String action : List.of("chat","hold","release","rescue")) {
                    if (!data.has(action)) continue;
                    var clips = new ArrayList<String>();
                    for (var value : data.getAsJsonArray(action)) {
                        String id = value.getAsString();
                        if (id.matches("[a-z0-9_./-]+")) clips.add(id);
                    }
                    if (!clips.isEmpty()) pools.put(doll+"/"+action,List.copyOf(clips));
                }
            } catch (IOException | RuntimeException ex) {
                LogUtils.getLogger().warn("Cannot read {}",file,ex);
            }
        }
    }

    private static void cue(Cue cue) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Bapp.PLUSHIES.containsKey(cue.doll())) return;
        boolean rescue = cue.action().equals("rescue");
        var sounds = mc.getSoundManager();
        if (!policy.allow(ticks,playing != null && sounds.isActive(playing),rescue)) return;
        if (rescue) {
            mc.gameRenderer.displayItemActivation(new ItemStack(Bapp.PLUSHIES.get(cue.doll()).get()));
            if (playing != null) sounds.stop(playing);
        }
        String key = cue.doll()+"/"+cue.action();
        var bank = pools.get(key);
        if (!VOICES.get() || bank == null || VOLUME.get() == 0) return;
        var available=bank.stream().filter(clip->
                sounds.getSoundEvent(ResourceLocation.fromNamespaceAndPath(Bapp.ID,clip))!=null).toList();
        var candidate=new FeedbackPolicy.Candidate(cue.action(),false,0,0,available);
        policy.choose(ticks,false,List.of(candidate)).ifPresent(choice->{
            var id = ResourceLocation.fromNamespaceAndPath(Bapp.ID,choice.clip());
            playing = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id),1f,VOLUME.get().floatValue());
            sounds.play(playing);
            policy.started(ticks,choice);
        });
    }

    static void observe(PlushEntity entity) {
        if (sampling && entity.clock().beat()>0 && entity.clock().stop()<0)
            visible.put(entity.getBlockPos(),entity);
    }

    static void tick(Minecraft mc) {
        if (world != mc.level) {
            if (playing != null) mc.getSoundManager().stop(playing);
            world = mc.level;
            playing = null;
            policy = new FeedbackPolicy();
            visible.clear();
            live.clear();
        }
        if (world == null || mc.isPaused()) return;
        if (playing!=null && (!VOICES.get() || VOLUME.get()==0)) {
            mc.getSoundManager().stop(playing);
            playing=null;
        }
        ticks++;
        live.removeIf(p -> !p.isAlive());
        // Share a single budget across the entire view, even with overlapping music sources.
        int delay = switch (mc.options.particles().get()) {
            case ALL -> 6;
            case DECREASED -> 12;
            case MINIMAL -> 0;
        };
        // Collect candidates only during the frame interval preceding an emission.
        sampling=MUSIC.get() && DANCE.get() && FeedbackPolicy.particle(ticks+1,delay,live.size());
        if (FeedbackPolicy.particle(ticks,delay,live.size()) && MUSIC.get() && DANCE.get() && !visible.isEmpty()) {
            var target = visible.values().stream().skip(Math.floorMod(cursor++, visible.size())).findFirst().orElseThrow();
            var pos = target.getBlockPos();
            if (!target.isRemoved() && !target.pinned() && target.clock().beat()>0 && target.clock().stop()<0 && mc.player != null && mc.player.distanceToSqr(pos.getCenter())<24*24) {
                var rng = world.random;
                int color = Bapp.COLORS.get(BuiltInRegistries.BLOCK.getKey(target.getBlockState().getBlock()).getPath());
                ParticleOptions type = cursor%3==0 ? Bapp.STAR.get() : Bapp.NOTE.get();
                double y = pos.getY() + .85 + rng.nextDouble()*.3 - (target.getBlockState().getValue(PlushBlock.LOWERED) ? .5 : 0);
                var particle = mc.particleEngine.createParticle(type,pos.getX()+.5+(rng.nextBoolean()?.45:-.45),
                        y,pos.getZ()+rng.nextDouble(),0,.022,0);
                if (particle != null) {
                    AccentParticle.tint(particle,color);
                    live.add(particle);
                }
            }
        }
        visible.clear();
    }
}
