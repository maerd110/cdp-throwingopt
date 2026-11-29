package com.cdp.throwingopt.mixin;

import com.cdp.codpattern.core.throwable.ThrowableInventoryService;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ThrowableInventoryService.class, remap = false)
public interface ThrowableServiceAccess {
    @Invoker("isRuntimeEnabled")
    static boolean throwingopt$isRuntimeEnabled(ServerPlayer player) { throw new AssertionError(); }
}
