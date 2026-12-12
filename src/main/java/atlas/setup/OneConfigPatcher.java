package atlas.setup;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.List;
import java.util.Locale;

// Ported from OpenSkid (GPL-3.0)

public final class OneConfigPatcher {
    private static final int KEY_O = 24;
    private static final int MAX_PATCHES = 3;
    private static final String CONFIG_DIR = "config/Atlas";

    private OneConfigPatcher() {
    }

    private static boolean listenerRegistered;
    private static File watchedGameDir;

    public static void watch(File gameDir) {
        try {
            if (listenerRegistered || gameDir == null) {
                return;
            }
            watchedGameDir = gameDir;
            atlas.event.EventManager.register(new JoinWatcher());
            listenerRegistered = true;
        } catch (Exception ignored) {
        }
    }

    public static final class JoinWatcher {
        @atlas.event.EventTarget
        public void onWorld(atlas.events.LoadWorldEvent event) {
            try {
                if (watchedGameDir != null) {
                    run(watchedGameDir, false);
                }
            } catch (Exception ignored) {
            }
        }
    }

    public static void run(File gameDir) {
        run(gameDir, true);
    }

    public static void run(File gameDir, boolean count) {
        try {
            if (gameDir == null || !isOneConfigPresent(gameDir)) {
                return;
            }
            File counter = new File(gameDir, CONFIG_DIR + "/oneconfig_patch_count");
            int launches = readCount(counter);
            if (launches >= MAX_PATCHES) {
                return;
            }
            boolean touched = patchMemory();
            File prefs = new File(gameDir, "OneConfig/Preferences.json");
            touched = patch(prefs) || touched;
            if (touched && count) {
                writeCount(counter, launches + 1);
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean patchMemory() {
        try {
            Class<?> prefsClass = Class.forName("cc.polyfrost.oneconfig.internal.config.Preferences");
            java.lang.reflect.Field bindField = prefsClass.getDeclaredField("oneConfigKeyBind");
            bindField.setAccessible(true);
            Object bind = bindField.get(null);
            if (bind == null) {
                return false;
            }
            Class<?> cursor = bind.getClass();
            java.lang.reflect.Field keysField = null;
            while (cursor != null) {
                try {
                    keysField = cursor.getDeclaredField("keyBinds");
                    break;
                } catch (NoSuchFieldException e) {
                    cursor = cursor.getSuperclass();
                }
            }
            if (keysField == null) {
                return false;
            }
            keysField.setAccessible(true);
            Object raw = keysField.get(bind);
            if (!(raw instanceof List)) {
                return false;
            }
            List<?> keys = (List<?>) raw;
            if (keys.size() == 1 && Integer.valueOf(KEY_O).equals(keys.get(0))) {
                return true;
            }
            @SuppressWarnings("unchecked")
            List<Integer> mutable = (List<Integer>) keys;
            mutable.clear();
            mutable.add(KEY_O);
            try {
                java.lang.reflect.Method getInstance = prefsClass.getDeclaredMethod("getInstance");
                getInstance.setAccessible(true);
                Object instance = getInstance.invoke(null);
                if (instance != null) {
                    java.lang.reflect.Method save = null;
                    Class<?> saveCursor = instance.getClass();
                    while (saveCursor != null) {
                        try {
                            save = saveCursor.getDeclaredMethod("save");
                            break;
                        } catch (NoSuchMethodException e) {
                            saveCursor = saveCursor.getSuperclass();
                        }
                    }
                    if (save != null) {
                        save.setAccessible(true);
                        save.invoke(instance);
                    }
                }
            } catch (Exception ignored) {
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isOneConfigPresent(File gameDir) {
        try {
            File[] files = new File(gameDir, "mods").listFiles();
            if (files != null) {
                for (File file : files) {
                    String name = file.getName().toLowerCase(Locale.ROOT);
                    if (name.contains("oneconfig") && name.endsWith(".jar")) {
                        return true;
                    }
                }
            }
            return new File(gameDir, "OneConfig").isDirectory();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean patch(File prefs) {
        try {
            JsonObject root;
            if (prefs.isFile()) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(new FileInputStream(prefs), "UTF-8"))) {
                    JsonElement parsed = new JsonParser().parse(reader);
                    root = parsed != null && parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
                } catch (Exception e) {
                    return false;
                }
            } else {
                File parent = prefs.getParentFile();
                if (parent != null) {
                    parent.mkdirs();
                }
                root = new JsonObject();
            }
            JsonElement existing = root.get("oneConfigKeyBind");
            if (existing != null && existing.isJsonObject()) {
                JsonElement binds = existing.getAsJsonObject().get("keyBinds");
                if (binds != null && binds.isJsonArray() && binds.getAsJsonArray().size() == 1
                        && binds.getAsJsonArray().get(0).getAsInt() == KEY_O) {
                    return true;
                }
            }
            JsonObject bind = new JsonObject();
            JsonArray binds = new JsonArray();
            binds.add(new com.google.gson.JsonPrimitive(KEY_O));
            bind.add("keyBinds", binds);
            root.add("oneConfigKeyBind", bind);
            File tmp = new File(prefs.getPath() + ".atlas-tmp");
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8"))) {
                writer.write(root.toString());
            }
            try {
                java.nio.file.Files.move(tmp.toPath(), prefs.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                tmp.delete();
                return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static int readCount(File counter) {
        try {
            if (!counter.isFile()) {
                return 0;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(counter), "UTF-8"))) {
                return Math.max(0, Integer.parseInt(reader.readLine().trim()));
            }
        } catch (Exception e) {
            return 0;
        }
    }

    private static void writeCount(File counter, int count) {
        try {
            File parent = counter.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(counter), "UTF-8"))) {
                writer.write(String.valueOf(count));
            }
        } catch (Exception ignored) {
        }
    }
}
