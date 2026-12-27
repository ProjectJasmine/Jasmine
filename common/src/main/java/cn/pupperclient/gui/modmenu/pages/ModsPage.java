/*
 * Copyright (C) 2024-2026 Jasmine Client contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.pupperclient.gui.modmenu.pages;

import java.awt.Color;
import java.util.List;
import java.util.Objects;

import cn.pupperclient.PupperClient;
import cn.pupperclient.animation.Animation;
import cn.pupperclient.animation.cubicbezier.impl.EaseEmphasizedDecelerate;
import cn.pupperclient.animation.other.DummyAnimation;
import cn.pupperclient.gui.api.PupperClientGui;
import cn.pupperclient.gui.api.page.Page;
import cn.pupperclient.gui.api.page.impl.RightLeftTransition;
import cn.pupperclient.management.color.api.ColorPalette;
import cn.pupperclient.management.mod.Mod;
import cn.pupperclient.management.mod.impl.settings.HUDModSettings;
import cn.pupperclient.skia.Skia;
import cn.pupperclient.skia.font.Fonts;
import cn.pupperclient.skia.font.Icon;
import cn.pupperclient.ui.theme.MaterialTheme;
import cn.pupperclient.utils.language.I18n;
import cn.pupperclient.utils.language.Language;
import cn.pupperclient.utils.misc.SearchUtils;
import cn.pupperclient.utils.mouse.MouseUtils;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.platform.InputConstants;

public class ModsPage extends Page {

    private static final int COLUMNS = 4;
    private static final float PADDING = 32;
    private static final float GAP = 12;
    private static final float CARD_HEIGHT = 106;
    private static final float TAB_Y = 88;
    private static final float GRID_Y = 133;
    private static final float GRID_BOTTOM = 24;
    private static final float ACTION_SIZE = 36;
    private static final Category[] CATEGORIES = Category.values();

    private List<Item> items = List.of();
    private List<Item> filteredItems = List.of();
    private Category selectedCategory = Category.ALL;
    private Category pressedCategory, filteredCategory;
    private String filteredQuery;
    private Hit pressed;

    public enum Category {
        ALL("text.all", "全部"), HUD("text.hud", "HUD"), RENDER("text.render", "渲染"),
        PLAYER("text.player", "玩家"), MISC("text.misc", "杂项"), FUN("text.fun", "娱乐");

        private final String key, chinese;

        Category(String key, String chinese) {
            this.key = key;
            this.chinese = chinese;
        }

        public String getName() {
            return I18n.getCurrentLanguage() == Language.CHINESE ? chinese : I18n.get(key);
        }
    }

    @Override
    public void init() {
        super.init();
        searchBar.setX(x + width - 275);
        searchBar.setY(y + 25);
        searchBar.setWidth(216);
        var manager = PupperClient.getInstance().getModManager();
        items = manager.getMods().stream().filter(mod -> !mod.isHidden()).map(mod ->
                new Item(mod, !manager.getSettingsByMod(mod).isEmpty())).toList();
        filteredQuery = null;
        pressedCategory = null;
        pressed = null;
        scrollHelper.reset();
        updateFilteredItems();
    }

    public ModsPage(PupperClientGui parent) {
        super(parent, "text.mods", Icon.INVENTORY_2, new RightLeftTransition(true));
    }

    private void updateFilteredItems() {
        String query = searchBar.getText().trim();
        if (Objects.equals(filteredQuery, query) && filteredCategory == selectedCategory) return;
        filteredQuery = query;
        filteredCategory = selectedCategory;
        filteredItems = items.stream().filter(item -> {
            Mod mod = item.mod;
            return !mod.isHidden() && (query.isEmpty() || SearchUtils.isSimilar(mod.getName(), query))
                    && (selectedCategory == Category.ALL || mod.getCategory() != null
                    && mod.getCategory().name().equals(selectedCategory.name()));
        }).toList();
        scrollHelper.reset();
        int rows = (filteredItems.size() + COLUMNS - 1) / COLUMNS;
        scrollHelper.setMaxScroll(Math.max(0, rows * (CARD_HEIGHT + GAP) - GAP), viewportHeight());
    }

    @Override
    public void draw(double mouseX, double mouseY) {
        updateFilteredItems();
        super.draw(mouseX, mouseY);
        ColorPalette palette = PupperClient.getInstance().getColorManager().getPalette();
        Skia.drawHeightCenteredText(I18n.get(getTitle()), x + PADDING, y + 46, palette.getOnSurface(), Fonts.getMedium(34));
        drawTabs(mouseX, mouseY, palette);
        if (filteredItems.isEmpty()) {
            Skia.drawFullCenteredText(I18n.getCurrentLanguage() == Language.CHINESE ? "没有匹配的模组" : "No matching mods",
                    x + width / 2, y + GRID_Y + viewportHeight() / 2, palette.getOnSurfaceVariant(), Fonts.getRegular(16));
            return;
        }

        Hit hover = hit(mouseX, mouseY);
        Item hoveredItem = overGrid(mouseX, mouseY) ? itemAt(mouseX, mouseY) : null;
        float scroll = scrollHelper.getValue();
        Skia.save();
        try {
            Skia.clip(x + PADDING, y + GRID_Y, width - PADDING * 2, viewportHeight(), 0);
            for (int i = 0; i < filteredItems.size(); i++) {
                float top = cardY(i, scroll);
                if (top + CARD_HEIGHT <= y + GRID_Y || top >= y + height - GRID_BOTTOM) continue;
                Item item = filteredItems.get(i);
                drawCard(item, cardX(i), top, cardWidth(), hoveredItem == item, hover, palette);
            }
        } finally {
            Skia.restore();
        }
    }

    private void drawTabs(double mouseX, double mouseY, ColorPalette p) {
        float tx = x + PADDING;
        Skia.drawLine(tx, y + TAB_Y + 33, x + width - PADDING, y + TAB_Y + 33, 1,
                MaterialTheme.alpha(p.getOutlineVariant(), .55F));
        Category hover = categoryAt(mouseX, mouseY);
        for (Category category : CATEGORIES) {
            String title = category.getName();
            float textWidth = categoryWidth(category) - 30;
            boolean active = category == selectedCategory;
            Color color = active || hover == category ? p.getOnSurface() : p.getOnSurfaceVariant();
            Skia.drawHeightCenteredText(title, tx, y + TAB_Y + 14, color,
                    active ? Fonts.getMedium(14) : Fonts.getRegular(14));
            if (active) Skia.drawRoundedRect(tx, y + TAB_Y + 31, textWidth, 2.5F, 1.25F, p.getPrimary());
            tx += textWidth + 30;
        }
    }

    private void drawCard(Item item, float left, float top, float w, boolean hovered, Hit hover, ColorPalette p) {
        float surfaceOpacity = MaterialTheme.opacity();
        Color state = hovered ? p.getSurfaceContainerHighest() : p.getSurfaceContainerHigh();
        Skia.drawRoundedRect(left, top, w, CARD_HEIGHT, 16, MaterialTheme.alpha(state, surfaceOpacity));
        float iconX = left + 29;
        Skia.drawFullCenteredText(item.mod.getIcon(), iconX, top + 28, p.getOnSurfaceVariant(), Fonts.getIcon(27));

        String name = Skia.getLimitText(item.mod.getName(), Fonts.getMedium(17), w - 32 - (item.hasSettings ? ACTION_SIZE : 0));
        Skia.drawHeightCenteredText(name, left + 16, top + 66, p.getOnSurface(), Fonts.getMedium(17));
        if (item.mod.getCategory() != null) {
            for (Category category : CATEGORIES) {
                if (item.mod.getCategory().name().equals(category.name())) {
                    Skia.drawHeightCenteredText(category.getName(), left + 16, top + 88, p.getOnSurfaceVariant(), Fonts.getRegular(12));
                    break;
                }
            }
        }

        float actionX = left + w - 52;
        boolean switchPressed = pressed != null && pressed.item == item && pressed.toggle;
        drawToggle(item, actionX, top + 18, switchPressed, p);
        if (item.hasSettings) {
            boolean focus = hover != null && hover.item == item && !hover.toggle;
            if (focus) {
                Skia.drawRoundedRect(actionX + 2, top + 66, 32, 32, 10, MaterialTheme.alpha(p.getOnSurface(), .09F));
            }
            Skia.drawFullCenteredText(Icon.SETTINGS, actionX + 18, top + 82,
                    focus ? p.getOnSurface() : p.getOnSurfaceVariant(), Fonts.getIcon(17));
        }
    }

    private void drawToggle(Item item, float x, float y, boolean held, ColorPalette p) {
        float end = item.mod.isEnabled() ? 1 : 0;
        if (item.switchMotion.getEnd() != end) {
            item.switchMotion = HUDModSettings.getInstance().getReducedMotionSetting().isEnabled()
                    ? new DummyAnimation(end) : new EaseEmphasizedDecelerate(145, item.switchMotion.getValue(), end);
        }
        float value = item.switchMotion.getValue();
        Color onTrack = blend(p.getSecondaryContainer(), p.getPrimary(), .36F);
        Skia.drawRoundedRect(x, y, 36, 20, 10, blend(p.getSurface(), onTrack, value));
        if (value < 1) {
            Skia.drawOutline(x, y, 36, 20, 10, 1, MaterialTheme.alpha(p.getOutline(), 1 - value));
        }
        float thumb = x + 10 + 16 * value;
        Skia.drawCircle(thumb, y + 10, 5.25F + value * 1.25F + (held ? 1 : 0),
                blend(p.getOutline(), p.getPrimary(), value));
        if (value > .5F) {
            Skia.drawFullCenteredText(Icon.CHECK, thumb, y + 10,
                    MaterialTheme.alpha(p.getOnPrimary(), 2 * value - 1), Fonts.getIcon(10));
        }
    }

    private static Color blend(Color a, Color b, float amount) {
        return new Color(Math.round(Mth.lerp(amount, (float) a.getRed(), b.getRed())),
                Math.round(Mth.lerp(amount, (float) a.getGreen(), b.getGreen())),
                Math.round(Mth.lerp(amount, (float) a.getBlue(), b.getBlue())));
    }

    private float viewportHeight() { return height - GRID_Y - GRID_BOTTOM; }
    private float cardWidth() { return (width - PADDING * 2 - GAP * (COLUMNS - 1)) / COLUMNS; }
    private float cardX(int index) { return x + PADDING + index % COLUMNS * (cardWidth() + GAP); }
    private float cardY(int index, float scroll) { return y + GRID_Y + index / COLUMNS * (CARD_HEIGHT + GAP) + scroll; }

    private float categoryWidth(Category category) {
        return Fonts.getMedium(14).measureTextWidth(category.getName()) + 30;
    }

    private Category categoryAt(double mouseX, double mouseY) {
        float tx = x + PADDING;
        for (Category category : CATEGORIES) {
            float w = categoryWidth(category);
            if (MouseUtils.isInside(mouseX, mouseY, tx, y + TAB_Y - 5, w - 4, 39)) return category;
            tx += w;
        }
        return null;
    }

    private boolean overGrid(double mouseX, double mouseY) {
        return MouseUtils.isInside(mouseX, mouseY, x + PADDING, y + GRID_Y, width - PADDING * 2, viewportHeight());
    }

    private int itemIndex(double mouseX, double mouseY) {
        if (!overGrid(mouseX, mouseY)) return -1;
        float scroll = scrollHelper.getValue();
        int col = (int) ((mouseX - x - PADDING) / (cardWidth() + GAP));
        int row = (int) ((mouseY - y - GRID_Y - scroll) / (CARD_HEIGHT + GAP));
        int index = row * COLUMNS + col;
        if (col < 0 || col >= COLUMNS || row < 0 || index >= filteredItems.size()) return -1;
        return MouseUtils.isInside(mouseX, mouseY, cardX(index), cardY(index, scroll), cardWidth(), CARD_HEIGHT) ? index : -1;
    }

    private Item itemAt(double mouseX, double mouseY) {
        int index = itemIndex(mouseX, mouseY);
        return index < 0 ? null : filteredItems.get(index);
    }

    private Hit hit(double mouseX, double mouseY) {
        int index = itemIndex(mouseX, mouseY);
        if (index < 0) return null;
        float ax = cardX(index) + cardWidth() - 52;
        float top = cardY(index, scrollHelper.getValue());
        Item item = filteredItems.get(index);
        if (MouseUtils.isInside(mouseX, mouseY, ax - 4, top + 10, ACTION_SIZE + 8, ACTION_SIZE)) return new Hit(item, true);
        if (item.hasSettings && MouseUtils.isInside(mouseX, mouseY, ax, top + 64, ACTION_SIZE, ACTION_SIZE)) return new Hit(item, false);
        return null;
    }

    @Override
    public void mousePressed(double mouseX, double mouseY, int button) {
        super.mousePressed(mouseX, mouseY, button);
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return;
        updateFilteredItems();
        pressedCategory = categoryAt(mouseX, mouseY);
        pressed = hit(mouseX, mouseY);
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        super.mouseReleased(mouseX, mouseY, button);
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return;
        Category category = pressedCategory;
        pressedCategory = null;
        Hit target = pressed;
        pressed = null;
        if (category != null && category == categoryAt(mouseX, mouseY)) {
            selectedCategory = category;
            updateFilteredItems();
        } else if (target != null && target.equals(hit(mouseX, mouseY))) {
            if (target.toggle) target.item.mod.toggle();
            else parent.setCurrentPage(new SettingsImplPage(parent, ModsPage.class, target.item.mod));
        }
    }

    @Override
    public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (overGrid(mouseX, mouseY)) super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private record Hit(Item item, boolean toggle) {}

    private static class Item {
        private final Mod mod;
        private final boolean hasSettings;
        private Animation switchMotion;

        private Item(Mod mod, boolean hasSettings) {
            this.mod = mod;
            this.hasSettings = hasSettings;
            switchMotion = new DummyAnimation(mod.isEnabled() ? 1 : 0);
        }
    }
}
