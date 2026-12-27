package org.embeddedt.archaicfix.helpers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.renderer.GLAllocation;
import org.embeddedt.archaicfix.ArchaicLogger;
import org.embeddedt.archaicfix.proxy.ClientProxy;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALCdevice;

import java.nio.IntBuffer;
import java.util.Objects;

public class SoundDeviceThread extends Thread {
    private static final int ALC_CONNECTED = 0x313;
    private String previousDefault = null;
    private final IntBuffer connectionBuffer = GLAllocation.createDirectIntBuffer(1);

    public SoundDeviceThread() {
        setName("Default Sound Device Checker");
        setDaemon(true);
    }

    private String getDefault() {
        return ALC10.alcGetString(null, ALC10.ALC_DEFAULT_DEVICE_SPECIFIER);
    }

    private boolean isDisconnected(ALCdevice device) {
        if(!ALC10.alcIsExtensionPresent(device, "ALC_EXT_disconnect"))
            return false;
        ALC10.alcGetInteger(device, ALC_CONNECTED, connectionBuffer);
        return connectionBuffer.get(0) == ALC10.ALC_FALSE;
    }

    private void checkSoundDevice(SoundManager manager) {
        if(!manager.loaded || ClientProxy.soundSystemReloadLock)
            return;
        String current = getDefault();
        if(previousDefault == null) {
            previousDefault = current;
            return;
        }
        ALCdevice device = AL.getDevice();
        boolean deviceLost = device != null && (!device.isValid() || isDisconnected(device));
        if(deviceLost || !Objects.equals(previousDefault, current)) {
            ArchaicLogger.LOGGER.info("Sound device is not valid anymore, reloading sound system");
            previousDefault = current;
            ClientProxy.soundSystemReloadLock = true;
            Minecraft.getMinecraft().func_152344_a(manager::reloadSoundSystem);
        }
    }

    public void run() {
        SoundManager manager;
        try {
            manager = Minecraft.getMinecraft().getSoundHandler().sndManager;
        } catch(Throwable e) {
            ArchaicLogger.LOGGER.error("Could not start sound device checker", e);
            return;
        }
        while(!Thread.interrupted()) {
            // A failure in one check must not stop the watcher, and the pause below must always run.
            try {
                checkSoundDevice(manager);
            } catch(RuntimeException e) {
                ArchaicLogger.LOGGER.error("An exception occured while checking sound device status", e);
            }
            try {
                Thread.sleep(1000);
            } catch(InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
