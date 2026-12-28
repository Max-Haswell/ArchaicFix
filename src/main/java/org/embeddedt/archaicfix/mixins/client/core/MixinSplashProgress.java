/*
 * Based off SplashProgress from Forge 14.23.5.2860.
 */
package org.embeddedt.archaicfix.mixins.client.core;

import static org.lwjgl.opengl.GL11.*;

import cpw.mods.fml.client.SplashProgress;
import net.minecraft.client.gui.FontRenderer;
import org.embeddedt.archaicfix.ArchaicLogger;
import org.embeddedt.archaicfix.Tags;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

// Only draws the "ArchaicFix <version>" label. The memory bar is provided by Angelica.
@SuppressWarnings("deprecation")
@Mixin(targets = { "cpw/mods/fml/client/SplashProgress$3" }, remap = false)
public class MixinSplashProgress {
    private static FontRenderer fontRenderer = null;

    @Inject(method = "run", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glDisable(I)V", ordinal = 1, remap = false, shift = At.Shift.AFTER), remap = false, require = 0)
    private void injectDrawVersionLabel(CallbackInfo ci) {
        if(fontRenderer == null) {
            try {
                Field f = SplashProgress.class.getDeclaredField("fontRenderer");
                f.setAccessible(true);
                fontRenderer = (FontRenderer)f.get(null);
            } catch(ReflectiveOperationException e) {
                ArchaicLogger.LOGGER.error(e);
                return;
            }
        }
        glPushMatrix();
        glTranslatef(320 - Display.getWidth() / 2 + 4, 240 + Display.getHeight() / 2 - textHeight2, 0);
        glScalef(2, 2, 1);
        glEnable(GL_TEXTURE_2D);
        fontRenderer.drawString("ArchaicFix " + Tags.DISPLAY_VERSION, 0, 0, 0x000000);
        glDisable(GL_TEXTURE_2D);
        glPopMatrix();
    }

    @Shadow
    private int barWidth, barHeight, textHeight2;
}
