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

package cn.pupperclient.management.command.impl;

import cn.pupperclient.PupperClient;
import cn.pupperclient.event.EventBus;
import cn.pupperclient.event.client.KeyEvent;
import cn.pupperclient.management.config.ConfigType;
import cn.pupperclient.management.keybind.KeybindManager;
import cn.pupperclient.management.mod.Mod;
import cn.pupperclient.management.mod.ModManager;
import cn.pupperclient.utils.chat.ChatUtils;
import com.mojang.blaze3d.platform.InputConstants;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

public class BindCommand {
    private static final ModManager modManager = PupperClient.getInstance().getModManager();
    private static final Map<String, Object> keyListeners = new HashMap<>();
    private static final Map<String, Integer> KEY_CODES = createKeyCodes();

    public static void handleCommand(String[] args) {
        if (args.length == 1) {
            // 显示绑定帮助
            showBindHelp();
            return;
        }

        String subCommand = args[1].toLowerCase();

        switch (subCommand) {
            case "list":
                listKeybinds();
                break;

            case "clear":
            case "reset":
                if (args.length >= 3) {
                    String modName = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                    clearKeybind(modName);
                } else {
                    // 清除所有按键绑定
                    clearAllKeybinds();
                }
                break;

            default:
                // 绑定特定模组
                String fullName = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                if (args.length == 2 || modManager.getModByCommandName(fullName) != null) {
                    // 进入按键监听模式
                    startKeyListening(fullName);
                } else {
                    String modName = String.join(" ", Arrays.copyOfRange(args, 1, args.length - 1));
                    String keyName = args[args.length - 1];
                    setKeybind(modName, keyName);
                }
                break;
        }
    }

    private static void startKeyListening(String modName) {
        Mod mod = modManager.getModByCommandName(modName);

        if (mod == null) {
            ChatUtils.addChatMessage("§cMod not found: " + modName);
            ChatUtils.addChatMessage("§6Use .list to see available mods");
            return;
        }

        // 取消之前的监听器（如果有）
        if (keyListeners.containsKey(mod.getRawName())) {
            EventBus.getInstance().unregister(keyListeners.get(mod.getRawName()));
            keyListeners.remove(mod.getRawName());
        }

        ChatUtils.addChatMessage("§ePress a key to bind §6" + mod.getName() + "§e to (Press ESC to cancel)");

        Object listener = getListener(mod);

        keyListeners.put(mod.getRawName(), listener);
        EventBus.getInstance().register(listener);
    }

    private static void setKeybind(String modName, String keyName) {
        Mod mod = modManager.getModByCommandName(modName);

        if (mod == null) {
            ChatUtils.addChatMessage("§cMod not found: " + modName);
            return;
        }

        if (keyName.equalsIgnoreCase("none") || keyName.equalsIgnoreCase("clear")) {
            mod.setKeybind(0);
            ChatUtils.addChatMessage("§aCleared keybind for §6" + mod.getName());
            PupperClient.getInstance().getConfigManager().save(ConfigType.KEY);
            return;
        }

        try {
            int keyCode = parseKeyCode(keyName);
            if (keyCode == -1) {
                ChatUtils.addChatMessage("§cInvalid key: " + keyName);
                ChatUtils.addChatMessage("§6Use .bind list to see key names");
                return;
            }

            mod.setKeybind(keyCode);
            ChatUtils.addChatMessage("§aBound §6" + mod.getName() + "§a to §b" + getKeyName(keyCode));
            PupperClient.getInstance().getConfigManager().save(ConfigType.KEY);

        } catch (Exception e) {
            ChatUtils.addChatMessage("§cError setting keybind: " + e.getMessage());
        }
    }

    private static void listKeybinds() {
        ChatUtils.addChatMessage("§6=== Current Keybinds ===");

        KeybindManager keybindManager = PupperClient.getInstance().getKeybindManager();
        int boundCount = 0;

        // 遍历所有按键
        for (Map.Entry<Integer, List<Mod>> entry : keybindManager.keybindMap.entrySet()) {
            int keyCode = entry.getKey();
            List<Mod> mods = entry.getValue();
            String keyName = getKeyName(keyCode);

            for (Mod mod : mods) {
                MutableComponent message = Component.literal("§b• " + mod.getName() + " §7→ §a" + keyName + " §7(scancode: " + keyCode + ")")
                    .withStyle(style -> style
                        .withClickEvent(new ClickEvent.SuggestCommand(".bind " + mod.getRawName() + " none"))
                        .withHoverEvent(new HoverEvent.ShowText(
                            Component.literal("Click to clear this keybind").withStyle(ChatFormatting.GRAY)
                        ))
                    );

                ChatUtils.addChatMessage(message);
                boundCount++;
            }
        }

        if (boundCount == 0) {
            ChatUtils.addChatMessage("§7No keybinds configured");
        } else {
            ChatUtils.addChatMessage("§7Total: " + boundCount + " keybind(s)");
        }

        ChatUtils.addChatMessage("§6Usage: §b.bind <mod> [key] §7- Set keybind");
        ChatUtils.addChatMessage("§6       §b.bind clear [mod] §7- Clear keybind(s)");
    }

    private static void clearKeybind(String modName) {
        Mod mod = modManager.getModByCommandName(modName);

        if (mod == null) {
            ChatUtils.addChatMessage("§cMod not found: " + modName);
            return;
        }

        if (mod.getKeybind() == 0) {
            ChatUtils.addChatMessage("§7No keybind set for " + mod.getName());
            return;
        }

        String oldKeyName = getKeyName(mod.getKeybind());
        mod.setKeybind(0);
        PupperClient.getInstance().getConfigManager().save(ConfigType.KEY);
        ChatUtils.addChatMessage("§aCleared keybind for §6" + mod.getName() + "§a (was: " + oldKeyName + ")");
    }

