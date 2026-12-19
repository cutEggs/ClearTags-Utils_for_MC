package com.cleartags.client.util;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/**
 * Internal bridge implemented by AbstractContainerScreenMixin so subclasses like AbstractRecipeBookScreen
 * yield keyboard, character/IME, and mouse focus cleanly while ClearTags' container search box is active.
 */
public interface ContainerSearchBoxHost {
    boolean cleartags$isSearchBoxFocused();

    boolean cleartags$isMouseOverSearchUi(double mouseX, double mouseY);

    boolean cleartags$handleSearchKeyPressed(KeyEvent event);

    boolean cleartags$handleSearchCharTyped(CharacterEvent event);

    void cleartags$unfocusSearchBox();
}
