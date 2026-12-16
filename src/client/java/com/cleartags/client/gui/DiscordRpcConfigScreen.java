package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.util.DiscordRpcManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class DiscordRpcConfigScreen extends Screen {
    @Nullable
    private final Screen parent;
    private final boolean advancedUnlocked;

    private EditBox clientIdBox;
    private EditBox largeKeyBox;
    private EditBox smallKeyBox;

    private int leftX;
    private int rightX;
    private int fullW;
    private int colW;
    private int colGap;
    private int clientIdLabelY;
    private int clientIdBoxY;
    private int keysLabelY;
    private int keysBoxY;
    private int previewTopY;
    private int previewH;
    private int footerHintY;

    public DiscordRpcConfigScreen(@Nullable Screen parent) {
        this(parent, false);
    }

    private DiscordRpcConfigScreen(@Nullable Screen parent, boolean advancedUnlocked) {
        super(Component.translatable("screen.cleartags.discord_rpc.title"));
        this.parent = parent;
        this.advancedUnlocked = advancedUnlocked;
    }

    @Override
    protected void init() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (this.minecraft != null) {
            DiscordRpcManager.refreshSnapshotFromGame(this.minecraft);
        }

        this.colW = 152;
        this.colGap = 8;
        this.fullW = colW * 2 + colGap; // 312px
        this.leftX = (this.width - fullW) / 2;
        this.rightX = leftX + colW + colGap;

        int totalH = 228;
        int y = Math.max(26, (this.height - totalH) / 2);

        // Row 1: Enable RPC toggle & Auto Server Icon toggle
        this.addRenderableWidget(
            CycleButton.onOffBuilder(cfg.discordRpcEnabled)
                .create(
                    leftX, y, colW, 20,
                    Component.translatable("option.cleartags.discord_rpc"),
                    (btn, val) -> {
                        cfg.discordRpcEnabled = val;
                        ClearTagsConfig.save();
                        DiscordRpcManager.requestReconnect();
                    }
                )
        );
        this.addRenderableWidget(
            CycleButton.onOffBuilder(cfg.discordRpcShowServerIcon)
                .create(
                    rightX, y, colW, 20,
                    Component.translatable("option.cleartags.discord_rpc_server_icon"),
                    (btn, val) -> {
                        cfg.discordRpcShowServerIcon = val;
                        ClearTagsConfig.save();
                        if (this.minecraft != null) {
                            DiscordRpcManager.refreshSnapshotFromGame(this.minecraft);
                        }
                        DiscordRpcManager.requestReconnect();
                    }
                )
        );
        y += 28;

        // Row 2: Discord Application Client ID (locked & grayed out by default; click triggers warning dialog)
        this.clientIdLabelY = y;
        y += 12;
        this.clientIdBoxY = y;
        this.clientIdBox = new EditBox(
            this.font, leftX, y, fullW, 20,
            Component.translatable("field.cleartags.discord_client_id")
        );
        this.clientIdBox.setMaxLength(24);
        String storedCustomId = cfg.discordRpcClientId != null ? cfg.discordRpcClientId.trim() : "";
        if (ClearTagsConfig.DEFAULT_DISCORD_RPC_CLIENT_ID.equals(storedCustomId)) {
            storedCustomId = "";
        }
        this.clientIdBox.setValue(storedCustomId);
        this.clientIdBox.setHint(
            advancedUnlocked
                ? Component.translatable("hint.cleartags.discord_client_id")
                : Component.translatable("hint.cleartags.discord_client_id_locked")
        );
        this.clientIdBox.setEditable(advancedUnlocked);
        this.clientIdBox.active = advancedUnlocked;
        this.addRenderableWidget(this.clientIdBox);
        if (advancedUnlocked) {
            this.setInitialFocus(this.clientIdBox);
        }
        y += 26;

        // Row 3: Default Large Image Key & Small Image Key (also locked & grayed out with Client ID)
        this.keysLabelY = y;
        y += 12;
        this.keysBoxY = y;
        this.largeKeyBox = new EditBox(
            this.font, leftX, y, colW, 20,
            Component.translatable("field.cleartags.discord_large_key")
        );
        this.largeKeyBox.setMaxLength(128);
        this.largeKeyBox.setValue(cfg.discordRpcLargeImageKey != null ? cfg.discordRpcLargeImageKey : "default_icon");
        this.largeKeyBox.setHint(Component.literal("default_icon"));
        this.largeKeyBox.setEditable(advancedUnlocked);
        this.largeKeyBox.active = advancedUnlocked;
        this.addRenderableWidget(this.largeKeyBox);

        this.smallKeyBox = new EditBox(
            this.font, rightX, y, colW, 20,
            Component.translatable("field.cleartags.discord_small_key")
        );
        this.smallKeyBox.setMaxLength(128);
        this.smallKeyBox.setValue(cfg.discordRpcSmallImageKey != null ? cfg.discordRpcSmallImageKey : "minecraft_icon");
        this.smallKeyBox.setHint(Component.literal("minecraft_icon"));
        this.smallKeyBox.setEditable(advancedUnlocked);
        this.smallKeyBox.active = advancedUnlocked;
        this.addRenderableWidget(this.smallKeyBox);
        y += 28;

        // Live preview card
        this.previewTopY = y;
        this.previewH = 58;
        y += previewH + 10;

        // Footer: Apply & Reconnect | Done
        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.rpc_apply"), btn -> saveAndApply())
                .bounds(leftX, y, colW, 20)
                .build()
        );
        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, btn -> {
                saveAndApply();
                this.onClose();
            }).bounds(rightX, y, colW, 20).build()
        );
        this.footerHintY = y + 26;
    }

    private void saveAndApply() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (this.advancedUnlocked) {
            if (this.clientIdBox != null) {
                cfg.discordRpcClientId = this.clientIdBox.getValue().trim();
            }
            if (this.largeKeyBox != null) {
                cfg.discordRpcLargeImageKey = this.largeKeyBox.getValue().trim();
            }
            if (this.smallKeyBox != null) {
                cfg.discordRpcSmallImageKey = this.smallKeyBox.getValue().trim();
            }
        }
        ClearTagsConfig.save();
        if (this.minecraft != null) {
            DiscordRpcManager.refreshSnapshotFromGame(this.minecraft);
        }
        DiscordRpcManager.requestReconnect();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (!advancedUnlocked && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();
            boolean clickedClientId = mx >= leftX && mx <= leftX + fullW && my >= clientIdBoxY && my <= clientIdBoxY + 20;
            boolean clickedLargeKey = mx >= leftX && mx <= leftX + colW && my >= keysBoxY && my <= keysBoxY + 20;
            boolean clickedSmallKey = mx >= rightX && mx <= rightX + colW && my >= keysBoxY && my <= keysBoxY + 20;
            if (clickedClientId || clickedLargeKey || clickedSmallKey) {
                if (this.minecraft != null) {
                    this.minecraft.getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f)
                    );
                    this.minecraft.gui.setScreen(new ClientIdWarningScreen(this.parent));
                }
                return true;
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        graphics.centeredText(this.font, this.title, this.width / 2, 14, 0xFFFFFFFF);

        // Field labels
        int advLabelColor = advancedUnlocked ? 0xFFD0DCE8 : 0xFF88929E;
        graphics.text(this.font, Component.translatable("field.cleartags.discord_client_id"), leftX, clientIdLabelY, advLabelColor, true);
        graphics.text(this.font, Component.translatable("field.cleartags.discord_large_key"), leftX, keysLabelY, advLabelColor, true);
        graphics.text(this.font, Component.translatable("field.cleartags.discord_small_key"), rightX, keysLabelY, advLabelColor, true);

        // Subtle grayed-out mask over all 3 locked advanced RPC boxes
        if (!advancedUnlocked) {
            drawLockedMask(graphics, leftX, clientIdBoxY, fullW, 20, mouseX, mouseY);
            drawLockedMask(graphics, leftX, keysBoxY, colW, 20, mouseX, mouseY);
            drawLockedMask(graphics, rightX, keysBoxY, colW, 20, mouseX, mouseY);
        }

        // Discord-style live status & presence preview card
        graphics.fill(leftX, previewTopY, leftX + fullW, previewTopY + previewH, 0xCC11131A);
        graphics.outline(leftX, previewTopY, fullW, previewH, 0xAA5865F2);

        DiscordRpcManager.RpcStatus st = DiscordRpcManager.getStatus();
        Component statusComp = Component.translatable("label.cleartags.rpc_status")
            .append(Component.literal(": "))
            .append(Component.translatable(st.translationKey()).withStyle(s -> s.withColor(st.color())));
        graphics.text(this.font, statusComp, leftX + 8, previewTopY + 6, 0xFFFFFFFF, true);

        DiscordRpcManager.PresenceSnapshot snap = DiscordRpcManager.getCurrentPreview();
        String line1 = snap.details() != null ? snap.details() : "";
        String line2 = snap.state() != null ? snap.state() : "";
        String line3 = snap.smallText() != null ? snap.smallText() : "";
        if (snap.startEpochSec() > 0L) {
            long elapsed = Math.max(0L, (System.currentTimeMillis() / 1000L) - snap.startEpochSec());
            long hrs = elapsed / 3600;
            long mins = (elapsed % 3600) / 60;
            long secs = elapsed % 60;
            String timer = hrs > 0
                ? String.format("%02d:%02d:%02d", hrs, mins, secs)
                : String.format("%02d:%02d", mins, secs);
            line3 = line3 + "  (" + timer + ")";
        }

        int maxW = fullW - 16;
        graphics.text(this.font, clip(line1, maxW), leftX + 8, previewTopY + 20, 0xFFE8EEF5, false);
        graphics.text(this.font, clip(line2, maxW), leftX + 8, previewTopY + 32, 0xFFB5C0CE, false);
        graphics.text(this.font, clip(line3, maxW), leftX + 8, previewTopY + 44, 0xFF7FA8E8, false);

        graphics.centeredText(
            this.font,
            Component.translatable("hint.cleartags.discord_rpc_usage_1"),
            this.width / 2,
            footerHintY,
            0xFFAAAAAA
        );
        graphics.centeredText(
            this.font,
            Component.translatable("hint.cleartags.discord_rpc_usage_2"),
            this.width / 2,
            footerHintY + 11,
            0xFF8899AA
        );
    }

    private static void drawLockedMask(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int mouseX, int mouseY) {
        boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x6622262E);
        graphics.outline(x, y, w, h, hovered ? 0xBBFFAA55 : 0x88606875);
    }

    private String clip(String s, int maxW) {
        if (s == null) return "";
        if (this.font.width(s) <= maxW) return s;
        return this.font.plainSubstrByWidth(s, Math.max(0, maxW - 10)) + "...";
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    /**
     * Confirmation warning modal shown when a user clicks the locked Discord Client ID field.
     * Red button = Unlock & Edit; Green button = Exit safely without editing.
     */
    private static final class ClientIdWarningScreen extends Screen {
        @Nullable
        private final Screen configParent;
        private int boxX;
        private int boxY;
        private int boxW;
        private int boxH;
        private int redBtnX;
        private int greenBtnX;
        private int btnY;
        private int btnW;

        ClientIdWarningScreen(@Nullable Screen configParent) {
            super(Component.translatable("screen.cleartags.rpc_warn.title"));
            this.configParent = configParent;
        }

        @Override
        protected void init() {
            this.boxW = 316;
            this.boxH = 104;
            this.boxX = (this.width - boxW) / 2;
            this.boxY = (this.height - boxH) / 2;

            this.btnW = 128;
            int gap = 16;
            this.redBtnX = this.width / 2 - gap / 2 - btnW;
            this.greenBtnX = this.width / 2 + gap / 2;
            this.btnY = boxY + boxH - 28;

            // Red button: Edit (unlocks Client ID box)
            this.addRenderableWidget(
                Button.builder(
                    Component.translatable("button.cleartags.rpc_warn_edit").withStyle(s -> s.withColor(0xFF5555)),
                    btn -> {
                        if (this.minecraft != null) {
                            this.minecraft.gui.setScreen(new DiscordRpcConfigScreen(this.configParent, true));
                        }
                    }
                ).bounds(redBtnX, btnY, btnW, 20).build()
            );

            // Green button: Exit (returns safely without unlocking)
            this.addRenderableWidget(
                Button.builder(
                    Component.translatable("button.cleartags.rpc_warn_exit").withStyle(s -> s.withColor(0x55FF66)),
                    btn -> this.onClose()
                ).bounds(greenBtnX, btnY, btnW, 20).build()
            );
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            // Dimmed backdrop + crisp warning modal box
            graphics.fill(0, 0, this.width, this.height, 0xB806080E);
            graphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xEE12141C);
            graphics.outline(boxX, boxY, boxW, boxH, 0xEEFF5555);

            super.extractRenderState(graphics, mouseX, mouseY, partialTick);

            // Color-coded outer accent borders on the Red (Edit) and Green (Exit) buttons
            graphics.outline(redBtnX - 1, btnY - 1, btnW + 2, 22, 0xDDFF4444);
            graphics.outline(greenBtnX - 1, btnY - 1, btnW + 2, 22, 0xDD44EE66);

            // Warning header
            graphics.centeredText(
                this.font,
                Component.translatable("screen.cleartags.rpc_warn.title"),
                this.width / 2,
                boxY + 12,
                0xFFFF6655
            );

            // Auto-wrapped warning message
            List<FormattedCharSequence> lines = this.font.split(
                Component.translatable("message.cleartags.rpc_warn_body"),
                boxW - 28
            );
            int textY = boxY + 32;
            for (FormattedCharSequence line : lines) {
                graphics.centeredText(this.font, line, this.width / 2, textY, 0xFFF2F5FA);
                textY += this.font.lineHeight + 3;
            }
        }

        @Override
        public void onClose() {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new DiscordRpcConfigScreen(this.configParent, false));
            }
        }
    }
}
