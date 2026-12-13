package atlas.module.modules;

import atlas.module.Module;

import java.util.regex.Pattern;

public class AntiObfuscate extends Module {
    // The font renderer calls stripObfuscated for every string it draws or measures. String.replaceAll
    // compiled this pattern again on each call; it is compiled once here, and strings without "§k"
    // (nearly all of them) are returned straight away. The text that comes out is the same.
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
