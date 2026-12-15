package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.DyedItemColor;

import java.io.InputStream;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

public final class ItemColorResolver {
    public static final int DEFAULT_RGB = 0xFFFFFF;

    private static final Map<Item, Integer> COLOR_CACHE = new IdentityHashMap<>();
    private static ResourceManager lastResourceManager = null;

    private ItemColorResolver() {}

    /**
     * Resolves a 24-bit RGB color (0xRRGGBB) for the given ItemStack.
     * Returns DEFAULT_RGB when item-based coloring is disabled.
     */
    public static int resolveRgb(ItemStack stack) {
        if (!ClearTagsConfig.get().itemEspItemColor || stack == null || stack.isEmpty()) {
            return DEFAULT_RGB;
        }

        // Dynamic per-stack colors (dyed armor/leather, potions/tipped arrows)
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        if (dyed != null) {
            return ensureVisibleBrightness(dyed.rgb() & 0xFFFFFF);
        }

        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null) {
            return ensureVisibleBrightness(potion.getColor() & 0xFFFFFF);
        }

        Minecraft mc = Minecraft.getInstance();
        ResourceManager rm = mc != null ? mc.getResourceManager() : null;
        if (rm != null && rm != lastResourceManager) {
            COLOR_CACHE.clear();
            lastResourceManager = rm;
        }

        return COLOR_CACHE.computeIfAbsent(stack.getItem(), item -> computeBaseRgb(rm, item, stack));
    }

    private static int computeBaseRgb(ResourceManager rm, Item item, ItemStack sampleStack) {
        Identifier key = BuiltInRegistries.ITEM.getKey(item);
        if (rm != null && key != null) {
            String ns = key.getNamespace();
            String path = key.getPath();

            String[] candidates = {
                "textures/item/" + path + ".png",
                "textures/block/" + path + ".png",
                "textures/block/" + path + "_top.png",
                "textures/block/" + path + "_side.png",
                "textures/block/" + path + "_front.png"
            };

            for (String candidate : candidates) {
                Identifier texId = Identifier.tryBuild(ns, candidate);
                if (texId == null) continue;
                int sampled = sampleTextureRgb(rm, texId);
                if (sampled >= 0) {
                    return ensureVisibleBrightness(sampled);
                }
            }
        }

        if (item instanceof BlockItem blockItem) {
            int mapRgb = blockItem.getBlock().defaultMapColor().col & 0xFFFFFF;
            if (mapRgb != 0) {
                return ensureVisibleBrightness(mapRgb);
            }
        }

        return switch (sampleStack.getRarity()) {
            case UNCOMMON -> 0xFFFF55;
            case RARE -> 0x55FFFF;
            case EPIC -> 0xFF55FF;
            default -> DEFAULT_RGB;
        };
    }

    private static int sampleTextureRgb(ResourceManager rm, Identifier texId) {
        Optional<Resource> resOpt = rm.getResource(texId);
        if (resOpt.isEmpty()) return -1;

        try (InputStream stream = resOpt.get().open(); NativeImage img = NativeImage.read(stream)) {
            int w = img.getWidth();
            // For animated textures (vertical strips), sample only the first square frame
            int h = Math.min(img.getHeight(), w);

            double sumR = 0.0, sumG = 0.0, sumB = 0.0, totalWeight = 0.0;
            double fallbackR = 0.0, fallbackG = 0.0, fallbackB = 0.0;
            int fallbackCount = 0;

            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = img.getPixel(x, y);
                    int alpha = (argb >>> 24) & 0xFF;
                    if (alpha < 128) continue;

                    int r = (argb >>> 16) & 0xFF;
                    int g = (argb >>> 8) & 0xFF;
                    int b = argb & 0xFF;

                    fallbackR += r;
                    fallbackG += g;
                    fallbackB += b;
                    fallbackCount++;

                    int max = Math.max(r, Math.max(g, b));
                    int min = Math.min(r, Math.min(g, b));
                    float brightness = max / 255.0f;

                    // Ignore dark pixel-art borders so the item's true vibrant color stands out
                    if (brightness < 0.16f) continue;

                    float saturation = max > 0 ? (float) (max - min) / max : 0.0f;
                    double weight = 0.25 + saturation * 2.5 + brightness * 0.35;

                    sumR += r * weight;
                    sumG += g * weight;
                    sumB += b * weight;
                    totalWeight += weight;
                }
            }

            if (totalWeight > 0.0) {
                int r = clampByte((int) Math.round(sumR / totalWeight));
                int g = clampByte((int) Math.round(sumG / totalWeight));
                int b = clampByte((int) Math.round(sumB / totalWeight));
                return (r << 16) | (g << 8) | b;
            }
            if (fallbackCount > 0) {
                int r = clampByte((int) Math.round(fallbackR / fallbackCount));
                int g = clampByte((int) Math.round(fallbackG / fallbackCount));
                int b = clampByte((int) Math.round(fallbackB / fallbackCount));
                return (r << 16) | (g << 8) | b;
            }
        } catch (Exception ignored) {
            return -1;
        }
        return -1;
    }

    /**
     * Normalizes item colors to high, vivid brightness (max channel >= 235) so outlines
     * and hitboxes look bright and crisp instead of muddy or dark.
     */
    private static int ensureVisibleBrightness(int rgb) {
        int r = (rgb >>> 16) & 0xFF;
        int g = (rgb >>> 8) & 0xFF;
        int b = rgb & 0xFF;

        int max = Math.max(r, Math.max(g, b));
        if (max == 0) {
            return 0xD8D8E6;
        }

        // Lift brightness so brightest channel is vivid (~240/255)
        float targetMax = 240.0f;
        if (max < targetMax) {
            float boost = targetMax / max;
            r = clampByte(Math.round(r * boost));
            g = clampByte(Math.round(g * boost));
            b = clampByte(Math.round(b * boost));
        }

        // Mildly lift minimum floor so dark pure hues remain luminous and avoid dark edges
        int minFloor = 45;
        r = Math.max(r, minFloor);
        g = Math.max(g, minFloor);
        b = Math.max(b, minFloor);

        return (r << 16) | (g << 8) | b;
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
