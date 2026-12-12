package atlas.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public final class ConfigFiles {
    static final String LAST_PROFILE = "last-profile.txt";

    private ConfigFiles() {
    }

    public static boolean validName(String name) {
        return name != null && !name.isEmpty() && name.length() <= 64 && !name.contains("..")
                && !name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}].*") && !name.startsWith(".") && !name.endsWith(".")
                && !name.endsWith(" ") && !name.matches("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?");
    }

    public static Integer keyOf(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive p = element.getAsJsonPrimitive();
        if (p.isBoolean()) {
            return null;
        }
        try {
            if (p.isNumber()) {
                double d = p.getAsDouble();
                if (d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
                    return null;
                }
                return (int) d;
            }
            return Integer.parseInt(p.getAsString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static File keepCorrupt(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        File copy = new File(file.getParentFile(), file.getName() + ".corrupt");
        try {
            Files.copy(file.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return copy;
        } catch (IOException e) {
            return null;
        }
    }

    public static String readLast(File dir) {
        File f = new File(dir, LAST_PROFILE);
        if (!f.isFile()) {
            return null;
        }
        try {
            String name = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).replaceAll("[\\r\\n]+$", "");
            return validName(name) ? name : null;
        } catch (IOException e) {
            return null;
        }
    }

    public static void writeLast(File dir, String name) {
        if (!validName(name)) {
            return;
        }
        File f = new File(dir, LAST_PROFILE);
        File tmp = new File(dir, LAST_PROFILE + ".tmp");
        try {
            dir.mkdirs();
            Files.write(tmp.toPath(), name.getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            tmp.delete();
        }
    }

    public static String startupProfile(File dir) {
        String last = readLast(dir);
        if (last != null && new File(dir, last + ".json").isFile()) {
            return last;
        }
        return "default";
    }
}
