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

package cn.pupperclient.mixin.core.minecraft.client;

import cn.pupperclient.PupperClient;
import cn.pupperclient.event.client.MouseClickEvent;
import cn.pupperclient.management.mod.impl.hud.CPSDisplayMod;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import cn.pupperclient.event.EventBus;
import cn.pupperclient.event.client.MouseScrollEvent;
import cn.pupperclient.management.mod.setting.KeybindSetting;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public abstract class MixinMouse {

    @Inject(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;click(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V", shift = At.Shift.AFTER))
    private void onButtonPressed(long handle, MouseButtonInfo rawButtonInfo, int action, CallbackInfo ci) {
        int button = rawButtonInfo.button();
        if (action == InputConstants.PRESS) {
            for (KeybindSetting s : PupperClient.getInstance().getModManager().getKeybindSettings()) {
                if (s.getKey().equals(Type.MOUSE.getOrCreate(button))) {
                    s.setPressed();
                    s.setKeyDown(true);
                }
            }
        }
    }

    @Inject(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;set(Lcom/mojang/blaze3d/platform/InputConstants$Key;Z)V", shift = At.Shift.AFTER))
    private void onButtonReleased(long window, MouseButtonInfo rawButtonInfo, int action, CallbackInfo ci) {
        int button = rawButtonInfo.button();
        if (action == InputConstants.RELEASE) {
            for (KeybindSetting s : PupperClient.getInstance().getModManager().getKeybindSettings()) {
                if (s.getKey().equals(Type.MOUSE.getOrCreate(button))) {
                    s.setKeyDown(false);
                }
            }
        }
    }

    @Inject(method = "onButton", at = @At("HEAD"))
    private void onMouseButtonEvent(long window, MouseButtonInfo rawButtonInfo, int action, CallbackInfo ci) {
        if (action == InputConstants.PRESS) {
            Minecraft client = Minecraft.getInstance();
            Window win = client.getWindow();
            if (window != win.handle()) return;
            double scaledX = client.mouseHandler.getScaledXPos(win);
            double scaledY = win.getGuiScaledHeight() - client.mouseHandler.getScaledYPos(win);

            EventBus.getInstance().post(new MouseClickEvent(rawButtonInfo.button(), scaledX, scaledY));
        }
    }

    @Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"), cancellable = true)
    private void onMouseScroll(long window, double x_offset, double y_offset, CallbackInfo ci) {
        MouseScrollEvent event = new MouseScrollEvent(y_offset);
        EventBus.getInstance().post(event);
        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    @Inject(method = "onButton", at = @At("HEAD"))
    private void onMouseButtonForCPS(long window, MouseButtonInfo rawButtonInfo, int action, CallbackInfo ci) {
        if (action != InputConstants.PRESS || window != Minecraft.getInstance().getWindow().handle()) return;

        CPSDisplayMod cps = CPSDisplayMod.getInstance();
        if (cps != null) {
            cps.onMouseClick(rawButtonInfo.button(), true);
        }
    }
}
