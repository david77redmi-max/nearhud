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
