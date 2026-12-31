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
private static void registerHud() {
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!nearEnabled || client.player == null || client.world == null || client.options.hudHidden) {
                return;
            }

            PlayerEntity nearest = findNearestPlayer(client);
            boolean inChat = client.currentScreen instanceof ChatScreen;
            String line = nearest == null
                    ? (inChat ? "Игрок  ↑ 0м (на уровне)" : null)
                    : formatTargetLine(client.player, nearest);
            if (line == null) {
                return;
            }

            lastBaseWidth = client.textRenderer.getWidth(line) + PAD_X * 2;
            lastBaseHeight = 9 + PAD_Y * 2;

            var matrices = drawContext.getMatrices();
            matrices.pushMatrix();
            matrices.translate(boxX, boxY);
            matrices.scale(scale, scale);

            int accent = COLOR_RGB[colorIndex];
            drawSmoothRoundedCard(drawContext, lastBaseWidth, lastBaseHeight, CORNER_RADIUS, accent);
            drawContext.drawText(client.textRenderer, line, PAD_X, PAD_Y + 1, 0xFF000000 | accent, true);

            matrices.popMatrix();

            if (inChat && colorMenuOpen) {
                drawColorMenu(drawContext, client);
            }
        });
    }

    private static void drawSmoothRoundedCard(DrawContext ctx, int w, int h, float r, int accentRgb) {
        float phase = (System.currentTimeMillis() % 2400L) / 2400.0F;
        float perimeter = Math.max(1.0F, 2.0F * (w + h));

        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                float d = roundedBoxSdf(px + 0.5F - w * 0.5F, py + 0.5F - h * 0.5F, w * 0.5F - 0.5F, h * 0.5F - 0.5F, r);
                float outer = clamp(0.5F - d, 0.0F, 1.0F);
                if (outer <= 0.01F) {
                    continue;
                }
                float borderBand = clamp(1.15F - Math.abs(d + 0.55F), 0.0F, 1.0F) * outer;
                int bgAlpha = Math.round(outer * 185.0F);
                ctx.fill(px, py, px + 1, py + 1, (bgAlpha << 24) | 0x101216);

                if (borderBand > 0.02F) {
                    float pos = perimeterPos(px, py, w, h) / perimeter;
                    float dist = Math.abs(pos - phase);
                    dist = Math.min(dist, 1.0F - dist);
                    float shine = clamp(1.0F - dist / 0.14F, 0.0F, 1.0F);
                    shine = shine * shine * (3.0F - 2.0F * shine);
                    int rgb = lerpRgb(accentRgb, 0xFFFFFF, 0.35F + 0.65F * shine);
                    int alpha = Math.round(borderBand * (145.0F + 110.0F * shine));
                    ctx.fill(px, py, px + 1, py + 1, (alpha << 24) | rgb);
                }
            }
        }
    }

    private static void drawColorMenu(DrawContext ctx, MinecraftClient client) {
        int mx = Math.round(menuX);
        int my = Math.round(menuY);
        int mh = COLOR_NAMES.length * MENU_ITEM_H + 4;
        ctx.fill(mx, my, mx + MENU_WIDTH, my + mh, 0xE0121418);
        for (int i = 0; i < COLOR_NAMES.length; i++) {
            int iy = my + 2 + i * MENU_ITEM_H;
            if (i == colorIndex) {
                ctx.fill(mx + 2, iy, mx + MENU_WIDTH - 2, iy + MENU_ITEM_H, 0x33FFFFFF);
            }
            ctx.fill(mx + 5, iy + 3, mx + 11, iy + 9, 0xFF000000 | COLOR_RGB[i]);
            ctx.drawText(client.textRenderer, COLOR_NAMES[i], mx + 15, iy + 2, 0xFFFFFFFF, true);
        }
    }

    private static float roundedBoxSdf(float px, float py, float bx, float by, float r) {
        float qx = Math.abs(px) - bx + r;
        float qy = Math.abs(py) - by + r;
        float ox = Math.max(qx, 0.0F);
        float oy = Math.max(qy, 0.0F);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0.0F) - r;
    }
