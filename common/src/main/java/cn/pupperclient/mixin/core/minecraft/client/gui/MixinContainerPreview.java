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

package cn.pupperclient.mixin.core.minecraft.client.gui;

import cn.pupperclient.gui.tooltip.ContainerPreview;
import cn.pupperclient.utils.system.OS;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class MixinContainerPreview extends Screen {
    @Shadow @Nullable protected abstract SlotWidget getHoveredSlot();
    @Unique private final ContainerPreview pupper$containerPreview = new ContainerPreview();
    @Unique private boolean pupper$slotsExtracted;

    protected MixinContainerPreview(Component title) {
        super(title);
    }

    @Inject(method = "extractSlots", at = @At("HEAD"))
    private void pupper$prepareContainerPreview(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (minecraft.gui.screen() != this) return;
        pupper$slotsExtracted = true;
        SlotWidget hoveredSlot = graphics.mouseX() >= 0 && graphics.mouseY() >= 0 ? getHoveredSlot() : null;
        Slot slot = hoveredSlot != null ? hoveredSlot.slot() : null;
        ItemStack hovered = slot != null && slot.isActive() ? slot.getItem() : ItemStack.EMPTY;
        pupper$updatePreview(graphics, hovered);
    }

    @Inject(method = "extractCarriedItem", at = @At("TAIL"))
    private void pupper$drawContainerPreview(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (minecraft.gui.screen() != this) return;
        // The narrow recipe book still extracts the carried item while skipping its slots.
        if (!pupper$slotsExtracted) pupper$updatePreview(graphics, ItemStack.EMPTY);
        pupper$slotsExtracted = false;
        pupper$containerPreview.extractItems(graphics);
    }

    @Unique
    private void pupper$updatePreview(GuiGraphicsExtractor graphics, ItemStack hovered) {
        pupper$containerPreview.update(this, hovered, graphics.mouseX(), graphics.mouseY(), width, height,
            pupper$controlDown());
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void pupper$ignorePreviewClicks(MouseButtonEvent event, boolean doubled,
                                             CallbackInfoReturnable<Boolean> cir) {
        if (pupper$controlDown() && pupper$containerPreview.contains(event.x(), event.y()))
            cir.setReturnValue(true);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void pupper$clearContainerPreview(CallbackInfo ci) {
        ContainerPreview.captureEnderChest(this);
        pupper$slotsExtracted = false;
        pupper$containerPreview.clear();
    }

    @Unique private boolean pupper$controlDown() {
        return OS.isMacOS()
            ? InputConstants.isKeyDown(InputConstants.KEY_LGUI)
                || InputConstants.isKeyDown(InputConstants.KEY_RGUI)
            : InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
    }
}
