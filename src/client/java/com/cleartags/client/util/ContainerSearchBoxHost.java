package com.cleartags.client.util;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Internal bridge implemented by AbstractContainerScreenMixin so subclasses like AbstractRecipeBookScreen
 * and CreativeModeInventoryScreen yield keyboard, character/IME, and mouse focus cleanly while ClearTags'
 * container search box or rules modal overlay is active.
 */
public interface ContainerSearchBoxHost {
    boolean cleartags$isRulesOverlayOpen();

    void cleartags$renderRulesOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY);

    boolean cleartags$handleRulesMouseClicked(MouseButtonEvent event);

    boolean cleartags$handleRulesKeyPressed(KeyEvent event);

    boolean cleartags$handleRulesMouseScrolled(double verticalAmount);

    boolean cleartags$isSearchBoxFocused();

    boolean cleartags$isMouseOverSearchUi(double mouseX, double mouseY);

    boolean cleartags$handleSearchKeyPressed(KeyEvent event);

    boolean cleartags$handleSearchCharTyped(CharacterEvent event);

    void cleartags$unfocusSearchBox();
}
