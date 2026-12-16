package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.render.ParticleBlockEspRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Visual picker opened when clicking "Add" with an empty input in ParticleBlacklistScreen.
 * Supports live search across ALL registered Minecraft particle types (plus nearby auto-detected particles)
 * and blocks, using vanilla localized block names and vanilla particle IDs directly.
 */
public class ParticlePickerScreen extends Screen {
    private static final int ROWS_PER_PAGE = 5;
    private static final int ROW_H = 24;
    private static final int ROW_STEP = 26;
    private static final int TAB_H = 20;
    private static final int SEARCH_H = 18;
    private static final int TOGGLE_BTN_W = 54;

    private static final List<PickerEntry> BLOCK_CATALOG = List.of(
        PickerEntry.block("*torch", Items.TORCH, 0xFF8822, "flame / smoke"),
        PickerEntry.block("*campfire", Items.CAMPFIRE, 0xFF7722, "smoke"),
        PickerEntry.block("*candle*", Items.CANDLE, 0xFFBB44, "small_flame / smoke"),
        PickerEntry.block("beehive", Items.BEEHIVE, 0xFFCC22, "dripping_honey"),
        PickerEntry.block("bee_nest", Items.BEE_NEST, 0xFFCC22, "dripping_honey"),
        PickerEntry.block("mycelium", Items.MYCELIUM, 0xC8D0D8, "mycelium"),
        PickerEntry.block("spore_blossom", Items.SPORE_BLOSSOM, 0x4CFF4C, "spore_blossom"),
        PickerEntry.block("redstone_wire", Items.REDSTONE, 0xFF3333, "dust"),
        PickerEntry.block("repeater", Items.REPEATER, 0xFF3333, "dust"),
        PickerEntry.block("comparator", Items.COMPARATOR, 0xFF3333, "dust"),
        PickerEntry.block("redstone_ore", Items.REDSTONE_ORE, 0xFF3333, "dust"),
        PickerEntry.block("deepslate_redstone_ore", Items.DEEPSLATE_REDSTONE_ORE, 0xFF3333, "dust"),
        PickerEntry.block("end_rod", Items.END_ROD, 0xFFFFFF, "end_rod"),
        PickerEntry.block("enchanting_table", Items.ENCHANTING_TABLE, 0xB055FF, "enchant"),
        PickerEntry.block("ender_chest", Items.ENDER_CHEST, 0xB055FF, "portal"),
        PickerEntry.block("nether_portal", Items.OBSIDIAN, 0xB055FF, "portal"),
        PickerEntry.block("crying_obsidian", Items.CRYING_OBSIDIAN, 0x9933FF, "dripping_obsidian_tear"),
        PickerEntry.block("respawn_anchor", Items.RESPAWN_ANCHOR, 0x9933FF, "reverse_portal"),
        PickerEntry.block("furnace", Items.FURNACE, 0xFF8822, "flame / smoke"),
        PickerEntry.block("blast_furnace", Items.BLAST_FURNACE, 0xFF8822, "smoke"),
        PickerEntry.block("smoker", Items.SMOKER, 0xC8D0D8, "smoke"),
        PickerEntry.block("brewing_stand", Items.BREWING_STAND, 0xC8D0D8, "smoke"),
        PickerEntry.block("farmland", Items.FARMLAND, 0x4CFF4C, "happy_villager / dust"),
        PickerEntry.block("pointed_dripstone", Items.POINTED_DRIPSTONE, 0x3399FF, "dripping_dripstone_*"),
        PickerEntry.block("trial_spawner", Items.TRIAL_SPAWNER, 0xFF7722, "flame / trial_spawner"),
        PickerEntry.block("vault", Items.VAULT, 0xFF8822, "flame / smoke")
    );

