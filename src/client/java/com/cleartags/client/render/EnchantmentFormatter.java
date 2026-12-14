package com.cleartags.client.render;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class EnchantmentFormatter {
    public record EnchantEntry(String label, int colorArgb) {}

    private static final int NORMAL_COLOR = 0xFF55FFFF;
    private static final int CURSE_COLOR = 0xFFFF5555;

    private static final Map<String, String> SHORT_NAMES = Map.ofEntries(
        // Armor
        Map.entry("protection", "P"),
        Map.entry("fire_protection", "FP"),
        Map.entry("feather_falling", "FF"),
        Map.entry("blast_protection", "BP"),
        Map.entry("projectile_protection", "PP"),
        Map.entry("respiration", "Res"),
        Map.entry("aqua_affinity", "AA"),
        Map.entry("thorns", "Th"),
        Map.entry("depth_strider", "DS"),
        Map.entry("frost_walker", "FW"),
        Map.entry("soul_speed", "SS"),
        Map.entry("swift_sneak", "SwS"),
        // Melee & Mace & Spear
        Map.entry("sharpness", "S"),
        Map.entry("smite", "Sm"),
        Map.entry("bane_of_arthropods", "BoA"),
        Map.entry("knockback", "KB"),
        Map.entry("fire_aspect", "FA"),
        Map.entry("looting", "L"),
        Map.entry("sweeping_edge", "SE"),
        Map.entry("density", "Den"),
        Map.entry("breach", "Br"),
        Map.entry("wind_burst", "WB"),
        Map.entry("lunge", "Lng"),
        // Tools
        Map.entry("efficiency", "Eff"),
        Map.entry("silk_touch", "ST"),
        Map.entry("fortune", "F"),
        // Ranged & Trident
        Map.entry("power", "Pow"),
        Map.entry("punch", "Pun"),
        Map.entry("flame", "Fl"),
        Map.entry("infinity", "Inf"),
        Map.entry("multishot", "MS"),
        Map.entry("quick_charge", "QC"),
        Map.entry("piercing", "Prc"),
        Map.entry("impaling", "Imp"),
        Map.entry("riptide", "Rip"),
        Map.entry("loyalty", "Loy"),
        Map.entry("channeling", "Ch"),
        // Fishing
        Map.entry("luck_of_the_sea", "LotS"),
        Map.entry("lure", "Lur"),
        // Universal & Curses
        Map.entry("unbreaking", "U"),
        Map.entry("mending", "M"),
        Map.entry("binding_curse", "Bind"),
        Map.entry("vanishing_curse", "Van")
    );

    private EnchantmentFormatter() {}

    public static List<EnchantEntry> getEnchantmentTags(ItemStack stack) {
        if (stack.isEmpty()) {
            return List.of();
        }

        ItemEnchantments enchants = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (enchants.isEmpty()) {
            enchants = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        }
        if (enchants.isEmpty()) {
            return List.of();
        }

        List<Object2IntMap.Entry<Holder<Enchantment>>> sorted = new ArrayList<>(enchants.entrySet());
        sorted.sort(Comparator.comparing(e -> extractPath(e.getKey())));

        List<EnchantEntry> result = new ArrayList<>(sorted.size());
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : sorted) {
            String path = extractPath(entry.getKey());
            int level = entry.getIntValue();
            boolean isCurse = path.endsWith("_curse");

            String shortName = SHORT_NAMES.getOrDefault(path, fallbackAbbreviation(path));
            String label = isSingleLevelOnly(path) && level == 1
                ? shortName
                : shortName + level;

            result.add(new EnchantEntry(label, isCurse ? CURSE_COLOR : NORMAL_COLOR));
        }
        return result;
    }

    private static String extractPath(Holder<Enchantment> holder) {
        return holder.unwrapKey()
            .map(ResourceKey::identifier)
            .map(id -> id.getPath())
            .orElseGet(() -> {
                String reg = holder.getRegisteredName();
                int idx = reg.indexOf(':');
                return idx >= 0 ? reg.substring(idx + 1) : reg;
            });
    }

    private static boolean isSingleLevelOnly(String path) {
        return path.equals("mending")
            || path.equals("silk_touch")
            || path.equals("infinity")
            || path.equals("flame")
            || path.equals("aqua_affinity")
            || path.equals("multishot")
            || path.equals("channeling")
            || path.equals("binding_curse")
            || path.equals("vanishing_curse");
    }

    private static String fallbackAbbreviation(String path) {
        if (path.isEmpty()) return "?";
        String[] parts = path.split("_");
        if (parts.length > 1) {
            StringBuilder sb = new StringBuilder();
            for (String p : parts) {
                if (!p.isEmpty()) {
                    sb.append(Character.toUpperCase(p.charAt(0)));
                }
            }
            if (!sb.isEmpty()) return sb.toString();
        }
        int len = Math.min(3, path.length());
        return Character.toUpperCase(path.charAt(0)) + path.substring(1, len);
    }
}
