package atlas.util;

import java.io.File;

public final class Platform {
    private static volatile Boolean android;

    private Platform() {
    }

    public static boolean isAndroid() {
        Boolean known = android;
        if (known == null) {
            String found;
            try {
                found = atlas.util.render.GlesDetect.android(System::getenv, System::getProperty, path -> new File(path).exists());
            } catch (Throwable e) {
                found = null;
            }
            known = found != null;
            android = known;
        }
        return known;
    }

    public static boolean open(File file) {
        File target = file.getAbsoluteFile();
        if (!isAndroid()) {
            try {
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().open(target);
                    return true;
                }
            } catch (Throwable ignored) {
            }
            try {
                org.lwjgl.Sys.openURL(target.toURI().toString());
                return true;
            } catch (Throwable ignored) {
            }
        }
        try {
            ChatUtil.sendFormatted("&7[&bAtlas&7] &fOpen it yourself: &7" + target.getPath() + "&r");
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean copy(String text) {
        try {
            net.minecraft.client.gui.GuiScreen.setClipboardString(text);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }
}
