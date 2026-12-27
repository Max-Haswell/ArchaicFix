package org.embeddedt.archaicfix;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;

/**
 * Clears the chat window when F3+D is pressed (as in 1.8+). The chat history stays, so the up arrow still works.
 */
public final class ChatClearHandler {
    private boolean wasPressed = false;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        boolean pressed = Keyboard.isKeyDown(Keyboard.KEY_F3) && Keyboard.isKeyDown(Keyboard.KEY_D);
        // Act once per key press, not every tick while the keys are held.
        if (pressed && !wasPressed) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.ingameGUI != null)
                mc.ingameGUI.getChatGUI().clearChatMessages(false);
        }
        wasPressed = pressed;
    }
}
