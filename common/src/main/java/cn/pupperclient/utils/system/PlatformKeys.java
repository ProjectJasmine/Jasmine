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

import org.lwjgl.glfw.GLFW;

/**
 * The modifier that means "command" on the current desktop.
 *
 * <p>macOS users expect ⌘ for clipboard, select-all and search shortcuts; every
 * other desktop uses Control. GLFW reports both as separate modifier bits, so a
 * caller compares against {@link #command()} instead of naming one of them.
 */
public final class PlatformKeys {

    private PlatformKeys() { }

    /** GLFW modifier bit for the platform's command key. */
    public static int command() {
        return OS.isMacOS() ? GLFW.GLFW_MOD_SUPER : GLFW.GLFW_MOD_CONTROL;
    }

    /** The command key held on its own, with no other modifier. */
    public static boolean isCommand(int modifiers) {
        return modifiers == command();
    }

    /** The command key held together with Shift. */
    public static boolean isCommandWithShift(int modifiers) {
        return modifiers == (command() | GLFW.GLFW_MOD_SHIFT);
    }
}
