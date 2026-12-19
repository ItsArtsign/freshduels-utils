package net.freshsmp.duels.mixin;

import net.freshsmp.duels.DuelsClient;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The glow outline uses the team color, so a teammate's outline takes their rank's color. */
@Mixin(Entity.class)
abstract class EntityMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void freshsmpduels$greenTeammates(CallbackInfoReturnable<Integer> cir) {
        int color = DuelsClient.glowColor((Entity) (Object) this);
        if (color != -1) cir.setReturnValue(color);
    }
}
