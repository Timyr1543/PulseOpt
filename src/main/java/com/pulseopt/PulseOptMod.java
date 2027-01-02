package com.pulseopt;

import com.pulseopt.config.PulseOptConfig;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PulseOptMod implements ModInitializer {
    public static final String MOD_ID = "pulseopt";
    public static final Logger LOGGER = LoggerFactory.getLogger("PulseOpt");

    @Override
    public void onInitialize() {
        PulseOptConfig.load();
        LOGGER.info("PulseOpt 0.1.1-alpha initialized for Minecraft 26.2 (enabled={}, preset={}, theme={})",
                PulseOptConfig.get().enabled, PulseOptConfig.get().presetName, PulseOptConfig.get().uiTheme);
    }
}
