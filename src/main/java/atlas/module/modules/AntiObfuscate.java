package atlas.module.modules;

import atlas.module.Module;

import java.util.regex.Pattern;

public class AntiObfuscate extends Module {
    private static final Pattern OBFUSCATED = Pattern.compile("§k", Pattern.LITERAL);

    public AntiObfuscate() {
        super("AntiObfuscate", false, true);
    }

    public String stripObfuscated(String input) {
        if (input == null) {
            return null;
        }
        if (input.indexOf("§k") < 0) {
            return input;
        }
        return OBFUSCATED.matcher(input).replaceAll("");
    }
}
