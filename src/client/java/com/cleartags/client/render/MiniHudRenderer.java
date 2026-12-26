package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.HudWidgetConfig;
import com.cleartags.client.gui.HudEditorScreen;
import com.cleartags.client.util.TpsTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Renders the modular glass Mini HUD widgets:
 * - Coords / Facing / Biome
 * - FPS / TPS / Ping
 * - Armor & Held-Item Durability
 * - Active Potion / Buff Timers
 * - Server Not Responding indicator (>= 1.5s without server packets)
 */
public final class MiniHudRenderer {
    public enum WidgetId {
        COORDS("hud.cleartags.coords"),
        PERF("hud.cleartags.perf"),
        ARMOR("hud.cleartags.armor"),
        POTIONS("hud.cleartags.potions"),
        SERVER_LAG("hud.cleartags.server_lag");

        private final String translationKey;

        WidgetId(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public record WidgetRect(WidgetId id, int x, int y, int w, int h, boolean enabled) {
        public boolean contains(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private static final EquipmentSlot[] DURABILITY_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND,
        EquipmentSlot.OFFHAND
    };

    private static final EquipmentSlot[] ARMOR_ONLY_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    };

    private MiniHudRenderer() {}

    public static HudWidgetConfig getWidgetConfig(ClearTagsConfig cfg, WidgetId id) {
        return switch (id) {
            case COORDS -> cfg.hudCoords;
            case PERF -> cfg.hudPerf;
            case ARMOR -> cfg.hudArmor;
            case POTIONS -> cfg.hudPotions;
            case SERVER_LAG -> cfg.hudServerLag;
        };
    }

    public static void renderLive(GuiGraphicsExtractor graphics, Minecraft mc) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.miniHudEnabled) return;
        if (mc == null || mc.player == null || mc.level == null) return;
        if (mc.gui.screen() instanceof HudEditorScreen) return;
        renderAll(graphics, mc, false, null, null);
    }

    public static List<WidgetRect> renderAll(
        GuiGraphicsExtractor graphics,
        Minecraft mc,
        boolean editorMode,
        WidgetId selectedWidget,
        WidgetId hoveredWidget
    ) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        List<WidgetRect> rects = new ArrayList<>(5);
        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();
        Font font = mc.font;

