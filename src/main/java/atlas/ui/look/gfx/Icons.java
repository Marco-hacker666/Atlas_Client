package atlas.ui.look.gfx;

import java.awt.geom.Path2D;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class Icons {
    public static final class Icon {
        final String id;
        final Path2D[] parts = new Path2D[4];
        final Sheet.Region[][] recent = new Sheet.Region[4][8];

        Icon(String id) {
            this.id = id;
        }
    }

    static final String PARTS = "sfmx";
    final float stroke;
    final float accentStroke;
    private final Map<String, Icon> icons = new HashMap<String, Icon>();

    public Icons(String file, float stroke, float accentStroke) {
        this.stroke = stroke;
        this.accentStroke = accentStroke;
        try (InputStream in = Icons.class.getResourceAsStream("/assets/atlas/look/" + file);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line = r.readLine(); line != null; line = r.readLine()) {
                String[] q = line.split(" ", 3);
                if (q.length == 3 && PARTS.contains(q[1])) {
                    Icon icon = this.icons.get(q[0]);
                    if (icon == null) {
                        this.icons.put(q[0], icon = new Icon(file + ":" + q[0]));
                    }
                    icon.parts[PARTS.indexOf(q[1])] = Paths.parse(q[2]);
                }
            }
        } catch (Exception e) {
            System.err.println("[Atlas] icons " + file + ": " + e);
        }
    }

    public Icon get(String name) {
        Icon icon = this.icons.get(name);
        return icon != null ? icon : this.icons.get("info");
    }

    public java.util.Set<String> names() {
        return this.icons.keySet();
    }
}
