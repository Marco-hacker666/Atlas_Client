package atlas.management;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class KnockbackMemory {
    private static final int SERVERS = 60;

    static final class Hits {
        final double[][] looks;
        final double[][] forces;

        Hits(double[][] looks, double[][] forces) {
            this.looks = looks;
            this.forces = forces;
        }
    }

    private final File file;
    private final Map<String, Hits> servers = new LinkedHashMap<String, Hits>();

    KnockbackMemory(File file) {
        this.file = file;
    }

    static String name(String address) {
        String key = ServerSession.keyFor(address);
        return key.equals(ServerSession.SINGLEPLAYER) ? "" : key.replaceAll("\\s+", "");
    }

    synchronized void load() {
        this.servers.clear();
        if (!this.file.isFile()) {
            return;
        }
        try {
            this.read(new String(Files.readAllBytes(this.file.toPath()), StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("[Atlas] could not read " + this.file.getName() + ": " + e.getMessage());
        }
    }

    synchronized void read(String text) {
        Map<String, List<double[]>> looks = new LinkedHashMap<String, List<double[]>>();
        Map<String, List<double[]>> forces = new LinkedHashMap<String, List<double[]>>();
        for (String line : text.split("\r?\n")) {
            String[] part = line.trim().split("\\s+");
            if (part.length != 4 || line.startsWith("#")) {
                continue;
            }
            double a;
            double b;
            try {
                a = Double.parseDouble(part[2]);
                b = Double.parseDouble(part[3]);
            } catch (NumberFormatException e) {
                continue;
            }
            boolean look = part[1].equals("look") && Math.abs(a) <= 180.0 && Math.abs(b) <= 180.0;
            boolean force = part[1].equals("force") && a >= 0.0 && a <= 4.0 && Math.abs(b) <= 4.0;
            if (!look && !force) {
                continue;
            }
            looks.computeIfAbsent(part[0], s -> new ArrayList<double[]>());
            forces.computeIfAbsent(part[0], s -> new ArrayList<double[]>());
            (look ? looks : forces).get(part[0]).add(new double[]{a, b});
        }
        for (Map.Entry<String, List<double[]>> server : looks.entrySet()) {
            this.servers.put(server.getKey(), new Hits(server.getValue().toArray(new double[0][]),
                    forces.get(server.getKey()).toArray(new double[0][])));
        }
    }

    synchronized Hits get(String server) {
        return this.servers.get(server);
    }

    synchronized void put(String server, Hits hits) {
        if (server.isEmpty() || hits.looks.length == 0 && hits.forces.length == 0) {
            return;
        }
        this.servers.remove(server);
        this.servers.put(server, hits);
        while (this.servers.size() > SERVERS) {
            this.servers.remove(this.servers.keySet().iterator().next());
        }
    }

    synchronized String text() {
        StringBuilder out = new StringBuilder("# knockback taken: look = attacker's look and the push, degrees off the line; force = across, up\n");
        for (Map.Entry<String, Hits> server : this.servers.entrySet()) {
            for (double[] hit : server.getValue().looks) {
                out.append(String.format(Locale.ROOT, "%s look %.1f %.1f\n", server.getKey(), hit[0], hit[1]));
            }
            for (double[] hit : server.getValue().forces) {
                out.append(String.format(Locale.ROOT, "%s force %.3f %.3f\n", server.getKey(), hit[0], hit[1]));
            }
        }
        return out.toString();
    }

    synchronized void save() {
        File dir = this.file.getAbsoluteFile().getParentFile();
        File temp = new File(dir, this.file.getName() + ".tmp");
        try {
            Files.createDirectories(dir.toPath());
            Files.write(temp.toPath(), this.text().getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(temp.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp.toPath(), this.file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("[Atlas] could not save " + this.file.getName() + ": " + e.getMessage());
        }
    }
}
