package com.example.nearhud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public class NearHudClient implements ClientModInitializer {
    private static final double MAX_DISTANCE = 15.0;
    private static final int PAD_X = 7;
    private static final int PAD_Y = 5;
    private static final float CORNER_RADIUS = 5.0F;
    private static final float MIN_SCALE = 0.10F;
    private static final float MAX_SCALE = 2.00F;
    private static final float SCALE_STEP = 0.01F;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    private static final String[] COLOR_NAMES = {"Белый", "Мята", "Небо", "Золото", "Розовый", "Фиолетовый"};
    private static final int[] COLOR_RGB = {0xFFFFFF, 0x69F0AE, 0x40C4FF, 0xFFD54F, 0xFF80AB, 0xB388FF};
    private static final int MENU_ITEM_H = 12;
    private static final int MENU_WIDTH = 78;

    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("nearhud.properties");

    private static final KeyBinding.Category NEAR_CATEGORY =
            new KeyBinding.Category(Identifier.of("nearhud", "main"));

    private static KeyBinding toggleNearKey;
    private static boolean nearEnabled = true;

    private static float boxX = 6.0F;
    private static float boxY = 52.0F;
    private static float scale = 1.00F;
    private static int colorIndex = 1;

    private static int lastBaseWidth = 140;
    private static int lastBaseHeight = 20;
    private static boolean dragging = false;
    private static double dragOffsetX = 0.0;
    private static double dragOffsetY = 0.0;

    private static boolean colorMenuOpen = false;
    private static float menuX = 0.0F;
    private static float menuY = 0.0F;

    @Override
    public void onInitializeClient() {
        loadConfig();

        toggleNearKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.nearhud.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                NEAR_CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleNearKey.wasPressed()) {
                nearEnabled = !nearEnabled;
                dragging = false;
                colorMenuOpen = false;
                saveConfig();
                if (client.player != null) {
                    client.player.sendMessage(
                            Text.literal(nearEnabled ? "Near: ВКЛ" : "Near: ВЫКЛ"),
                            true
                    );
                }
            }
        });

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof ChatScreen)) {
                dragging = false;
                colorMenuOpen = false;
                return;
            }

            ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
                if (!nearEnabled) {
                    return true;
                }
                if (colorMenuOpen) {
int picked = getMenuIndexAt(click.x(), click.y());
                    if (picked >= 0 && click.button() == 0) {
                        colorIndex = picked;
                        colorMenuOpen = false;
                        saveConfig();
                        return false;
                    }
                    if (!isInMenu(click.x(), click.y())) {
                        colorMenuOpen = false;
                    }
                }
                if (isHovered(click.x(), click.y())) {
                    if (click.button() == 1) {
                        colorMenuOpen = !colorMenuOpen;
                        menuX = clamp((float) click.x(), 2.0F, Math.max(2.0F, scaledWidth - MENU_WIDTH - 2.0F));
                        float menuH = COLOR_NAMES.length * MENU_ITEM_H + 4;
                        menuY = clamp((float) click.y(), 2.0F, Math.max(2.0F, scaledHeight - menuH - 2.0F));
                        return false;
                    }
                    if (click.button() == 0) {
                        dragging = true;
                        dragOffsetX = click.x() - boxX;
                        dragOffsetY = click.y() - boxY;
                        return false;
                    }
                }
                return true;
            });

            ScreenMouseEvents.allowMouseDrag(screen).register((s, click, deltaX, deltaY) -> {
                if (nearEnabled && dragging && click.button() == 0) {
                    boxX = clamp((float) (click.x() - dragOffsetX), 0.0F, Math.max(0.0F, scaledWidth - lastBaseWidth * scale));
                    boxY = clamp((float) (click.y() - dragOffsetY), 0.0F, Math.max(0.0F, scaledHeight - lastBaseHeight * scale));
                    return false;
                }
                return true;
            });

            ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
                if (dragging && click.button() == 0) {
                    dragging = false;
                    saveConfig();
                    return false;
                }
                return true;
            });

            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontalAmount, verticalAmount) -> {
                if (nearEnabled && isHovered(mouseX, mouseY) && verticalAmount != 0.0) {
                    float dir = verticalAmount > 0.0 ? 1.0F : -1.0F;
                    scale = Math.round(clamp(scale + dir * SCALE_STEP, MIN_SCALE, MAX_SCALE) * 100.0F) / 100.0F;
                    boxX = clamp(boxX, 0.0F, Math.max(0.0F, scaledWidth - lastBaseWidth * scale));
                    boxY = clamp(boxY, 0.0F, Math.max(0.0F, scaledHeight - lastBaseHeight * scale));
                    saveConfig();
                    return false;
                }
                return true;
            });
        });

        registerHud();
    }
