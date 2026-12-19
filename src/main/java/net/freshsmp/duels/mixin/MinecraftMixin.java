package net.freshsmp.duels.mixin;

import net.freshsmp.duels.DuelsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes teammates render with the glowing outline. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void freshsmpduels$glowTeammates(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (DuelsClient.glowColor(entity) != -1) cir.setReturnValue(true);
    }
}
