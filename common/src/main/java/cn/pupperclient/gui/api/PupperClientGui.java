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

package cn.pupperclient.gui.api;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import cn.pupperclient.PupperClient;
import com.mojang.blaze3d.platform.InputConstants;

import cn.pupperclient.animation.Animation;
import cn.pupperclient.animation.cubicbezier.impl.EaseEmphasizedDecelerate;
import cn.pupperclient.animation.cubicbezier.impl.EaseStandard;
import cn.pupperclient.animation.other.DummyAnimation;
import cn.pupperclient.gui.api.page.GuiTransition;
import cn.pupperclient.gui.api.page.SimplePage;
import cn.pupperclient.management.color.api.ColorPalette;
import cn.pupperclient.management.config.ConfigType;
import cn.pupperclient.management.mod.impl.settings.HUDModSettings;
import cn.pupperclient.management.mod.impl.settings.ModMenuSettings;
import cn.pupperclient.skia.Skia;
import cn.pupperclient.ui.component.Component;
import cn.pupperclient.ui.theme.MaterialTheme;

import io.github.humbleui.types.Point;
import io.github.humbleui.types.RRect;
import net.minecraft.client.gui.screens.Screen;

public abstract class PupperClientGui extends SimplePupperClientGui {
    private static final float MIN_SCREEN_SCALE = 0.975F;
    private static final int OPEN_DURATION = 240;
    private static final int CLOSE_DURATION = 155;
    private static final int PAGE_DURATION = 185;
    private static final float PAGE_TRAVEL = 12;
    private static final float SCREEN_CORNER_RADIUS = 25;
    private static final Color LIGHT_MIST = new Color(0xEFF6FF);
    private static final Color LIGHT_WISTERIA = new Color(0xF1ECFA);
    private static final Color DARK_MIST = new Color(0x222C3A);
    private static final Color DARK_WISTERIA = new Color(0x2C2538);

    protected List<Component> components = new ArrayList<>();
    protected List<SimplePage> pages;

    protected SimplePage currentPage;
    protected SimplePage lastPage;

    private Animation inOutAnimation;
    private Animation enteringOffset = new DummyAnimation(0);
    private Animation leavingOffset = new DummyAnimation(0);
    private boolean closable;
    private boolean closing;
    private Screen nextScreen;

    public PupperClientGui() {
        super();

        this.pages = createPages();

        if (!pages.isEmpty()) {
            this.currentPage = pages.getFirst();
        }
    }

    @Override
    public void init() {
        super.init();
        clearTextInputFocus();
        inOutAnimation = reducedMotion() ? new DummyAnimation(1) : new EaseEmphasizedDecelerate(OPEN_DURATION, 0, 1);
        closable = true;
        closing = false;
        nextScreen = null;
        lastPage = null;
        enteringOffset = new DummyAnimation(0);
        if (currentPage != null) {
            currentPage.setAnimation(new DummyAnimation(1));
            setPageSize(currentPage);
            currentPage.init();
        }
    }

    public void setPageSize(SimplePage p) {
        p.setX(getX());
        p.setY(getY());
        p.setWidth(getWidth());
        p.setHeight(getHeight());
    }

    @Override
    public void draw(double mouseX, double mouseY) {

        ColorPalette palette = PupperClient.getInstance().getColorManager().getPalette();
        float animationValue = inOutAnimation.getValue();
        float screenScale = getLayoutScale() * (MIN_SCREEN_SCALE + ((1 - MIN_SCREEN_SCALE) * animationValue));
        double contentMouseX = toContentMouseX(mouseX, screenScale);
        double contentMouseY = toContentMouseY(mouseY, screenScale);

        int saveCount = Skia.getCanvas().getSaveCount();
        Skia.save();
        try {
            Skia.scale(getX(), getY(), getWidth(), getHeight(), screenScale);
            // Bound the animated layer after scaling; ten local pixels retain the panel shadow.
            Skia.setAlpha((int) (animationValue * 255), getX() - 10, getY() - 10,
                    getWidth() + 20, getHeight() + 20);

            drawWindow(palette);
            Skia.save();
            Skia.clip(getX(), getY(), getWidth(), getHeight(), SCREEN_CORNER_RADIUS);

            if (lastPage != null) {
                GuiTransition currentTransition = currentPage.getTransition();
                if (lastPage.getAnimation().isFinished()) {
                    lastPage = null;
                } else if (currentTransition != null && currentTransition.isConsecutive()) {
                    drawPage(lastPage, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY);
                }
            }
            if (currentPage != null) drawPage(currentPage, contentMouseX, contentMouseY);

            for (Component c : components) {
                c.draw(contentMouseX, contentMouseY);
            }

        } finally {
            Skia.getCanvas().restoreToCount(saveCount);
        }

    }

