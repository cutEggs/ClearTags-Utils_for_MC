package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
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

public class FriendListScreen extends Screen {
    private static final int ITEMS_PER_PAGE = 5;
    private static final int FRIEND_TEXT_COLOR = 0xFF55CCFF;

    @Nullable
    private final Screen parent;
    private int page = 0;

    private EditBox inputBox;
    @Nullable
    private String pendingDeleteFriend = null;
    private int panelLeft;
    private int listTop;
    private int panelW;

    public FriendListScreen(@Nullable Screen parent) {
        this(parent, 0);
    }

    private FriendListScreen(@Nullable Screen parent, int page) {
        super(Component.translatable("screen.cleartags.friends.title"));
        this.parent = parent;
        this.page = Math.max(0, page);
    }

    @Override
    protected void init() {
        List<String> friends = ClearTagsConfig.get().friends;
        int totalPages = Math.max(1, (friends.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        if (this.page >= totalPages) {
            this.page = totalPages - 1;
        }

        this.panelW = 280;
        this.panelLeft = (this.width - this.panelW) / 2;
        int topY = Math.max(34, (this.height - 208) / 2);

        // Input box + Add button
        int addBtnW = 64;
        int inputW = this.panelW - addBtnW - 6;
        this.inputBox = new EditBox(this.font, panelLeft, topY, inputW, 20, Component.translatable("field.cleartags.friend_id"));
        this.inputBox.setMaxLength(32);
        this.inputBox.setHint(Component.translatable("hint.cleartags.friend_input"));
        this.addRenderableWidget(this.inputBox);

        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.add"), btn -> addFriendFromInput())
                .bounds(panelLeft + inputW + 6, topY, addBtnW, 20)
                .build()
        );

        // Friend rows (with Delete button on each row)
        this.listTop = topY + 28;
        int rowStep = 24;
        int startIndex = this.page * ITEMS_PER_PAGE;
        int endIndex = Math.min(friends.size(), startIndex + ITEMS_PER_PAGE);
        int delBtnW = 58;

        for (int i = startIndex; i < endIndex; i++) {
            String friendName = friends.get(i);
            int rowY = this.listTop + (i - startIndex) * rowStep;
            boolean confirming = friendName.equals(pendingDeleteFriend);

            this.addRenderableWidget(
                Button.builder(
                    confirming
                        ? Component.translatable("button.cleartags.sure").withStyle(ChatFormatting.RED)
                        : Component.translatable("button.cleartags.clear_slot"),
                    btn -> {
                        if (!friendName.equals(pendingDeleteFriend)) {
                            pendingDeleteFriend = friendName;
                            rebuildWidgets();
                        } else {
                            pendingDeleteFriend = null;
                            ClearTagsConfig.get().removeFriend(friendName);
                            reopenAtPage(this.page);
                        }
                    }
                ).bounds(panelLeft + panelW - delBtnW, rowY, delBtnW, 20).build()
            );
        }

        // Footer: Prev / Done / Next
        int footerY = this.listTop + ITEMS_PER_PAGE * rowStep + 8;
        int navW = 76;
        int doneW = 112;

        Button prevBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> reopenAtPage(this.page - 1))
                .bounds(panelLeft, footerY, navW, 20)
                .build()
        );
        prevBtn.active = this.page > 0;

        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, btn -> this.onClose())
                .bounds((this.width - doneW) / 2, footerY, doneW, 20)
                .build()
        );

        Button nextBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.next_page"), btn -> reopenAtPage(this.page + 1))
                .bounds(panelLeft + panelW - navW, footerY, navW, 20)
                .build()
        );
        nextBtn.active = this.page < totalPages - 1;
    }

    private void addFriendFromInput() {
        String id = this.inputBox.getValue().trim();
        if (id.isEmpty()) return;
        ClearTagsConfig.get().addFriend(id);
        reopenAtPage(this.page);
    }

    private void reopenAtPage(int targetPage) {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new FriendListScreen(this.parent, targetPage));
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.inputBox != null && this.inputBox.isFocused()) {
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                addFriendFromInput();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        List<String> friends = ClearTagsConfig.get().friends;
        int totalPages = Math.max(1, (friends.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);

        Component header = Component.translatable(
            "screen.cleartags.friends.header",
            friends.size(),
            this.page + 1,
            totalPages
        );
        graphics.centeredText(this.font, header, this.width / 2, 14, 0xFFFFFFFF);

        int rowStep = 24;
        int listH = ITEMS_PER_PAGE * rowStep - 4;
        int delBtnW = 58;

        if (friends.isEmpty()) {
            graphics.fill(panelLeft, listTop, panelLeft + panelW, listTop + listH, 0x66101014);
            graphics.outline(panelLeft, listTop, panelW, listH, 0x55888899);
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.friends_empty"),
                this.width / 2,
                listTop + listH / 2 - 4,
                0xFFAAAAAA
            );
            return;
        }

        int startIndex = this.page * ITEMS_PER_PAGE;
        int endIndex = Math.min(friends.size(), startIndex + ITEMS_PER_PAGE);
        int nameBoxW = panelW - delBtnW - 6;

        for (int i = startIndex; i < endIndex; i++) {
            String friendName = friends.get(i);
            int rowY = this.listTop + (i - startIndex) * rowStep;

            graphics.fill(panelLeft, rowY, panelLeft + nameBoxW, rowY + 20, 0x99121620);
            graphics.outline(panelLeft, rowY, nameBoxW, 20, 0x8855CCFF);
            graphics.text(this.font, friendName, panelLeft + 8, rowY + 6, FRIEND_TEXT_COLOR, true);
        }
    }

    @Override
    public void onClose() {
        ClearTagsConfig.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
