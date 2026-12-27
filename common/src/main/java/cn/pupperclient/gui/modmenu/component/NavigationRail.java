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

package cn.pupperclient.gui.modmenu.component;

import java.util.List;

import cn.pupperclient.PupperClient;
import cn.pupperclient.animation.SimpleAnimation;
import cn.pupperclient.gui.api.PupperClientGui;
import cn.pupperclient.gui.api.page.SimplePage;
import cn.pupperclient.gui.edithud.GuiEditHUD;
import cn.pupperclient.management.color.api.ColorPalette;
import cn.pupperclient.management.mod.impl.settings.HUDModSettings;
import cn.pupperclient.skia.Skia;
import cn.pupperclient.skia.font.Fonts;
import cn.pupperclient.skia.font.Icon;
import cn.pupperclient.ui.component.Component;
import cn.pupperclient.ui.theme.MaterialTheme;
import cn.pupperclient.utils.language.I18n;
import cn.pupperclient.utils.language.Language;
import cn.pupperclient.utils.mouse.MouseUtils;
import com.mojang.blaze3d.platform.InputConstants;

public class NavigationRail extends Component {

    private static final float ROW_HEIGHT = 40;
    private static final float ROW_GAP = 5;
    private static final float INSET = 15;
    private static final int NONE = -1;
    private final PupperClientGui parent;
    private final List<SimplePage> pages;
    private final SimpleAnimation selection = new SimpleAnimation();
    private int selected, pressed = NONE;

    public NavigationRail(PupperClientGui parent, float x, float y, float width, float height) {
        super(x, y);
        this.parent = parent;
        this.width = width;
        this.height = height;
        pages = List.copyOf(parent.getPages());
        selected = Math.max(0, pages.indexOf(parent.getCurrentPage()));
    }

    @Override
    public void draw(double mouseX, double mouseY) {
        ColorPalette p = PupperClient.getInstance().getColorManager().getPalette();
        Skia.drawLine(x + width - 1, y + 24, x + width - 1, y + height - 24, 1,
                MaterialTheme.alpha(p.getOutlineVariant(), .54F));
        drawFlower(x + 35, y + 40, p);
        Skia.drawHeightCenteredText("Jasmine UI", x + 56, y + 40, p.getOnSurface(), Fonts.getMedium(18));

        if (HUDModSettings.getInstance().getReducedMotionSetting().isEnabled()) selection.setValue(rowTop(selected));
        else selection.onTick(rowTop(selected), 19);
        Skia.drawRoundedRect(x + INSET, selection.getValue(), width - INSET * 2, ROW_HEIGHT, 11, p.getSecondaryContainer());

        int hover = hit(mouseX, mouseY);
        for (int i = 0; i < pages.size(); i++) {
            SimplePage page = pages.get(i);
            drawRow(i, I18n.get(page.getTitle()), page.getIcon(), hover, p);
        }
        Skia.drawLine(x + 20, rowTop(pages.size()) - 9, x + width - 20, rowTop(pages.size()) - 9, 1,
                MaterialTheme.alpha(p.getOutlineVariant(), .54F));
        drawRow(pages.size(), I18n.getCurrentLanguage() == Language.CHINESE ? "编辑 HUD" : "Edit HUD", Icon.EDIT, hover, p);
    }

    private void drawFlower(float cx, float cy, ColorPalette p) {
        for (int i = 0; i < 5; i++) {
            double angle = i * Math.TAU / 5 - Math.PI / 2;
            Skia.drawCircle(cx + 5.6F * (float) Math.cos(angle), cy + 5.6F * (float) Math.sin(angle), 2.75F, p.getPrimary());
        }
        Skia.drawCircle(cx, cy, 1.75F, p.getPrimary());
    }

    private void drawRow(int index, String title, String icon, int hover, ColorPalette p) {
        float top = rowTop(index), center = top + ROW_HEIGHT / 2;
        if (hover == index || pressed == index) {
            Skia.drawRoundedRect(x + INSET, top, width - INSET * 2, ROW_HEIGHT, 11,
                    MaterialTheme.alpha(p.getOnSurface(), pressed == index ? .12F : .07F));
        }
        boolean active = index == selected;
        var color = active ? p.getOnSecondaryContainer() : p.getOnSurfaceVariant();
        Skia.drawFullCenteredText(icon, x + 35, center, color, active ? Fonts.getIconFill(20) : Fonts.getIcon(20));
        Skia.drawHeightCenteredText(title, x + 56, center, color, active ? Fonts.getMedium(15) : Fonts.getRegular(15));
    }

    private float rowTop(int index) {
        return index == pages.size() ? y + height - 53 : y + 78 + index * (ROW_HEIGHT + ROW_GAP);
    }

    private int hit(double mouseX, double mouseY) {
        for (int i = 0; i <= pages.size(); i++) {
            if (MouseUtils.isInside(mouseX, mouseY, x + INSET, rowTop(i), width - INSET * 2, ROW_HEIGHT)) return i;
        }
        return NONE;
    }

    @Override
    public void mousePressed(double mouseX, double mouseY, int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) pressed = hit(mouseX, mouseY);
    }

    @Override
    public void mouseReleased(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return;
        int target = pressed;
        pressed = NONE;
        if (target == NONE || target != hit(mouseX, mouseY)) return;
        if (target == pages.size()) {
            parent.close(new GuiEditHUD(parent));
        } else {
            selectPage(pages.get(target));
        }
    }

    public void selectPage(SimplePage page) {
        int target = pages.indexOf(page);
        if (target == NONE) return;
        selected = target;
        parent.setCurrentPage(page);
    }
}
