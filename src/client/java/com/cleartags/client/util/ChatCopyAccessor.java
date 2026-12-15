package com.cleartags.client.util;

import org.jetbrains.annotations.Nullable;

public interface ChatCopyAccessor {
    @Nullable
    String cleartags$getMessageAt(double mouseX, double mouseY, int guiHeight);
}
