package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ConfigProfileManager;
import com.cleartags.client.render.BlockSearcherRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ConfigProfilesScreen extends Screen {
    private static final int ROWS_PER_PAGE = 6;

    @Nullable
    private final Screen parent;
    private EditBox nameBox;
    private int page = 0;
    private boolean confirmReset = false;
    @Nullable
    private String pendingSaveProfile = null;
    @Nullable
    private String pendingDeleteProfile = null;
    private int panelLeft;
    private int panelWidth;
    private int listTop;
    private final int rowStep = 24;
    private List<String> profiles = List.of();

    public ConfigProfilesScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.cleartags.profiles"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.profiles = ConfigProfileManager.listProfiles();
        this.panelWidth = Math.min(360, this.width - 28);
        this.panelLeft = (this.width - panelWidth) / 2;
        int topY = Math.max(30, (this.height - 235) / 2);

        int saveBtnW = 84;
        this.nameBox = this.addRenderableWidget(new EditBox(
            this.font, panelLeft, topY, panelWidth - saveBtnW - 6, 20,
            Component.translatable("field.cleartags.profile_name")
        ));
        this.nameBox.setMaxLength(28);
        this.nameBox.setHint(Component.translatable("field.cleartags.profile_name"));

        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.save_profile"), btn -> saveFromInput())
            .bounds(panelLeft + panelWidth - saveBtnW, topY, saveBtnW, 20)
            .build());

        this.listTop = topY + 28;
        int totalPages = Math.max(1, (profiles.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
        this.page = Math.max(0, Math.min(totalPages - 1, this.page));

        int start = page * ROWS_PER_PAGE;
        int end = Math.min(profiles.size(), start + ROWS_PER_PAGE);

        int saveRowW = 46;
        int delW = 42;
        int loadW = 44;

        for (int i = start; i < end; i++) {
            String profileName = profiles.get(i);
            int y = listTop + (i - start) * rowStep;
            int xRight = panelLeft + panelWidth;
            // Swapped order: [Load] [Del] [Save] so Del & Save are both protected with Sure? confirmation
            int saveRowX = xRight - saveRowW;
            int delX = saveRowX - 4 - delW;
            int loadX = delX - 4 - loadW;

            this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.load_short"), btn -> {
                pendingSaveProfile = null;
                pendingDeleteProfile = null;
                confirmReset = false;
                if (ConfigProfileManager.loadProfile(profileName)) {
                    BlockSearcherRenderer.markRulesDirty();
                    notifyOverlay(Component.translatable("message.cleartags.profile_loaded", profileName).withStyle(ChatFormatting.AQUA));
                    rebuildWidgets();
                }
            }).bounds(loadX, y, loadW, 20).build());

            boolean confirmingDel = profileName.equals(pendingDeleteProfile);
            this.addRenderableWidget(Button.builder(
                confirmingDel
                    ? Component.translatable("button.cleartags.sure").withStyle(ChatFormatting.RED)
                    : Component.translatable("button.cleartags.delete_short"),
                btn -> {
                    if (!profileName.equals(pendingDeleteProfile)) {
                        pendingDeleteProfile = profileName;
                        pendingSaveProfile = null;
                        confirmReset = false;
                        rebuildWidgets();
                    } else {
                        pendingDeleteProfile = null;
                        ConfigProfileManager.deleteProfile(profileName);
                        rebuildWidgets();
                    }
                }
            ).bounds(delX, y, delW, 20).build());

            boolean confirmingSave = profileName.equals(pendingSaveProfile);
            this.addRenderableWidget(Button.builder(
                confirmingSave
                    ? Component.translatable("button.cleartags.sure").withStyle(ChatFormatting.YELLOW)
                    : Component.translatable("button.cleartags.save"),
                btn -> {
                    if (!profileName.equals(pendingSaveProfile)) {
                        pendingSaveProfile = profileName;
                        pendingDeleteProfile = null;
                        confirmReset = false;
                        rebuildWidgets();
                    } else {
                        pendingSaveProfile = null;
                        if (ConfigProfileManager.saveProfile(profileName)) {
                            notifyOverlay(Component.translatable("message.cleartags.profile_saved", profileName).withStyle(ChatFormatting.GREEN));
                            rebuildWidgets();
                        }
                    }
                }
            ).bounds(saveRowX, y, saveRowW, 20).build());
        }

        int navY = listTop + ROWS_PER_PAGE * rowStep + 6;
        Button prevBtn = this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> {
            if (page > 0) {
                page--;
                pendingSaveProfile = null;
                pendingDeleteProfile = null;
                confirmReset = false;
                rebuildWidgets();
            }
        }).bounds(panelLeft, navY, 72, 20).build());
        prevBtn.active = page > 0;

        this.addRenderableWidget(Button.builder(
            confirmReset
                ? Component.translatable("button.cleartags.confirm_reset").withStyle(ChatFormatting.RED)
                : Component.translatable("button.cleartags.profile_reset_defaults"),
            btn -> {
                if (!confirmReset) {
                    confirmReset = true;
                    pendingSaveProfile = null;
                    pendingDeleteProfile = null;
                    rebuildWidgets();
                } else {
                    confirmReset = false;
                    ClearTagsConfig.resetToDefaults();
                    BlockSearcherRenderer.markRulesDirty();
                    notifyOverlay(Component.translatable("message.cleartags.defaults_restored").withStyle(ChatFormatting.YELLOW));
                    rebuildWidgets();
                }
            }
        ).bounds(panelLeft + 76, navY, 114, 20).build());

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> onClose())
            .bounds(panelLeft + 194, navY, panelWidth - 270, 20)
            .build());

        Button nextBtn = this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.next_page"), btn -> {
            if (page + 1 < totalPages) {
                page++;
                pendingSaveProfile = null;
                pendingDeleteProfile = null;
                confirmReset = false;
                rebuildWidgets();
            }
        }).bounds(panelLeft + panelWidth - 72, navY, 72, 20).build());
        nextBtn.active = page + 1 < totalPages;
    }

    private void saveFromInput() {
        if (nameBox == null) return;
        String clean = ConfigProfileManager.sanitizeName(nameBox.getValue());
        if (clean.isEmpty()) return;
        if (ConfigProfileManager.saveProfile(clean)) {
            notifyOverlay(Component.translatable("message.cleartags.profile_saved", clean).withStyle(ChatFormatting.GREEN));
            nameBox.setValue("");
            rebuildWidgets();
        }
    }

    private void notifyOverlay(Component msg) {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.sendOverlayMessage(msg);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (nameBox != null && nameBox.isFocused()
            && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            saveFromInput();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cardPad = 8;
        int cardTop = listTop - 36;
        int cardBottom = listTop + ROWS_PER_PAGE * rowStep + 32;
        graphics.fill(panelLeft - cardPad, cardTop, panelLeft + panelWidth + cardPad, cardBottom, 0x99090D14);
        graphics.outline(panelLeft - cardPad, cardTop, panelWidth + cardPad * 2, cardBottom - cardTop, 0x993A4759);

        String active = ClearTagsConfig.get().activeProfileName;
        int start = page * ROWS_PER_PAGE;
        int end = Math.min(profiles.size(), start + ROWS_PER_PAGE);
        int nameMaxW = panelWidth - 146;

        for (int i = start; i < end; i++) {
            String name = profiles.get(i);
            boolean isActive = name.equalsIgnoreCase(active);
            int y = listTop + (i - start) * rowStep;

            graphics.fill(panelLeft, y, panelLeft + nameMaxW, y + 20, isActive ? 0x99162F3F : 0x88131B26);
            graphics.fill(panelLeft, y, panelLeft + 3, y + 20, isActive ? 0xFF55FFFF : 0x664A5A6E);
            graphics.outline(panelLeft, y, nameMaxW, 20, isActive ? 0xCC55FFFF : 0x66405064);

            String label = isActive ? (name + " [Active]") : name;
            String clipped = this.font.plainSubstrByWidth(label, Math.max(20, nameMaxW - 10));
            graphics.text(this.font, clipped, panelLeft + 7, y + 6, isActive ? 0xFF55FFFF : 0xFFE6F0FA, true);
        }

        if (profiles.isEmpty()) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.profiles_empty"),
                this.width / 2,
                listTop + 56,
                0xFF99AABB
            );
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, Math.max(8, cardTop - 14), 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
