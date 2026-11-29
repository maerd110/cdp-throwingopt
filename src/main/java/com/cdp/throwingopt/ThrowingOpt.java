package com.cdp.throwingopt;

import com.cdp.throwingopt.client.ThrowOptions;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkConstants;

@Mod(ThrowingOpt.ID)
public final class ThrowingOpt {
    public static final String ID = "cdp_throwingopt";

    public ThrowingOpt() {
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY,
                        (remote, fromServer) -> true));
        ThrowNetwork.register();
        if (FMLEnvironment.dist == Dist.CLIENT) ThrowOptions.register();
    }
}