    private static final List<PickerEntry> PARTICLE_CATALOG = List.of(
        PickerEntry.particle("happy_villager", Items.EMERALD, 0x4CFF4C),
        PickerEntry.particle("composter", Items.COMPOSTER, 0x4CFF4C),
        PickerEntry.particle("dust", Items.REDSTONE, 0xFF4444),
        PickerEntry.particle("dust_color_transition", Items.REDSTONE, 0xFF6688),
        PickerEntry.particle("end_rod", Items.END_ROD, 0xFFFFFF),
        PickerEntry.particle("white_ash", Items.BONE_MEAL, 0xFFFFFF),
        PickerEntry.particle("ash", Items.GUNPOWDER, 0xC8D0D8),
        PickerEntry.particle("crit", Items.IRON_SWORD, 0xFFEE66),
        PickerEntry.particle("enchanted_hit", Items.DIAMOND_SWORD, 0x55EEFF),
        PickerEntry.particle("entity_effect", Items.POTION, 0xAA66FF),
        PickerEntry.particle("effect", Items.SPLASH_POTION, 0x88DDFF),
        PickerEntry.particle("instant_effect", Items.LINGERING_POTION, 0x88DDFF),
        PickerEntry.particle("totem_of_undying", Items.TOTEM_OF_UNDYING, 0xAAFF44),
        PickerEntry.particle("dripping_water", Items.WATER_BUCKET, 0x3399FF),
        PickerEntry.particle("falling_water", Items.WATER_BUCKET, 0x3388FF),
        PickerEntry.particle("underwater", Items.PRISMARINE_CRYSTALS, 0x3388FF),
        PickerEntry.particle("dolphin", Items.HEART_OF_THE_SEA, 0x3377FF),
        PickerEntry.particle("nautilus", Items.NAUTILUS_SHELL, 0x55CCFF),
        PickerEntry.particle("falling_dust", Items.SAND, 0xE8D898),
        PickerEntry.particle("dripping_lava", Items.LAVA_BUCKET, 0xFF5511),
        PickerEntry.particle("flame", Items.BLAZE_POWDER, 0xFF8822),
        PickerEntry.particle("small_flame", Items.CANDLE, 0xFF9933),
        PickerEntry.particle("soul_fire_flame", Items.SOUL_TORCH, 0x22EEFF),
        PickerEntry.particle("copper_fire_flame", Items.COPPER_INGOT, 0x44FF99),
        PickerEntry.particle("soul", Items.SOUL_SAND, 0x22EEFF),
        PickerEntry.particle("sculk_soul", Items.SCULK_CATALYST, 0x22EEFF),
        PickerEntry.particle("smoke", Items.COAL, 0xB8C0C8),
        PickerEntry.particle("large_smoke", Items.CHARCOAL, 0xA0A8B0),
        PickerEntry.particle("white_smoke", Items.SUGAR, 0xFFFFFF),
        PickerEntry.particle("enchant", Items.ENCHANTED_BOOK, 0xB055FF),
        PickerEntry.particle("portal", Items.ENDER_PEARL, 0xB055FF),
        PickerEntry.particle("reverse_portal", Items.RESPAWN_ANCHOR, 0x9944FF),
        PickerEntry.particle("witch", Items.FERMENTED_SPIDER_EYE, 0xB055FF),
        PickerEntry.particle("dragon_breath", Items.DRAGON_BREATH, 0xCC55FF),
        PickerEntry.particle("wax_on", Items.HONEYCOMB, 0xFFAA33),
        PickerEntry.particle("wax_off", Items.IRON_AXE, 0xFFFFFF),
        PickerEntry.particle("scrape", Items.DIAMOND_AXE, 0x55FFEE),
        PickerEntry.particle("electric_spark", Items.LIGHTNING_ROD.asList().getFirst(), 0x55FFEE),
        PickerEntry.particle("glow", Items.GLOW_INK_SAC, 0x55FFEE),
        PickerEntry.particle("dripping_honey", Items.HONEY_BOTTLE, 0xFFCC22),
        PickerEntry.particle("dripping_obsidian_tear", Items.CRYING_OBSIDIAN, 0x9933FF),
        PickerEntry.particle("mycelium", Items.MYCELIUM, 0xC8D0D8),
        PickerEntry.particle("spore_blossom_air", Items.SPORE_BLOSSOM, 0x4CFF4C),
        PickerEntry.particle("snowflake", Items.SNOWBALL, 0xE8F8FF),
        PickerEntry.particle("firefly", Items.GLOWSTONE_DUST, 0xFFEE66),
        PickerEntry.particle("note", Items.NOTE_BLOCK, 0xFF55AA)
    );

