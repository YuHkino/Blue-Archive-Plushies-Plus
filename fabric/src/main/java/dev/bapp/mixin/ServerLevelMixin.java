package dev.bapp.mixin;

import dev.bapp.Music;
import dev.bapp.Patterns;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @Inject(method = "gameEvent", at = @At("HEAD"))
    private void bappEvent(
            Holder<GameEvent> event, Vec3 location, GameEvent.Context context, CallbackInfo ci) {
        var world = (ServerLevel) (Object) this;
        if (event.equals(GameEvent.EXPLODE)) {
            Patterns.explosion(world, location);
        }
        Music.event(world, event, location);
    }
}