    private void drawWindow(ColorPalette palette) {
        float x = getX(), y = getY(), width = getWidth(), height = getHeight();
        float opacity = MaterialTheme.opacity();
        ModMenuSettings settings = ModMenuSettings.getInstance();
        if (opacity > 0 && opacity < 1 && settings != null && settings.getBlurSetting().isEnabled()) {
            Skia.drawBackdropBlur(x, y, width, height, SCREEN_CORNER_RADIUS,
                    settings.getBlurIntensitySetting().getValue() * .3f);
        }
        if (opacity > 0) {
            Skia.drawShadow(x, y, width, height, SCREEN_CORNER_RADIUS);
            boolean dark = palette.isDarkMode();
            // One quiet gradient belongs to the window; cards and controls keep their Material roles.
            Skia.getCanvas().drawGradient(RRect.makeXYWH(x, y, width, height, SCREEN_CORNER_RADIUS),
                    new Point(x, y), new Point(x + width, y + height), new int[] {
                        MaterialTheme.alpha(dark ? DARK_MIST : LIGHT_MIST, opacity).getRGB(),
                        MaterialTheme.alpha(dark ? DARK_WISTERIA : LIGHT_WISTERIA, opacity).getRGB()
                    }, new float[] {0, 1}, 0);
            Skia.drawOutline(x, y, width, height, SCREEN_CORNER_RADIUS, 1,
                    MaterialTheme.alpha(palette.getOutline(), opacity * .32f));
        }
    }

    private void drawPage(SimplePage page, double mouseX, double mouseY) {
        float opacity = page.getAnimation().getValue();
        if (opacity <= 0) return;
        float offset = getTransitionOffset(page);
        int count = Skia.getCanvas().getSaveCount();
        Skia.save();
        try {
            Skia.clip(page.getX(), page.getY(), page.getWidth(), page.getHeight(), 0);
            Skia.setAlpha(Math.round(opacity * 255), page.getX(), page.getY(), page.getWidth(), page.getHeight());
            Skia.translate(offset, 0);
            page.draw(mouseX - offset, mouseY);
        } finally {
            Skia.getCanvas().restoreToCount(count);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (closing && inOutAnimation.isFinished()) {
            Screen target = nextScreen;
            closing = false;
            nextScreen = null;
            if (client.gui.screen() == this) {
                client.gui.setScreen(target);
            }
        }
    }

    @Override
    public boolean onMousePressed(double mouseX, double mouseY, int button, boolean doubled) {
        if (closing) {
            return true;
        }

        float screenScale = getScreenScale();
        double contentMouseX = toContentMouseX(mouseX, screenScale);
        double contentMouseY = toContentMouseY(mouseY, screenScale);
        double[] pageMouse = toCurrentPageMouse(contentMouseX, contentMouseY);

        if (currentPage != null) {
            currentPage.mousePressed(pageMouse[0], pageMouse[1], button);
        }

        for (Component c : components) {
            c.mousePressed(contentMouseX, contentMouseY, button);
        }
        return true;
    }

    @Override
    public boolean onMouseReleased(double mouseX, double mouseY, int button) {
        if (closing) {
            return true;
        }

        float screenScale = getScreenScale();
        double contentMouseX = toContentMouseX(mouseX, screenScale);
        double contentMouseY = toContentMouseY(mouseY, screenScale);
        double[] pageMouse = toCurrentPageMouse(contentMouseX, contentMouseY);

        if (currentPage != null) {
            currentPage.mouseReleased(pageMouse[0], pageMouse[1], button);
        }

        for (Component c : components) {
            c.mouseReleased(contentMouseX, contentMouseY, button);
        }
        return true;
    }

    @Override
    public boolean onMouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (closing) {
            return true;
        }

        float screenScale = getScreenScale();
        double contentMouseX = toContentMouseX(mouseX, screenScale);
        double contentMouseY = toContentMouseY(mouseY, screenScale);
        double[] pageMouse = toCurrentPageMouse(contentMouseX, contentMouseY);

        // A wheel event belongs to whatever is under the cursor: the page content, or a
        // chrome component such as the navigation rail. Delivering it to both made the
        // rail scroll while the list underneath it scrolled.
        boolean handledByChrome = false;
        for (Component c : components) {
            if (!c.isHovered(contentMouseX, contentMouseY)) {
                continue;
            }
            c.mouseScrolled(contentMouseX, contentMouseY, horizontalAmount, verticalAmount);
            handledByChrome = true;
        }

        if (!handledByChrome && currentPage != null) {
            currentPage.mouseScrolled(pageMouse[0], pageMouse[1], horizontalAmount, verticalAmount);
        }
        return true;
    }

    @Override
    public boolean onCharTyped(int chr) {

        if (currentPage != null) {
            currentPage.charTyped(chr);
        }

        for (Component c : components) {
            c.charTyped(chr);
        }
        return true;
    }

    @Override
    public boolean onKeyPressed(int keyCode, int shortcutKey, int modifiers) {

        if (keyCode == InputConstants.KEY_ESCAPE && closable) {
            onClose();
            return true;
        }

        if (currentPage != null) {
            currentPage.keyPressed(keyCode, shortcutKey, modifiers);
        }

        for (Component c : components) {
            c.keyPressed(keyCode, shortcutKey, modifiers);
        }
        return true;
    }

