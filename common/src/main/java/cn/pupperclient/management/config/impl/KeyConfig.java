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

import cn.pupperclient.PupperClient;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import cn.pupperclient.management.config.Config;
import cn.pupperclient.management.config.ConfigType;
import cn.pupperclient.management.mod.Mod;
import cn.pupperclient.management.mod.ModManager;
import cn.pupperclient.management.mod.ModNames;

public class KeyConfig extends Config {

    public KeyConfig() {
        super(ConfigType.KEY);
    }

    @Override
    public void onLoad() {
        if (jsonObject == null) {
            jsonObject = new JsonObject();
            PupperClient.LOGGER.info("Created new key config");
            return;
        }

        ModManager modManager = PupperClient.getInstance().getModManager();
        if (modManager == null) {
            PupperClient.LOGGER.warn("ModManager is not initialized, cannot load keybinds");
            return;
        }

        try {
            int loadedCount = 0;

            if (jsonObject.has("modKeybinds")) {
                JsonObject modKeybinds = jsonObject.getAsJsonObject("modKeybinds");

                for (java.util.Map.Entry<String, ?> entry : modKeybinds.entrySet()) {
                    String savedKey = entry.getKey();

                    try {
                        if (modKeybinds.has(savedKey) && modKeybinds.get(savedKey).isJsonPrimitive()) {
                            int keyCode = readKey(modKeybinds.getAsJsonPrimitive(savedKey));
                            if (keyCode == 0) continue;

                            // Older builds saved the translated display name; resolve it so an
                            // existing installation keeps its keybinds through the migration.
                            Mod mod = ModNames.resolve(modManager, savedKey);
                            if (mod != null) {
                                mod.setKeybind(keyCode);
                                loadedCount++;
                                PupperClient.LOGGER.debug("Loaded keybind for {}: keycode {}", savedKey, keyCode);
                            } else {
                                PupperClient.LOGGER.warn("Mod not found for keybind: {}", savedKey);
                            }
                        }
                    } catch (Exception e) {
                        PupperClient.LOGGER.error("Error loading keybind for {}: {}", savedKey, e.getMessage());
                    }
                }
            }

            PupperClient.LOGGER.info("Successfully loaded {} mod keybinds", loadedCount);

        } catch (Exception e) {
            PupperClient.LOGGER.error("Failed to load keybinds from config", e);
            jsonObject = new JsonObject();
        }
    }

    @Override
    public void onSave() {
        ModManager modManager = PupperClient.getInstance().getModManager();
        if (modManager == null) {
            PupperClient.LOGGER.warn("ModManager is not initialized, cannot save keybinds");
            return;
        }

        try {
            JsonObject modKeybinds = new JsonObject();
            int savedCount = 0;

            for (Mod mod : modManager.getMods()) {
                try {
                    if (mod.getKeybind() != 0) {
                        modKeybinds.addProperty(ModNames.configKey(mod),
                            InputConstants.Type.KEYBOARD.getOrCreate(mod.getKeybind()).getName());
                        savedCount++;
                    }
                } catch (Exception e) {
                    PupperClient.LOGGER.error("Error saving keybind for mod {}: {}", mod.getName(), e.getMessage());
                }
            }

            jsonObject = new JsonObject();

            if (!modKeybinds.isEmpty()) {
                jsonObject.add("modKeybinds", modKeybinds);
            }

            jsonObject.addProperty("configVersion", "1.2");
            jsonObject.addProperty("lastSaved", System.currentTimeMillis());
            jsonObject.addProperty("totalModKeybinds", savedCount);

            PupperClient.LOGGER.info("Successfully saved {} mod keybinds", savedCount);

        } catch (Exception e) {
            PupperClient.LOGGER.error("Failed to save keybinds to config", e);
        }
    }

    public void resetAllKeybinds() {
        ModManager modManager = PupperClient.getInstance().getModManager();
        if (modManager != null) {
            int resetCount = 0;
            for (Mod mod : modManager.getMods()) {
                if (mod.getKeybind() != 0) {
                    mod.setKeybind(0);
                    resetCount++;
                }
            }
            PupperClient.LOGGER.info("Reset {} keybinds", resetCount);
        }
    }

    public String exportKeybindsAsText() {
        ModManager modManager = PupperClient.getInstance().getModManager();
        if (modManager == null) return "ModManager not available";

        StringBuilder sb = new StringBuilder();
        sb.append("=== Jasmine Client Keybind Configuration ===\n");
        sb.append("Generated: ").append(new java.util.Date()).append("\n\n");

        // 模组按键
        sb.append("MOD KEYBINDS:\n");
        sb.append("-------------\n");

        long modsWithKeybinds = modManager.getMods().stream()
            .filter(mod -> mod.getKeybind() != 0)
            .sorted((m1, m2) -> m1.getName().compareToIgnoreCase(m2.getName()))
            .peek(mod -> {
                String keyName = getKeyName(mod.getKeybind());
                sb.append(String.format("%-30s: %s (Keycode: %d)\n",
                    mod.getName(), keyName, mod.getKeybind()));
            })
            .count();

        if (modsWithKeybinds == 0) {
            sb.append("No keybinds configured\n");
        }

        return sb.toString();
    }

    private static int readKey(JsonPrimitive stored) {
        if (stored.isNumber()) {
            int legacy = stored.getAsInt();
            int mapped = LegacyInput.keyboard(legacy);
            if (mapped == 0 && legacy != 0) {
                PupperClient.LOGGER.warn("Legacy command keybind {} must be rebound for SDL", legacy);
            }
            return mapped;
        }
        InputConstants.Key key = InputConstants.getKey(stored.getAsString());
        if (key.getType() != InputConstants.Type.KEYBOARD) throw new IllegalArgumentException("Expected a keyboard binding");
        return key.getValue();
    }

    private String getKeyName(int keyCode) {
        return InputConstants.Type.KEYBOARD.getOrCreate(keyCode).getDisplayName().getString();
    }
}
