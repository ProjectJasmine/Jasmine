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

package cn.pupperclient.management.config.impl;

import cn.pupperclient.utils.system.PlatformKeys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLKeycode;

public final class SdlInputChecks {
    private SdlInputChecks() { }

    public static void main(String[] args) {
        require(LegacyInput.keyboard('R') == InputConstants.KEY_R, "GLFW letters were reused as SDL indices");
        require(LegacyInput.keyboard('0') == InputConstants.KEY_0, "GLFW zero migrated to the wrong key");
        require(LegacyInput.keyboard(256) == InputConstants.KEY_ESCAPE, "Escape lost its binding");
        require(LegacyInput.keyboard(302) == InputConstants.KEY_F13, "F13 was migrated as part of the F1–F12 range");
        require(LegacyInput.keyboard(335) == InputConstants.KEY_NUMPADENTER, "Keypad Enter lost its distinct binding");
        require(LegacyInput.keyboard(344) == InputConstants.KEY_RSHIFT, "Right Shift migrated to the wrong modifier");
        require(LegacyInput.keyboard(-1) == 0 && LegacyInput.keyboard(314) == 0, "Unsupported keys must stay unbound");
        require(LegacyInput.mouse(0) == InputConstants.MOUSE_BUTTON_LEFT, "GLFW left click did not become SDL left click");
        require(LegacyInput.mouse(1) == InputConstants.MOUSE_BUTTON_RIGHT, "GLFW right click migrated to SDL middle click");
        require(LegacyInput.mouse(2) == InputConstants.MOUSE_BUTTON_MIDDLE, "GLFW middle click migrated to SDL right click");
        require(LegacyInput.mouse(7) == InputConstants.MOUSE_BUTTON_8, "An extra mouse button was lost");

        var event = new KeyEvent(InputConstants.KEY_Q, InputConstants.KEYCODE_A, PlatformKeys.command(), false);
        require(InputConstants.getKey(event).getValue() == InputConstants.KEY_Q, "Bindings must use physical keys");
        require(event.shortcutKey() == InputConstants.KEYCODE_A, "Shortcuts must use the layout's logical key");
        for (var key : new InputConstants.Key[] { InputConstants.getKey(event), InputConstants.UNKNOWN,
                InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT) }) {
            require(InputConstants.getKey(key.getName()).equals(key), "Persisted key name did not round-trip: " + key.getName());
        }

        int leftCommand = Integer.lowestOneBit(PlatformKeys.command());
        int rightCommand = PlatformKeys.command() ^ leftCommand;
        require(PlatformKeys.isCommand(leftCommand) && PlatformKeys.isCommand(rightCommand), "Either command key must trigger shortcuts");
        require(PlatformKeys.isCommand(rightCommand | InputConstants.MOD_CAPS_LOCK | InputConstants.MOD_NUM_LOCK
                | (short) SDLKeycode.SDL_KMOD_SCROLL), "Lock state must not suppress a shortcut");
        require(!PlatformKeys.isCommand(leftCommand | InputConstants.MOD_ALT), "Unexpected modifier was accepted");
        require(PlatformKeys.isCommandWithShift(leftCommand | SDLKeycode.SDL_KMOD_RSHIFT), "Right Shift did not extend a command shortcut");
        require(!PlatformKeys.isCommandWithShift(leftCommand), "Command without Shift matched a shifted shortcut");
        require(PlatformKeys.isShift(SDLKeycode.SDL_KMOD_LSHIFT) && PlatformKeys.isShift(SDLKeycode.SDL_KMOD_RSHIFT),
                "Either Shift key must work on its own");
        System.out.println("SDL input checks passed: legacy migration, stable names, physical/logical keys and shortcut masks.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
