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

package cn.pupperclient.utils.system;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLKeycode;

/**
 * The modifier that means "command" on the current desktop.
 *
 * <p>macOS users expect ⌘ for clipboard, select-all and search shortcuts; every
 * other desktop uses Control. SDL reports separate bits for the left and right
 * variants of each modifier.
 */
public final class PlatformKeys {

    private PlatformKeys() { }

    /** SDL modifier mask for the platform's command key. */
    public static int command() {
        return OS.isMacOS() ? InputConstants.MOD_SUPER : InputConstants.MOD_CONTROL;
    }

    /** The command key held on its own, with no other modifier. */
    public static boolean isCommand(int modifiers) {
        return hasOnly(modifiers, command());
    }

    /** The command key held together with Shift. */
    public static boolean isCommandWithShift(int modifiers) {
        return (modifiers & command()) != 0 && (modifiers & InputConstants.MOD_SHIFT) != 0
                && hasOnly(modifiers, command() | InputConstants.MOD_SHIFT);
    }

    public static boolean isShift(int modifiers) {
        return hasOnly(modifiers, InputConstants.MOD_SHIFT);
    }

    private static boolean hasOnly(int modifiers, int mask) {
        // SDL sends a 16-bit mask; Scroll Lock occupies the high bit.
        int pressed = (modifiers & 0xffff)
                & ~(InputConstants.MOD_CAPS_LOCK | InputConstants.MOD_NUM_LOCK | SDLKeycode.SDL_KMOD_SCROLL);
        return (pressed & mask) != 0 && (pressed & ~mask) == 0;
    }
}
