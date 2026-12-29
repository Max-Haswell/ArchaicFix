package org.embeddedt.archaicfix.mixins.client.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Makes grass display as fancy regardless of the graphics setting. Matches the appearance of 1.8+.
 * Angelica reads the same field with its own grass-quality setting; this class is excluded when Angelica is present.
 */
@Mixin(value = Minecraft.class, priority = 999)
public abstract class MixinMinecraftFancyGrass {
    @Redirect(method = "runGameLoop", at = @At(value = "FIELD", target = "Lnet/minecraft/client/settings/GameSettings;fancyGraphics:Z"), expect = 0)
    private boolean getFancyGrass(GameSettings gameSettings) {
        return true;
    }
}
