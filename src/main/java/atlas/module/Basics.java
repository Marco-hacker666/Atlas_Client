package atlas.module;

import atlas.property.Property;
import atlas.property.properties.BooleanProperty;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class Basics {
    private static final Map<String, String[]> SHOWN = new HashMap<String, String[]>();
    private static final Map<String, BooleanProperty> SWITCHES = new HashMap<String, BooleanProperty>();
    private static final Map<Property<?>, Rest> RESTS = new IdentityHashMap<Property<?>, Rest>();

    static {
        SHOWN.put("KillAura", new String[]{"engine", "all-settings", "Rotations", "CPS Mode", "MinCPS", "MaxCPS", "AttackRange", "SwingRange", "FOV",
                "auto-block", "AutoBlockRequirePress", "Mode", "Sort", "MoveFix", "Players", "Teams", "BotCheck", "ThroughWalls", "RequirePress",
                "WeaponsOnly", "ShowTarget"});
        SHOWN.put("KillAuraLB", new String[]{"MinCPS", "MaxCPS", "RangeIncrease", "ThroughWallsRange", "TargetFOV", "Priority", "Players", "Teams",
                "BotCheck", "AngleSmooth", "HorizontalTurnSpeed*", "VerticalTurnSpeed*", "MovementCorrection", "ThroughWalls", "Require-Click",
                "Require-Weapon", "Criticals", "KeepSprint", "AutoBlocking", "BlockMode", "RangeIndicator", "TargetRender"});
    }

    private Basics() {
    }

    public static void switchedBy(BooleanProperty all, String... modules) {
        for (String module : modules) {
            SWITCHES.put(module, all);
        }
    }

    static void limit(String module, List<Property<?>> properties) {
        BooleanProperty all = SWITCHES.get(module);
        String[] shown = SHOWN.get(module);
        if (all == null || shown == null) {
            return;
        }
        for (Property<?> property : properties) {
            if (property != all && !matches(shown, property.getName())) {
                Rest rest = new Rest(property, all);
                RESTS.put(property, rest);
                property.alsoWhen(rest);
            }
        }
    }

    public static void reveal(Property<?> property) {
        Rest rest = RESTS.get(property);
        if (rest != null) {
            rest.changed = true;
        }
    }

    static boolean matches(String[] patterns, String name) {
        String key = ModuleDocs.norm(name);
        for (String pattern : patterns) {
            String wanted = ModuleDocs.norm(pattern);
            if (wanted.endsWith("*") ? key.startsWith(wanted.substring(0, wanted.length() - 1)) : key.equals(wanted)) {
                return true;
            }
        }
        return false;
    }

    private static final class Rest implements BooleanSupplier {
        private final Property<?> property;
        private final BooleanProperty all;
        private boolean changed;

        Rest(Property<?> property, BooleanProperty all) {
            this.property = property;
            this.all = all;
        }

        @Override
        public boolean getAsBoolean() {
            this.changed |= this.property.isChanged();
            return this.changed || this.all.getValue();
        }
    }
}
