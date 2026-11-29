package com.cdp.throwingopt.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public final class ThrowOptions {
    private static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue QUICK_THROW;

    static {
        var builder = new ForgeConfigSpec.Builder();
        QUICK_THROW = builder.define("quickThrow", false);
        SPEC = builder.build();
    }

    private ThrowOptions() {}

    public static void register() {
        var context = ModLoadingContext.get();
        context.registerConfig(ModConfig.Type.CLIENT, SPEC);
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> new OptionsScreen(parent)));
    }

    static boolean quickThrow() { return QUICK_THROW.get(); }

    private static final class OptionsScreen extends Screen {
        private final Screen parent;

        private OptionsScreen(Screen parent) {
            super(Component.translatable("options.cdp_throwingopt.title"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int x = width / 2 - 100;
            int y = height / 2 - 18;
            var toggle = CycleButton.onOffBuilder(quickThrow()).create(x, y, 200, 20,
                    Component.translatable("options.cdp_throwingopt.quick_throw"), (button, value) -> {
                        QUICK_THROW.set(value);
                        QUICK_THROW.save();
                    });
            toggle.setTooltip(Tooltip.create(Component.translatable("options.cdp_throwingopt.quick_throw.help")));
            addRenderableWidget(toggle);
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                    .bounds(x, y + 28, 200, 20).build());
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            renderBackground(graphics);
            graphics.drawCenteredString(font, title, width / 2, height / 2 - 40, 0xFFFFFF);
            super.render(graphics, mouseX, mouseY, partial);
        }

        @Override public void onClose() { minecraft.setScreen(parent); }
    }
}