        for (WidgetId id : WidgetId.values()) {
            HudWidgetConfig wc = getWidgetConfig(cfg, id);
            if (wc == null) continue;
            if (!editorMode && !wc.enabled) continue;

            WidgetRect rect = renderWidget(graphics, mc, font, cfg, id, wc, guiW, guiH, editorMode, id == selectedWidget, id == hoveredWidget);
            if (rect != null) {
                rects.add(rect);
            }
        }
        return rects;
    }

    private static WidgetRect renderWidget(
        GuiGraphicsExtractor graphics,
        Minecraft mc,
        Font font,
        ClearTagsConfig cfg,
        WidgetId id,
        HudWidgetConfig wc,
        int guiW,
        int guiH,
        boolean editorMode,
        boolean selected,
        boolean hovered
    ) {
        return switch (id) {
            case COORDS -> renderCoords(graphics, mc, font, cfg, wc, guiW, guiH, editorMode, selected, hovered);
            case PERF -> renderPerf(graphics, mc, font, cfg, wc, guiW, guiH, editorMode, selected, hovered);
            case ARMOR -> renderArmor(graphics, mc, font, cfg, wc, guiW, guiH, editorMode, selected, hovered);
            case POTIONS -> renderPotions(graphics, mc, font, cfg, wc, guiW, guiH, editorMode, selected, hovered);
            case SERVER_LAG -> renderServerLag(graphics, mc, font, cfg, wc, guiW, guiH, editorMode, selected, hovered);
        };
    }

    private static WidgetRect renderCoords(
        GuiGraphicsExtractor graphics, Minecraft mc, Font font, ClearTagsConfig cfg,
        HudWidgetConfig wc, int guiW, int guiH, boolean editorMode, boolean selected, boolean hovered
    ) {
        BlockPos pos = mc.player != null ? mc.player.blockPosition() : BlockPos.ZERO;
        float yaw = mc.player != null ? mc.player.getYRot() : 0.0f;
        String facing = formatFacing(yaw);
        String biome = resolveBiomeName(mc, pos);

        String line1 = font.plainSubstrByWidth(
            "XYZ: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "  [" + facing + "]",
            Math.max(60, guiW - 16)
        );
        String line2 = font.plainSubstrByWidth("Biome: " + biome, Math.max(60, guiW - 16));

        int w = Math.max(font.width(line1), font.width(line2)) + 12;
        int h = font.lineHeight * 2 + 10;
        int x = resolveX(wc.xRatio, w, guiW);
        int y = resolveY(wc.yRatio, h, guiH);

        drawWidgetChrome(graphics, cfg, wc, x, y, w, h, wc.enabled, 0xFF55FFFF, editorMode, selected, hovered);
        int alpha = (!wc.enabled && editorMode) ? 0x88 : 0xFF;
        graphics.text(font, line1, x + 6, y + 4, (alpha << 24) | 0xE8F4FF, true);
        graphics.text(font, line2, x + 6, y + 6 + font.lineHeight, (alpha << 24) | 0x99BBCC, true);

        drawEditorBadgeIfOff(graphics, font, x, y, w, wc.enabled, editorMode);
        return new WidgetRect(WidgetId.COORDS, x, y, w, h, wc.enabled);
    }

    private static WidgetRect renderPerf(
        GuiGraphicsExtractor graphics, Minecraft mc, Font font, ClearTagsConfig cfg,
        HudWidgetConfig wc, int guiW, int guiH, boolean editorMode, boolean selected, boolean hovered
    ) {
        int fps = mc.getFps();
        double tps = TpsTracker.getEstimatedTps();
        int ping = resolvePing(mc);

        String fpsStr = "FPS " + fps;
        String tpsStr = String.format(Locale.ROOT, "TPS %.1f", tps);
        String pingStr = ping >= 0 ? ("Ping " + ping + "ms") : "Local";
        String sep = "  |  ";

        int w = font.width(fpsStr + sep + tpsStr + sep + pingStr) + 12;
        int h = font.lineHeight + 8;
        int x = resolveX(wc.xRatio, w, guiW);
        int y = resolveY(wc.yRatio, h, guiH);

        drawWidgetChrome(graphics, cfg, wc, x, y, w, h, wc.enabled, 0xFF55FFAA, editorMode, selected, hovered);
        int a = (!wc.enabled && editorMode) ? 0x88000000 : 0xFF000000;
        int curX = x + 6;
        int ty = y + 4;

        graphics.text(font, fpsStr, curX, ty, a | 0xFFFFFF, true);
        curX += font.width(fpsStr);
        graphics.text(font, sep, curX, ty, a | 0x667788, true);
        curX += font.width(sep);

        int tpsRgb = tps >= 18.0 ? 0x55FF55 : (tps >= 14.0 ? 0xFFFF55 : 0xFF5555);
        graphics.text(font, tpsStr, curX, ty, a | tpsRgb, true);
        curX += font.width(tpsStr);
        graphics.text(font, sep, curX, ty, a | 0x667788, true);
        curX += font.width(sep);

        int pingRgb = ping < 0 ? 0x88CCFF : (ping <= 80 ? 0x55FF55 : (ping <= 180 ? 0xFFFF55 : 0xFF5555));
        graphics.text(font, pingStr, curX, ty, a | pingRgb, true);

        drawEditorBadgeIfOff(graphics, font, x, y, w, wc.enabled, editorMode);
        return new WidgetRect(WidgetId.PERF, x, y, w, h, wc.enabled);
    }

    /**
     * Computes how many pixels upward vanilla's held item tooltip (extractSelectedItemName) should shift
     * so it never collides with ClearTags' Horizontal Hotbar Armor HUD (accounting for underwater air bubbles).
     */
    public static int getSelectedItemNameShiftUp(Minecraft mc, int guiH) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.miniHudEnabled || cfg.hudArmor == null || !cfg.hudArmor.enabled) return 0;
        if (cfg.hudArmorStyle != ClearTagsConfig.ArmorHudStyle.HOTBAR) return 0;
        if (mc == null || mc.player == null || mc.player.isSpectator()) return 0;

        boolean anyArmor = false;
        for (EquipmentSlot slot : ARMOR_ONLY_SLOTS) {
            if (!mc.player.getItemBySlot(slot).isEmpty()) {
                anyArmor = true;
                break;
            }
        }
        if (!anyArmor) return 0;

        int armorTopY = computeHotbarArmorTopY(mc, guiH);
        boolean survival = mc.gameMode != null && mc.gameMode.canHurtPlayer();
        int vanillaItemNameY = survival ? (guiH - 59) : (guiH - 45);
        int desiredItemNameY = armorTopY - 9;
        return Math.max(0, vanillaItemNameY - desiredItemNameY);
    }

    private static int computeHotbarArmorTopY(Minecraft mc, int guiH) {
        boolean survival = mc != null && mc.gameMode != null && mc.gameMode.canHurtPlayer();
        int baseBottomY;
        if (!survival) {
            // Creative/Spectator: no hunger or air bar, dock neatly right above hotbar
            baseBottomY = guiH - 22;
        } else {
            // Survival: hunger bar occupies [guiH - 39 .. guiH - 30]
            int rightRows = 1;
            if (mc.player != null) {
                if (mc.player.getVehicle() instanceof LivingEntity mount && mount.showVehicleHealth()) {
                    int hearts = (int) Math.ceil(mount.getMaxHealth() / 2.0f);
                    rightRows = Math.max(rightRows, Math.min(3, (hearts + 9) / 10));
                }
                boolean showAir = mc.player.isEyeInFluid(FluidTags.WATER)
                    || mc.player.getAirSupply() < mc.player.getMaxAirSupply();
                if (showAir) {
                    rightRows += 1;
                }
            }
            // Sit snugly right above the hunger/air bar
            baseBottomY = guiH - 30 - rightRows * 10 + 2;
        }
        // Widget total height: 6px compact % label + 1px gap + 16px icon = 23px
        return baseBottomY - 23;
    }

    private static WidgetRect renderArmor(
        GuiGraphicsExtractor graphics, Minecraft mc, Font font, ClearTagsConfig cfg,
        HudWidgetConfig wc, int guiW, int guiH, boolean editorMode, boolean selected, boolean hovered
    ) {
        if (cfg.hudArmorStyle == ClearTagsConfig.ArmorHudStyle.HOTBAR) {
            return renderArmorHotbarHorizontal(graphics, mc, font, cfg, wc, guiW, guiH, editorMode, selected, hovered);
        }

        List<ItemStack> rows = new ArrayList<>(6);
        if (mc.player != null) {
            for (EquipmentSlot slot : DURABILITY_SLOTS) {
                ItemStack stack = mc.player.getItemBySlot(slot);
                if (!stack.isEmpty() && stack.isDamageableItem()) {
                    rows.add(stack);
                }
            }
        }
        if (rows.isEmpty()) {
            if (!editorMode) return null;
            rows.add(new ItemStack(Items.NETHERITE_HELMET));
            rows.add(new ItemStack(Items.NETHERITE_CHESTPLATE));
            rows.add(new ItemStack(Items.NETHERITE_PICKAXE));
        }

        int maxTextW = 0;
        List<String> labels = new ArrayList<>(rows.size());
        List<Integer> colors = new ArrayList<>(rows.size());
        for (ItemStack st : rows) {
            int max = Math.max(1, st.getMaxDamage());
            int rem = Math.max(0, max - st.getDamageValue());
            float ratio = Math.max(0.0f, Math.min(1.0f, rem / (float) max));
            int pct = Math.max(0, Math.min(100, (int) Math.round(ratio * 100.0f)));
            String txt = rem + " (" + pct + "%)";
            labels.add(txt);
            colors.add(durabilityGradientRgb(ratio));
            maxTextW = Math.max(maxTextW, font.width(txt));
        }

        int rowH = 17;
        int w = 22 + maxTextW + 10;
        int h = rows.size() * rowH + 6;
        int x = resolveX(wc.xRatio, w, guiW);
        int y = resolveY(wc.yRatio, h, guiH);

        drawWidgetChrome(graphics, cfg, wc, x, y, w, h, wc.enabled, 0xFF66CCFF, editorMode, selected, hovered);
        int a = (!wc.enabled && editorMode) ? 0x88000000 : 0xFF000000;
        for (int i = 0; i < rows.size(); i++) {
            int ry = y + 3 + i * rowH;
            graphics.item(rows.get(i), x + 4, ry);
            graphics.itemDecorations(font, rows.get(i), x + 4, ry);
            graphics.text(font, labels.get(i), x + 23, ry + 4, a | colors.get(i), true);
        }

        drawEditorBadgeIfOff(graphics, font, x, y, w, wc.enabled, editorMode);
        return new WidgetRect(WidgetId.ARMOR, x, y, w, h, wc.enabled);
    }

    /**
     * Horizontal Hotbar-docked Armor HUD:
     * - Armor pieces ONLY (Head, Chest, Legs, Feet — no mainhand/offhand)
     * - Aligned cleanly directly above the hunger bar (x = guiW/2 + 10, width = 80px)
     * - Compact color-coded "XX%" centered directly above each piece
     * - Shifts smoothly upward when underwater air bubbles or mount hearts are visible
     */
    private static WidgetRect renderArmorHotbarHorizontal(
        GuiGraphicsExtractor graphics, Minecraft mc, Font font, ClearTagsConfig cfg,
        HudWidgetConfig wc, int guiW, int guiH, boolean editorMode, boolean selected, boolean hovered
    ) {
        if (!editorMode && mc.player != null && mc.player.isSpectator()) {
            return null;
        }
        ItemStack[] pieces = new ItemStack[4];
        boolean anyEquipped = false;
        if (mc.player != null) {
            for (int i = 0; i < 4; i++) {
                pieces[i] = mc.player.getItemBySlot(ARMOR_ONLY_SLOTS[i]);
                if (!pieces[i].isEmpty()) {
                    anyEquipped = true;
                }
            }
        }
        if (!anyEquipped) {
            if (!editorMode) return null;
            pieces[0] = new ItemStack(Items.NETHERITE_HELMET);
            pieces[1] = new ItemStack(Items.NETHERITE_CHESTPLATE);
            pieces[2] = new ItemStack(Items.NETHERITE_LEGGINGS);
            pieces[3] = new ItemStack(Items.NETHERITE_BOOTS);
        }

        int slotW = 20;
        int w = slotW * 4; // 80px — matches the 81px hunger bar width!
        int h = 23;
        int x = guiW / 2 + 10;
        int y = computeHotbarArmorTopY(mc, guiH);

        // Hotbar mode intentionally disables HUD Border (Bar/Full) so it stays sleek above the hunger bar
        if (cfg.hudShowBackground) {
            int bg = (!wc.enabled && editorMode) ? 0x440A0E14 : 0x880A0F18;
            graphics.fill(x, y, x + w, y + h, bg);
        } else if (editorMode) {
            graphics.fill(x, y, x + w, y + h, (!wc.enabled ? 0x1E0A0E14 : 0x260A1018));
        }
        if (editorMode) {
            int guideColor = selected ? 0xFF55FFFF : (hovered ? 0xCC99EEFF : 0x447799AA);
            graphics.outline(x, y, w, h, guideColor);
        }

        int alpha = (!wc.enabled && editorMode) ? 0x88000000 : 0xFF000000;
        float textScale = 0.65f;
        Matrix3x2fStack pose = graphics.pose();

        for (int i = 0; i < 4; i++) {
            ItemStack st = pieces[i];
            if (st == null || st.isEmpty()) continue;

            int colX = x + i * slotW;
            int iconX = colX + 2;
            int iconY = y + 7;
            graphics.item(st, iconX, iconY);
            graphics.itemDecorations(font, st, iconX, iconY);

            if (st.isDamageableItem() && st.getMaxDamage() > 0) {
                int max = st.getMaxDamage();
                int rem = Math.max(0, max - st.getDamageValue());
                float ratio = Math.max(0.0f, Math.min(1.0f, rem / (float) max));
                int pct = Math.max(0, Math.min(100, (int) Math.round(ratio * 100.0f)));
                String pctText = pct + "%";
                int rgb = durabilityGradientRgb(ratio);

                float centerX = colX + slotW * 0.5f;
                int tw = font.width(pctText);
                pose.pushMatrix();
                pose.translate(centerX, y + 3.0f);
                pose.scale(textScale, textScale);
                graphics.text(font, pctText, Math.round(-tw * 0.5f), 0, alpha | rgb, true);
                pose.popMatrix();
            }
        }

        drawEditorBadgeIfOff(graphics, font, x, y, w, wc.enabled, editorMode);
        return new WidgetRect(WidgetId.ARMOR, x, y, w, h, wc.enabled);
    }

    private static WidgetRect renderPotions(
        GuiGraphicsExtractor graphics, Minecraft mc, Font font, ClearTagsConfig cfg,
        HudWidgetConfig wc, int guiW, int guiH, boolean editorMode, boolean selected, boolean hovered
    ) {
        List<MobEffectInstance> active = new ArrayList<>();
        if (mc.player != null) {
            Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
            active.addAll(effects);
        }
        if (active.isEmpty()) {
            if (!editorMode) return null;
            active.add(new MobEffectInstance(MobEffects.SPEED, 20 * 145, 1));
            active.add(new MobEffectInstance(MobEffects.STRENGTH, 20 * 48, 0));
        }

        int maxTextW = 0;
        List<String> lines = new ArrayList<>(active.size());
        List<Integer> colors = new ArrayList<>(active.size());
        for (MobEffectInstance inst : active) {
            String name = inst.getEffect().value().getDisplayName().getString();
            String lvl = inst.getAmplifier() > 0 ? (" " + toRoman(inst.getAmplifier() + 1)) : "";
            String dur = inst.isInfiniteDuration() ? "\u221e" : formatDuration(inst.getDuration());
            String line = name + lvl + "  " + dur;
            lines.add(line);
            maxTextW = Math.max(maxTextW, font.width(line));

            boolean low = !inst.isInfiniteDuration() && inst.getDuration() <= 200;
            colors.add(low ? 0xFFFF6655 : (0xFF000000 | (inst.getEffect().value().getColor() & 0xFFFFFF)));
        }

        int rowH = 15;
        int w = 18 + maxTextW + 10;
        int h = active.size() * rowH + 6;
        int x = resolveX(wc.xRatio, w, guiW);
        int y = resolveY(wc.yRatio, h, guiH);

        drawWidgetChrome(graphics, cfg, wc, x, y, w, h, wc.enabled, 0xFFBB77FF, editorMode, selected, hovered);
        int a = (!wc.enabled && editorMode) ? 0x88000000 : 0xFF000000;
        for (int i = 0; i < active.size(); i++) {
            MobEffectInstance inst = active.get(i);
            int ry = y + 3 + i * rowH;
            Holder<MobEffect> holder = inst.getEffect();
            Identifier sprite = Hud.getMobEffectSprite(holder);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x + 5, ry + 1, 12, 12);
            int rgb = colors.get(i) & 0xFFFFFF;
            // Ensure dark potion colors stay legible on dark glass
            int brightRgb = brightenForDarkBg(rgb);
            graphics.text(font, lines.get(i), x + 20, ry + 3, a | brightRgb, true);
        }

        drawEditorBadgeIfOff(graphics, font, x, y, w, wc.enabled, editorMode);
        return new WidgetRect(WidgetId.POTIONS, x, y, w, h, wc.enabled);
    }

    private static WidgetRect renderServerLag(
        GuiGraphicsExtractor graphics, Minecraft mc, Font font, ClearTagsConfig cfg,
        HudWidgetConfig wc, int guiW, int guiH, boolean editorMode, boolean selected, boolean hovered
    ) {
        double lagSec = editorMode ? 3.4 : TpsTracker.getSecondsSinceLastPacket(mc);
        if (!editorMode && lagSec < 1.5) {
            return null;
        }

        String text = Component.translatable("hud.cleartags.server_not_responding", String.format(Locale.ROOT, "%.1f", lagSec)).getString();
        int w = font.width(text) + 14;
        int h = font.lineHeight + 8;
        int x = resolveX(wc.xRatio, w, guiW);
        int y = resolveY(wc.yRatio, h, guiH);

        boolean severe = lagSec >= 4.0;
        int accent = severe ? 0xFFFF4444 : 0xFFFFAA33;
        drawWidgetChrome(graphics, cfg, wc, x, y, w, h, wc.enabled, accent, editorMode, selected, hovered);
        int a = (!wc.enabled && editorMode) ? 0x88000000 : 0xFF000000;
        graphics.text(font, text, x + 7, y + 4, a | (severe ? 0xFF5555 : 0xFFCC55), true);

        drawEditorBadgeIfOff(graphics, font, x, y, w, wc.enabled, editorMode);
        return new WidgetRect(WidgetId.SERVER_LAG, x, y, w, h, wc.enabled);
    }

    private static void drawWidgetChrome(
        GuiGraphicsExtractor graphics,
        ClearTagsConfig cfg,
        HudWidgetConfig wc,
        int x, int y, int w, int h,
        boolean enabled,
        int accentArgb,
        boolean editorMode,
        boolean selected,
        boolean hovered
    ) {
        // 1. Glass controls ONLY the translucent dark background fill (live previewed in editor too!)
        if (cfg.hudShowBackground) {
            int bg = (!enabled && editorMode) ? 0x440A0E14 : 0x990A0F18;
            graphics.fill(x, y, x + w, y + h, bg);
        } else if (editorMode) {
            // Very subtle tint in editor only so drag bounds stay visible when Glass is OFF
            graphics.fill(x, y, x + w, y + h, (!enabled ? 0x1E0A0E14 : 0x260A1018));
        }

        // 2. Border style (BAR / FULL / OFF) is completely independent from Glass
        ClearTagsConfig.HudBorderStyle style = cfg.hudBorderStyle != null
            ? cfg.hudBorderStyle : ClearTagsConfig.HudBorderStyle.BAR;
        int effectiveAccent = enabled ? accentArgb : 0x66777777;

        switch (style) {
            case BAR -> {
                if (cfg.hudShowBackground) {
                    graphics.outline(x, y, w, h, enabled ? 0x773A4A5E : 0x44555555);
                }
                graphics.fill(x, y, x + 2, y + h, effectiveAccent);
            }
            case FULL -> {
                graphics.outline(x, y, w, h, effectiveAccent);
            }
            case OFF -> {
                // No decorative bar or colored border
            }
        }

        // 3. Editor selection / hover highlight ring + smart anchor corner bracket
        if (editorMode && (selected || hovered || (!cfg.hudShowBackground && style == ClearTagsConfig.HudBorderStyle.OFF))) {
            int guideColor = selected ? 0xFF55FFFF : (hovered ? 0xCC99EEFF : 0x447799AA);
            graphics.outline(x, y, w, h, guideColor);
            if (selected || hovered) {
                // Show which corner is pinned so growth direction (up/down, left/right) is immediately clear
                boolean right = wc.xRatio >= 0.5f;
                boolean bottom = wc.yRatio >= 0.5f;
                int ax = right ? (x + w - 6) : x;
                int ay = bottom ? (y + h - 2) : y;
                graphics.fill(ax, ay, ax + 6, ay + 2, 0xFFFFDD55);
                int vx = right ? (x + w - 2) : x;
                int vy = bottom ? (y + h - 6) : y;
                graphics.fill(vx, vy, vx + 2, vy + 6, 0xFFFFDD55);
            }
        }
    }

    private static void drawEditorBadgeIfOff(GuiGraphicsExtractor graphics, Font font, int x, int y, int w, boolean enabled, boolean editorMode) {
        if (editorMode && !enabled) {
            String off = "[OFF]";
            int ow = font.width(off);
            graphics.fill(x + w - ow - 4, y - 9, x + w, y, 0xCC441111);
            graphics.text(font, off, x + w - ow - 2, y - 8, 0xFFFF7777, false);
        }
    }

    /**
     * Smart horizontal anchoring:
     * - Left half (xRatio < 0.5): left edge is pinned -> widget grows RIGHTWARD as text gets wider.
     * - Right half (xRatio >= 0.5): right edge is pinned -> widget grows LEFTWARD, staying flush on the right.
     */
    private static int resolveX(float xRatio, int size, int limit) {
        int raw = (xRatio >= 0.5f)
            ? (Math.round(xRatio * limit) - size)
            : Math.round(xRatio * limit);
        return clampCoord(raw, size, limit);
    }

    /**
     * Smart vertical anchoring:
     * - Top half (yRatio < 0.5): top edge is pinned -> widget grows DOWNWARD as rows increase.
     * - Bottom half (yRatio >= 0.5): bottom edge is pinned -> widget grows UPWARD, never colliding with widgets below!
     */
    private static int resolveY(float yRatio, int size, int limit) {
        int raw = (yRatio >= 0.5f)
            ? (Math.round(yRatio * limit) - size)
            : Math.round(yRatio * limit);
        return clampCoord(raw, size, limit);
    }

    private static int clampCoord(int val, int size, int limit) {
        return Math.max(2, Math.min(Math.max(2, limit - size - 2), val));
    }

    private static int resolvePing(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null || mc.isLocalServer()) return -1;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info != null ? info.getLatency() : -1;
    }

    private static String resolveBiomeName(Minecraft mc, BlockPos pos) {
        if (mc.level == null) return "Plains";
        Holder<Biome> holder = mc.level.getBiome(pos);
        return holder.unwrapKey()
            .map(key -> formatIdentifierTitle(key.identifier().getPath()))
            .orElse("Unknown");
    }

    private static String formatIdentifierTitle(String path) {
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }

    private static String formatFacing(float yaw) {
        float norm = ((yaw % 360.0f) + 360.0f) % 360.0f;
        if (norm >= 337.5f || norm < 22.5f) return "S +Z";
        if (norm < 67.5f) return "SW";
        if (norm < 112.5f) return "W -X";
        if (norm < 157.5f) return "NW";
        if (norm < 202.5f) return "N -Z";
        if (norm < 247.5f) return "NE";
        if (norm < 292.5f) return "E +X";
        return "SE";
    }

    private static String formatDuration(int ticks) {
        int totalSec = Math.max(0, ticks / 20);
        int min = totalSec / 60;
        int sec = totalSec % 60;
        return String.format(Locale.ROOT, "%d:%02d", min, sec);
    }

    private static String toRoman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    public static int durabilityGradientRgb(float ratio) {
        // Smooth vivid Green (100%) -> Yellow (50%) -> Orange -> Red (0%), matching vanilla durability hue curve
        float clamped = Math.max(0.0f, Math.min(1.0f, ratio));
        float hue = clamped / 3.0f;
        return java.awt.Color.HSBtoRGB(hue, 0.78f, 1.0f) & 0xFFFFFF;
    }

    private static int brightenForDarkBg(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int lum = (r * 3 + g * 6 + b) / 10;
        if (lum < 120) {
            r = Math.min(255, r + 90);
            g = Math.min(255, g + 90);
            b = Math.min(255, b + 90);
        }
        return (r << 16) | (g << 8) | b;
    }
}