    private static @NotNull Object getListener(Mod mod) {
        return new Object() {
            public final EventBus.EventListener<KeyEvent> onKey = e -> {
                if (e.isState()) {
                    if (e.getKeybind() == InputConstants.KEY_ESCAPE) {
                        ChatUtils.addChatMessage("§cKey binding cancelled");
                        cleanupListener(mod.getRawName());
                        return;
                    }

                    // 设置按键绑定
                    mod.setKeybind(e.getKeybind());
                    String keyName = getKeyName(e.getKeybind());

                    ChatUtils.addChatMessage("§aBound §6" + mod.getName() + "§a to §b" + keyName + "§a (scancode: " + e.getKeybind() + ")");

                    // 保存配置
                    PupperClient.getInstance().getConfigManager().save(ConfigType.KEY);

                    // 清理监听器
                    cleanupListener(mod.getRawName());
                }
            };
        };
    }


    private static void clearAllKeybinds() {
        int clearedCount = 0;
        for (Mod mod : modManager.getMods()) {
            if (mod.getKeybind() != 0) {
                mod.setKeybind(0);
                clearedCount++;
            }
        }

        PupperClient.getInstance().getConfigManager().save(ConfigType.KEY);
        ChatUtils.addChatMessage("§aCleared all keybinds (" + clearedCount + " mods)");
    }


    private static void showBindHelp() {
        ChatUtils.addChatMessage("§6=== Keybind Commands ===");
        ChatUtils.addChatMessage("§b.bind <mod> §7- Enter key listening mode for a mod");
        ChatUtils.addChatMessage("§b.bind <mod> <key> §7- Set keybind directly");
        ChatUtils.addChatMessage("§b.bind list §7- Show all current keybinds");
        ChatUtils.addChatMessage("§b.bind clear §7- Clear all keybinds");
        ChatUtils.addChatMessage("§b.bind clear <mod> §7- Clear keybind for specific mod");
        ChatUtils.addChatMessage("§6Examples:");
        ChatUtils.addChatMessage("§7  .bind FPSDisplayMod §8- Listen for key press");
        ChatUtils.addChatMessage("§7  .bind FPSDisplayMod R §8- Bind to R key");
        ChatUtils.addChatMessage("§7  .bind FPSDisplayMod none §8- Clear binding");
    }

    public static Set<String> getSupportedKeys() {
        return KEY_CODES.keySet();
    }

    private static int parseKeyCode(String keyName) {
        return KEY_CODES.getOrDefault(keyName.toLowerCase(Locale.ROOT), -1);
    }

    private static Map<String, Integer> createKeyCodes() {
        // 常见按键映射
        Map<String, Integer> keyMap = new HashMap<>();
        keyMap.put("esc", InputConstants.KEY_ESCAPE); keyMap.put("escape", InputConstants.KEY_ESCAPE);
        keyMap.put("space", InputConstants.KEY_SPACE); keyMap.put("tab", InputConstants.KEY_TAB);
        keyMap.put("enter", InputConstants.KEY_RETURN); keyMap.put("return", InputConstants.KEY_RETURN);
        keyMap.put("backspace", InputConstants.KEY_BACKSPACE); keyMap.put("delete", InputConstants.KEY_DELETE);
        keyMap.put("insert", InputConstants.KEY_INSERT); keyMap.put("home", InputConstants.KEY_HOME);
        keyMap.put("end", InputConstants.KEY_END); keyMap.put("pageup", InputConstants.KEY_PAGEUP);
        keyMap.put("pagedown", InputConstants.KEY_PAGEDOWN);
        keyMap.put("up", InputConstants.KEY_UP); keyMap.put("down", InputConstants.KEY_DOWN);
        keyMap.put("left", InputConstants.KEY_LEFT); keyMap.put("right", InputConstants.KEY_RIGHT);
        keyMap.put("lshift", InputConstants.KEY_LSHIFT); keyMap.put("rshift", InputConstants.KEY_RSHIFT);
        keyMap.put("lctrl", InputConstants.KEY_LCONTROL); keyMap.put("rctrl", InputConstants.KEY_RCONTROL);
        keyMap.put("lalt", InputConstants.KEY_LALT); keyMap.put("ralt", InputConstants.KEY_RALT);

        // 功能键
        for (int i = 1; i <= 12; i++) {
            keyMap.put("f" + i, InputConstants.KEY_F1 + i - 1);
        }

        // 字母键
        for (char c = 'a'; c <= 'z'; c++) {
            keyMap.put(String.valueOf(c), InputConstants.KEY_A + c - 'a');
        }

        // 数字键
        keyMap.put("0", InputConstants.KEY_0);
        for (int i = 1; i <= 9; i++) {
            keyMap.put(String.valueOf(i), InputConstants.KEY_1 + i - 1);
        }

        return Map.copyOf(keyMap);
    }

    private static String getKeyName(int keyCode) {
        return InputConstants.Type.KEYBOARD.getOrCreate(keyCode).getDisplayName().getString();
    }

    private static void cleanupListener(String modName) {
        if (keyListeners.containsKey(modName)) {
            EventBus.getInstance().unregister(keyListeners.get(modName));
            keyListeners.remove(modName);
        }
    }
}