    public void close(Screen nextScreen) {
        if (!closing && inOutAnimation.getEnd() == 1) {
            this.nextScreen = nextScreen;
            closing = true;
            clearTextInputFocus();
            inOutAnimation = reducedMotion() ? new DummyAnimation(0) : new EaseStandard(CLOSE_DURATION, inOutAnimation.getValue(), 0);
            client.execute(() -> {
                PupperClient.getInstance().getConfigManager().save(ConfigType.MOD);
            });
        }
    }

    public void close() {
        close(null);
    }

    @Override
    public void onClose() {
        if (closable) {
            close();
        }
    }

    public SimplePage getCurrentPage() {
        return currentPage;
    }

    public void setCurrentPage(SimplePage page) {
        if (page == null || page == currentPage) {
            return;
        }

        clearTextInputFocus();
        if (currentPage == null) {
            currentPage = page;
            setPageSize(currentPage);
            currentPage.init();
            return;
        }

        float outgoingOpacity = currentPage.getAnimation().getValue();
        float outgoingOffset = enteringOffset.getValue();
        GuiTransition transition = currentPage.getTransition();
        boolean returning = page == lastPage && transition != null && transition.isConsecutive();
        float returningOpacity = returning ? page.getAnimation().getValue() : 0;
        float incomingOffset = returning ? leavingOffset.getValue() : PAGE_TRAVEL;
        lastPage = currentPage;
        currentPage.onClosed();
        this.currentPage = page;
        closable = true;
        if (reducedMotion()) {
            currentPage.setAnimation(new DummyAnimation(1));
            enteringOffset = new DummyAnimation(0);
            lastPage = null;
        } else {
            currentPage.setAnimation(new EaseEmphasizedDecelerate(PAGE_DURATION, returningOpacity, 1));
            lastPage.setAnimation(new EaseStandard(PAGE_DURATION, outgoingOpacity, 0));
            enteringOffset = new EaseEmphasizedDecelerate(PAGE_DURATION, incomingOffset, 0);
            leavingOffset = new EaseStandard(PAGE_DURATION, outgoingOffset, returning ? PAGE_TRAVEL : -PAGE_TRAVEL);
        }

        setPageSize(currentPage);
        currentPage.init();
    }

    public void setCurrentPage(Class<? extends SimplePage> clazz) {

        SimplePage page = getPage(clazz);

        if (page != null) {
            setCurrentPage(page);
        }
    }

    public SimplePage getPage(Class<? extends SimplePage> clazz) {

        SimplePage page = null;

        for (SimplePage p : pages) {
            if (p.getClass().equals(clazz)) {
                page = p;
                break;
            }
        }

        return page;
    }

    public List<SimplePage> getPages() {
        return pages;
    }

    public boolean isClosable() {
        return closable;
    }

    public void setClosable(boolean closable) {
        this.closable = closable;
    }

    private float getScreenScale() {
        if (inOutAnimation == null) {
            return getLayoutScale();
        }
        float animationValue = inOutAnimation.getValue();
        return getLayoutScale() * (MIN_SCREEN_SCALE + ((1 - MIN_SCREEN_SCALE) * animationValue));
    }

    private float getLayoutScale() {
        float availableWidth = Math.max(1, client.getWindow().getWidth() - 32);
        float availableHeight = Math.max(1, client.getWindow().getHeight() - 32);
        float preferred = Math.clamp(Math.max(client.getWindow().getWidth() / 1280F,
                (float) client.getWindow().getGuiScale() / 2.5F), 1, 2.5F);
        return Math.min(preferred, Math.min(availableWidth / getWidth(), availableHeight / getHeight()));
    }

    private double toContentMouseX(double mouseX, float screenScale) {
        double centerX = getX() + getWidth() / 2.0;
        return centerX + ((mouseX - centerX) / screenScale);
    }

    private double toContentMouseY(double mouseY, float screenScale) {
        double centerY = getY() + getHeight() / 2.0;
        return centerY + ((mouseY - centerY) / screenScale);
    }

    private double[] toCurrentPageMouse(double mouseX, double mouseY) {
        if (currentPage == null) {
            return new double[] { mouseX, mouseY };
        }
        return new double[] { mouseX - getTransitionOffset(currentPage), mouseY };
    }

    private float getTransitionOffset(SimplePage page) {
        return (page == currentPage ? enteringOffset : leavingOffset).getValue();
    }

    private boolean reducedMotion() {
        HUDModSettings settings = HUDModSettings.getInstance();
        return settings != null && settings.getReducedMotionSetting().isEnabled();
    }

    public abstract List<SimplePage> createPages();

    public abstract float getX();

    public abstract float getY();

    public abstract float getWidth();

    public abstract float getHeight();
}
