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

package cn.pupperclient.gui.modmenu;

import java.util.ArrayList;
import java.util.List;

import cn.pupperclient.gui.api.PupperClientGui;
import cn.pupperclient.gui.api.page.SimplePage;
import cn.pupperclient.gui.modmenu.component.NavigationRail;
import cn.pupperclient.gui.modmenu.pages.*;
import cn.pupperclient.PupperClient;
import cn.pupperclient.skia.Skia;
import cn.pupperclient.skia.font.Fonts;
import cn.pupperclient.skia.font.Icon;
import cn.pupperclient.ui.component.Component;
import cn.pupperclient.ui.theme.MaterialTheme;
import com.mojang.blaze3d.platform.InputConstants;

public class GuiModMenu extends PupperClientGui {

    private static final float RAIL_WIDTH = 181;
    private static final float CLOSE_SIZE = 40;
    private NavigationRail navigationRail;

    public GuiModMenu() {
        super();
        currentPage = getPage(ModsPage.class);
    }

    @Override
    public void init() {
        components.clear();
        navigationRail = new NavigationRail(this, getX(), getY(), RAIL_WIDTH, getHeight());
        components.add(navigationRail);
        components.add(new Component(getX() + getWidth() - 30, getY() + 14) {
            private boolean pressed;
            {
                width = 26;
                height = CLOSE_SIZE;
            }

            @Override
            public void draw(double mouseX, double mouseY) {
                var palette = PupperClient.getInstance().getColorManager().getPalette();
                if (isHovered(mouseX, mouseY)) {
                    Skia.drawRoundedRect(x, y, width, height, 10,
                            MaterialTheme.alpha(palette.getOnSurface(), pressed ? .12F : .08F));
                }
                Skia.drawFullCenteredText(Icon.CLOSE, x + width / 2, y + height / 2,
                        palette.getOnSurfaceVariant(), Fonts.getIcon(20));
            }

            @Override
            public void mousePressed(double mouseX, double mouseY, int button) {
                if (button == InputConstants.MOUSE_BUTTON_LEFT) pressed = isHovered(mouseX, mouseY);
            }

            @Override
            public void mouseReleased(double mouseX, double mouseY, int button) {
                if (button != InputConstants.MOUSE_BUTTON_LEFT) return;
                boolean activate = pressed && isHovered(mouseX, mouseY);
                pressed = false;
                if (activate) close();
            }
        });
        super.init();
    }

    public void navigateTo(Class<? extends SimplePage> pageClass) {
        SimplePage page = getPage(pageClass);
        if (page != null) {
            navigationRail.selectPage(page);
        }
    }

    @Override
    public void setPageSize(SimplePage p) {
        p.setX(getX() + navigationRail.getWidth());
        p.setY(getY());
        p.setWidth(getWidth() - navigationRail.getWidth());
        p.setHeight(getHeight());
    }

    @Override
    public List<SimplePage> createPages() {

        List<SimplePage> pages = new ArrayList<>();

        pages.add(new HomePage(this));
        pages.add(new ModsPage(this));
        pages.add(new CosmeticsPage(this));
        pages.add(new ProfilePage(this));
        pages.add(new SettingsPage(this));

        return pages;
    }

    @Override
    public float getX() {
        return ((float) client.getWindow().getWidth() / 2) - (getWidth() / 2);
    }

    @Override
    public float getY() {
        return ((float) client.getWindow().getHeight() / 2) - (getHeight() / 2);
    }

    @Override
    public float getWidth() {
        return 1020;
    }

    @Override
    public float getHeight() {
        return 580;
    }
}