    @Nullable
    private final Screen parent;
    private int tab; // 0 = All Particles (Nearby pinned), 1 = Particle Blocks (+ all blocks on search)
    private int page;
    private String searchQuery = "";

    private List<PickerEntry> allParticleEntries = List.of();
    private List<PickerEntry> filteredEntries = List.of();

    private EditBox searchBox;
    private final Button[] rowButtons = new Button[ROWS_PER_PAGE];
    private Button prevBtn;
    private Button nextBtn;

    private int panelLeft;
    private int panelW;
    private int tabBarY;
    private int searchY;
    private int listTop;

    public ParticlePickerScreen(@Nullable Screen parent) {
        this(parent, 0, 0, "");
    }

    private ParticlePickerScreen(@Nullable Screen parent, int tab, int page, String searchQuery) {
        super(Component.translatable("screen.cleartags.particle_picker.title"));
        this.parent = parent;
        this.tab = (tab == 1) ? 1 : 0;
        this.page = Math.max(0, page);
        this.searchQuery = searchQuery != null ? searchQuery : "";
    }

    @Override
    protected void init() {
        this.allParticleEntries = buildAllParticleEntries();

        this.panelW = 324;
        this.panelLeft = (this.width - this.panelW) / 2;
        int totalH = TAB_H + 5 + SEARCH_H + 5 + ROWS_PER_PAGE * ROW_STEP + 26;
        this.tabBarY = Math.max(24, (this.height - totalH) / 2);
        this.searchY = this.tabBarY + TAB_H + 5;
        this.listTop = this.searchY + SEARCH_H + 5;

        // Live Search EditBox (filters immediately without recreating screen or losing focus)
        this.searchBox = new EditBox(
            this.font, panelLeft, searchY, panelW, SEARCH_H,
            Component.translatable("field.cleartags.picker_search")
        );
        this.searchBox.setMaxLength(64);
        this.searchBox.setHint(Component.translatable("hint.cleartags.picker_search"));
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(this::onSearchChanged);
        this.addRenderableWidget(this.searchBox);
        this.setInitialFocus(this.searchBox);

        // 5 reusable row toggle buttons
        for (int i = 0; i < ROWS_PER_PAGE; i++) {
            final int slot = i;
            int rowY = this.listTop + i * ROW_STEP;
            this.rowButtons[i] = this.addRenderableWidget(
                Button.builder(Component.empty(), btn -> toggleRow(slot))
                    .bounds(panelLeft + panelW - TOGGLE_BTN_W, rowY + 2, TOGGLE_BTN_W, 20)
                    .build()
            );
        }

        int footerY = this.listTop + ROWS_PER_PAGE * ROW_STEP + 6;
        int navW = 80;
        int doneW = 112;

        this.prevBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> setPage(this.page - 1))
                .bounds(panelLeft, footerY, navW, 20)
                .build()
        );

        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, btn -> this.onClose())
                .bounds((this.width - doneW) / 2, footerY, doneW, 20)
                .build()
        );

        this.nextBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.next_page"), btn -> setPage(this.page + 1))
                .bounds(panelLeft + panelW - navW, footerY, navW, 20)
                .build()
        );

        rebuildFilteredList(false);
    }

    private void onSearchChanged(String newText) {
        this.searchQuery = newText != null ? newText : "";
        rebuildFilteredList(true);
    }

    private void setPage(int newPage) {
        int totalPages = getTotalPages();
        this.page = Math.max(0, Math.min(totalPages - 1, newPage));
        syncRowWidgets();
    }

    private int getTotalPages() {
        return Math.max(1, (filteredEntries.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
    }

    private void toggleRow(int rowSlot) {
        int idx = this.page * ROWS_PER_PAGE + rowSlot;
        if (idx < 0 || idx >= filteredEntries.size()) return;
        PickerEntry entry = filteredEntries.get(idx);
        ClearTagsConfig.get().toggleParticleBlacklistEntry(entry.pattern());
        syncRowWidgets();
    }

    private void rebuildFilteredList(boolean resetPage) {
        String q = this.searchQuery.trim().toLowerCase(Locale.ROOT);
        List<PickerEntry> out = new ArrayList<>();

        if (this.tab == 0) {
            for (PickerEntry entry : allParticleEntries) {
                if (q.isEmpty() || matchesQuery(entry, q)) {
                    out.add(entry);
                }
            }
        } else {
            Set<String> seenPatterns = new LinkedHashSet<>();
            for (PickerEntry entry : BLOCK_CATALOG) {
                if (q.isEmpty() || matchesQuery(entry, q)) {
                    out.add(entry);
                    seenPatterns.add(entry.pattern());
                }
            }
            // When searching in the Blocks tab, also search EVERY registered vanilla block!
            if (!q.isEmpty()) {
                List<PickerEntry> extraBlocks = new ArrayList<>();
                for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
                    String path = id.getPath();
                    if (seenPatterns.contains(path)) continue;
                    Block block = BuiltInRegistries.BLOCK.getValue(id);
                    if (block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR) continue;
                    Item item = block.asItem();
                    Item icon = (item != Items.AIR) ? item : Items.BARRIER;
                    String localized = new ItemStack(icon).getHoverName().getString().toLowerCase(Locale.ROOT);
                    if (path.contains(q) || id.toString().toLowerCase(Locale.ROOT).contains(q) || localized.contains(q)) {
                        int mapCol = block.defaultMapColor().col;
                        int swatch = mapCol != 0 ? (mapCol & 0xFFFFFF) : 0xCCCCCC;
                        extraBlocks.add(PickerEntry.block(path, icon, swatch, id.toString()));
                        if (extraBlocks.size() >= 100) break;
                    }
                }
                extraBlocks.sort(Comparator.comparing(PickerEntry::pattern));
                out.addAll(extraBlocks);
            }
        }

        this.filteredEntries = out;
        if (resetPage) {
            this.page = 0;
        } else {
            this.page = Math.max(0, Math.min(getTotalPages() - 1, this.page));
        }
        syncRowWidgets();
    }

    private boolean matchesQuery(PickerEntry entry, String q) {
        if (entry.pattern().toLowerCase(Locale.ROOT).contains(q)) return true;
        if (entry.rawTitle().toLowerCase(Locale.ROOT).contains(q)) return true;
        if (entry.subtitle().toLowerCase(Locale.ROOT).contains(q)) return true;
        if (entry.useVanillaItemName()) {
            String localized = new ItemStack(entry.icon()).getHoverName().getString().toLowerCase(Locale.ROOT);
            if (localized.contains(q)) return true;
        }
        return false;
    }

    private void syncRowWidgets() {
        int totalPages = getTotalPages();
        int startIdx = this.page * ROWS_PER_PAGE;
        ClearTagsConfig cfg = ClearTagsConfig.get();

        for (int i = 0; i < ROWS_PER_PAGE; i++) {
            Button btn = rowButtons[i];
            if (btn == null) continue;
            int idx = startIdx + i;
            if (idx < filteredEntries.size()) {
                PickerEntry entry = filteredEntries.get(idx);
                boolean blacklisted = cfg.hasParticleBlacklistEntry(entry.pattern());
                btn.visible = true;
                btn.active = true;
                btn.setMessage(blacklisted
                    ? Component.translatable("button.cleartags.picker_added")
                    : Component.translatable("button.cleartags.add"));
            } else {
                btn.visible = false;
                btn.active = false;
            }
        }

        if (prevBtn != null) prevBtn.active = this.page > 0;
        if (nextBtn != null) nextBtn.active = this.page < totalPages - 1;
    }

    private List<PickerEntry> buildAllParticleEntries() {
        List<PickerEntry> out = new ArrayList<>();
        Set<String> seenPatterns = new LinkedHashSet<>();

        // 1. Recently detected nearby particles pinned at the very top
        for (ParticleBlockEspRenderer.RecentParticle recent : ParticleBlockEspRenderer.getRecentParticles()) {
            String pattern = "particle:" + recent.particlePath();
            if (!seenPatterns.add(pattern)) continue;
            PickerEntry known = findKnownParticle(pattern);
            Item icon = known != null ? known.icon() : resolveBlockItem(recent.blockPath());
            String srcTag = recent.fromServer() ? "[Server]" : "[Client]";
            String sub = srcTag + " " + pattern
                + (recent.blockPath() != null && !recent.blockPath().isEmpty() ? " @ " + recent.blockPath() : "");
            out.add(new PickerEntry(pattern, icon, recent.rgb(), "minecraft:" + recent.particlePath(), sub, false, true));
        }

        // 2. Curated common particle catalog (custom icons & swatch colors)
        for (PickerEntry entry : PARTICLE_CATALOG) {
            if (seenPatterns.add(entry.pattern())) {
                out.add(entry);
            }
        }

        // 3. Every remaining particle type registered in Minecraft (alphabetical) so search finds ALL particles!
        List<Identifier> remaining = new ArrayList<>();
        for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet()) {
            String pattern = "particle:" + id.getPath();
            if (!seenPatterns.contains(pattern)) {
                remaining.add(id);
            }
        }
        remaining.sort(Comparator.comparing(Identifier::getPath));
        for (Identifier id : remaining) {
            String path = id.getPath();
            String pattern = "particle:" + path;
            if (seenPatterns.add(pattern)) {
                out.add(PickerEntry.particle(path, guessIconForParticle(path), guessColorForParticle(path)));
            }
        }

        return out;
    }

    private static Item guessIconForParticle(String path) {
        if (path.contains("water") || path.contains("bubble") || path.contains("rain") || path.contains("splash") || path.contains("fishing")) {
            return Items.WATER_BUCKET;
        }
        if (path.contains("lava") || path.contains("flame") || path.contains("fire")) {
            return Items.LAVA_BUCKET;
        }
        if (path.contains("honey") || path.contains("nectar")) return Items.HONEY_BOTTLE;
        if (path.contains("smoke") || path.contains("ash") || path.contains("poof") || path.contains("cloud")) return Items.COAL;
        if (path.contains("sculk") || path.contains("shriek") || path.contains("sonic") || path.contains("vibration")) return Items.SCULK_SENSOR;
        if (path.contains("soul")) return Items.SOUL_TORCH;
        if (path.contains("leaves") || path.contains("spore")) return Items.OAK_LEAVES;
        if (path.contains("gust") || path.contains("wind")) return Items.WIND_CHARGE;
        if (path.contains("trial") || path.contains("ominous") || path.contains("vault") || path.contains("raid")) return Items.TRIAL_KEY;
        if (path.contains("explosion")) return Items.TNT;
        if (path.contains("heart")) return Items.POPPY;
        if (path.contains("block") || path.contains("dust")) return Items.REDSTONE;
        if (path.contains("item") || path.contains("egg") || path.contains("slime") || path.contains("snow")) return Items.SNOWBALL;
        if (path.contains("squid") || path.contains("ink")) return Items.INK_SAC;
        if (path.contains("obsidian") || path.contains("portal")) return Items.CRYING_OBSIDIAN;
        return Items.GLOWSTONE_DUST;
    }

    private static int guessColorForParticle(String path) {
        if (path.contains("water") || path.contains("bubble") || path.contains("rain") || path.contains("splash") || path.contains("fishing")) {
            return 0x44AAFF;
        }
        if (path.contains("lava") || path.contains("flame")) return 0xFF6622;
        if (path.contains("honey") || path.contains("nectar")) return 0xFFCC33;
        if (path.contains("soul") || path.contains("sculk") || path.contains("ominous") || path.contains("sonic")) return 0x22EEFF;
        if (path.contains("crimson") || path.contains("red") || path.contains("heart") || path.contains("damage")) return 0xFF5566;
        if (path.contains("warped") || path.contains("copper")) return 0x33DDAA;
        if (path.contains("cherry")) return 0xFFAACC;
        if (path.contains("orange")) return 0xFF9933;
        if (path.contains("yellow") || path.contains("sulfur")) return 0xFFEE55;
        if (path.contains("obsidian") || path.contains("portal") || path.contains("witch")) return 0xAA55FF;
        if (path.contains("slime") || path.contains("spore") || path.contains("leaves")) return 0x66DD55;
        return 0xD0D8E0;
    }

    @Nullable
    private static PickerEntry findKnownParticle(String pattern) {
        for (PickerEntry e : PARTICLE_CATALOG) {
            if (e.pattern().equals(pattern)) return e;
        }
        return null;
    }

    private static Item resolveBlockItem(@Nullable String blockPath) {
        if (blockPath != null && !blockPath.isEmpty()) {
            Identifier id = Identifier.tryParse("minecraft:" + blockPath);
            if (id != null) {
                Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
                if (item != Items.AIR) return item;
            }
        }
        return Items.GLOWSTONE_DUST;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();
            if (my >= tabBarY && my <= tabBarY + TAB_H && mx >= panelLeft && mx <= panelLeft + panelW) {
                int clickedTab = (mx < panelLeft + panelW / 2.0) ? 0 : 1;
                if (clickedTab != this.tab && this.minecraft != null) {
                    this.minecraft.getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f)
                    );
                    this.tab = clickedTab;
                    rebuildFilteredList(true);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int totalPages = getTotalPages();
        if (scrollY < 0 && this.page < totalPages - 1) {
            setPage(this.page + 1);
            return true;
        }
        if (scrollY > 0 && this.page > 0) {
            setPage(this.page - 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int totalPages = getTotalPages();

        // Backdrop container
        int pad = 6;
        int cardL = panelLeft - pad;
        int cardR = panelLeft + panelW + pad;
        int cardT = tabBarY;
        int cardB = listTop + ROWS_PER_PAGE * ROW_STEP + 2;
        graphics.fill(cardL, cardT, cardR, cardB, 0x88090C12);
        graphics.outline(cardL, cardT, cardR - cardL, cardB - cardT, 0x883A4759);

        // Tab strip (Particles | Blocks)
        graphics.fill(cardL + 1, tabBarY + 1, cardR - 1, tabBarY + TAB_H, 0xCC0D121B);
        graphics.fill(cardL + 1, tabBarY + TAB_H, cardR - 1, tabBarY + TAB_H + 1, 0xCC4B5D73);

        int halfW = panelW / 2;
        String[] tabKeys = {
            "tab.cleartags.picker_particles",
            "tab.cleartags.picker_blocks"
        };
        for (int i = 0; i < 2; i++) {
            int tx = panelLeft + i * halfW;
            int tw = (i == 1) ? (panelLeft + panelW - tx) : halfW;
            boolean active = (i == this.tab);
            boolean hovered = !active
                && mouseX >= tx && mouseX < tx + tw
                && mouseY >= tabBarY && mouseY < tabBarY + TAB_H;

            if (active) {
                graphics.fill(tx, tabBarY + 1, tx + tw, tabBarY + TAB_H, 0xDD173044);
                graphics.fill(tx, tabBarY + TAB_H - 1, tx + tw, tabBarY + TAB_H + 1, 0xFF55FFFF);
            } else if (hovered) {
                graphics.fill(tx, tabBarY + 1, tx + tw, tabBarY + TAB_H, 0x88202D3E);
            }
            if (i == 1) {
                graphics.fill(tx, tabBarY + 4, tx + 1, tabBarY + TAB_H - 3, 0x664A5A6E);
            }
            int color = active ? 0xFF55FFFF : (hovered ? 0xFFE6F2FF : 0xFF9AA8B8);
            graphics.centeredText(
                this.font,
                Component.translatable(tabKeys[i]),
                tx + tw / 2,
                tabBarY + (TAB_H - this.font.lineHeight) / 2 + 1,
                color
            );
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        // Title
        Component header = Component.translatable(
            "screen.cleartags.particle_picker.header",
            this.page + 1,
            totalPages
        );
        graphics.centeredText(this.font, header, this.width / 2, Math.max(8, tabBarY - 13), 0xFFFFFFFF);

        // Empty search result hint
        if (filteredEntries.isEmpty()) {
            int listH = ROWS_PER_PAGE * ROW_STEP - 2;
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.picker_no_results"),
                this.width / 2,
                listTop + listH / 2 - 4,
                0xFF9AA8B8
            );
            return;
        }

        // Rows
        int startIdx = this.page * ROWS_PER_PAGE;
        int endIdx = Math.min(filteredEntries.size(), startIdx + ROWS_PER_PAGE);
        int cardRowW = panelW - TOGGLE_BTN_W - 6;
        ClearTagsConfig cfg = ClearTagsConfig.get();

        for (int i = startIdx; i < endIdx; i++) {
            PickerEntry entry = filteredEntries.get(i);
            int rowY = this.listTop + (i - startIdx) * ROW_STEP;
            boolean blacklisted = cfg.hasParticleBlacklistEntry(entry.pattern());

            int bg = blacklisted ? 0xAA192B22 : 0x99121620;
            int border = blacklisted ? 0xAA44DD88 : 0x775A6A7E;
            graphics.fill(panelLeft, rowY, panelLeft + cardRowW, rowY + ROW_H, bg);
            graphics.outline(panelLeft, rowY, cardRowW, ROW_H, border);

            // Color swatch bar on left edge
            int swatchColor = 0xFF000000 | (entry.swatchRgb() & 0xFFFFFF);
            graphics.fill(panelLeft + 2, rowY + 3, panelLeft + 5, rowY + ROW_H - 3, swatchColor);

            // 16x16 representative item icon
            ItemStack iconStack = new ItemStack(entry.icon());
            graphics.item(iconStack, panelLeft + 9, rowY + 4);

            // Primary title
            int textX = panelLeft + 30;
            Component titleComp = entry.useVanillaItemName()
                ? iconStack.getHoverName()
                : Component.literal(entry.rawTitle());
            if (entry.nearby()) {
                titleComp = Component.translatable("tag.cleartags.nearby")
                    .withStyle(s -> s.withColor(0x55FFFF))
                    .append(Component.literal(" "))
                    .append(titleComp);
            }
            graphics.text(this.font, titleComp, textX, rowY + 3, 0xFFFFFFFF, true);

            // Secondary ID / particle info line
            String subLine = entry.subtitle();
            int maxSubW = cardRowW - 36;
            if (this.font.width(subLine) > maxSubW) {
                subLine = this.font.plainSubstrByWidth(subLine, Math.max(0, maxSubW - 10)) + "...";
            }
            graphics.text(this.font, subLine, textX, rowY + 14, 0xFF9EB0C4, false);
        }
    }

    @Override
    public void onClose() {
        ClearTagsConfig.save();
        if (this.minecraft != null) {
            if (this.parent instanceof ParticleBlacklistScreen bl) {
                this.minecraft.gui.setScreen(bl.createRefreshed());
            } else {
                this.minecraft.gui.setScreen(this.parent);
            }
        }
    }

    private record PickerEntry(
        String pattern,
        Item icon,
        int swatchRgb,
        String rawTitle,
        String subtitle,
        boolean useVanillaItemName,
        boolean nearby
    ) {
        static PickerEntry block(String pattern, Item icon, int swatchRgb, String particleHint) {
            return new PickerEntry(pattern, icon, swatchRgb, pattern, pattern + "  (" + particleHint + ")", true, false);
        }

        static PickerEntry particle(String particleId, Item icon, int swatchRgb) {
            String pattern = "particle:" + particleId;
            return new PickerEntry(pattern, icon, swatchRgb, "minecraft:" + particleId, pattern, false, false);
        }
    }
}
