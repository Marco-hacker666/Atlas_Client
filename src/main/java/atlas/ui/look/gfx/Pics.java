package atlas.ui.look.gfx;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Pics {
    public interface Paint {
        void on(Art art);
    }

    public static final class Pic {
        int texture;
        int w, h;
        String stamp = "";
        volatile String wanted = "";
        volatile BufferedImage done;
        volatile String doneStamp;
        int rows;
        int next;
        int nextW, nextH;
        long usedAt;
        public float width, height, pad;

        public boolean ready() {
            return this.texture != 0;
        }

        public int id() {
            return this.texture;
        }

        public boolean current() {
            return this.stamp.equals(this.wanted);
        }
    }

    private static final int UPLOAD = 1 << 20;

    private static final long KEEP = 32L << 20;
    private static final ExecutorService PAINTER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Atlas look painter");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Atlas look worker");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    private final boolean raw;
    private final Map<String, Pic> pics = new HashMap<String, Pic>();
    private final IntBuffer buffer = BufferUtils.createIntBuffer(UPLOAD);
    private int budget;

    Pics(boolean raw) {
        this.raw = raw;
    }

    public static void later(Runnable r) {
        run(WORKER, r);
    }

    private static void run(ExecutorService on, Runnable r) {
        on.execute(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                System.err.println("[Atlas] look worker: " + t);
            }
        });
    }

    void frame() {
        this.budget = UPLOAD * 3;
    }

    Pic get(String key, String stamp, final float w, final float h, final float s, final float pad, boolean now, final Paint paint) {
        final int pw = Math.max(1, (int) Math.ceil((w + pad * 2) * s)), ph = Math.max(1, (int) Math.ceil((h + pad * 2) * s));
        final String want = stamp + '|' + pw + 'x' + ph;
        Pic pic = this.pics.get(key);
        if (pic == null) {
            this.pics.put(key, pic = new Pic());
        }
        pic.usedAt = System.currentTimeMillis();
        final Pic p = pic;
        if (!want.equals(pic.wanted)) {
            pic.wanted = want;
            Runnable job = () -> {
                if (!want.equals(p.wanted)) {
                    return;
                }
                BufferedImage image = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = image.createGraphics();
                g.scale(s, s);
                g.translate(pad, pad);
                paint.on(new Art(g, w, h));
                g.dispose();
                synchronized (p) {
                    p.done = image;
                    p.doneStamp = want;
                }
            };
            if (now) {
                job.run();
            } else {
                run(PAINTER, job);
            }
        }
        this.take(pic, now);
        pic.width = w + pad * 2;
        pic.height = h + pad * 2;
        pic.pad = pad;
        return pic;
    }

    private void take(Pic pic, boolean now) {
        BufferedImage image;
        String stamp;
        synchronized (pic) {
            image = pic.done;
            stamp = pic.doneStamp;
        }
        if (image == null) {
            return;
        }
        if (!stamp.equals(pic.wanted)) {
            pic.done = null;
            this.drop(pic.next);
            pic.next = 0;
            return;
        }
        int[] data = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        if (pic.next == 0) {
            pic.nextW = image.getWidth();
            pic.nextH = image.getHeight();
            pic.next = GL11.glGenTextures();
            pic.rows = 0;
            Gl.bind(this.raw, pic.next);
            Gl.clampEdges();
            Gl.unpackPlain();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, pic.nextW, pic.nextH, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, (IntBuffer) null);
        }
        Gl.bind(this.raw, pic.next);
        Gl.unpackPlain();
        while (pic.rows < pic.nextH && (now || this.budget > 0)) {
            int rows = Math.max(1, Math.min(pic.nextH - pic.rows, UPLOAD / pic.nextW));
            this.buffer.clear();
            this.buffer.put(data, pic.rows * pic.nextW, rows * pic.nextW);
            this.buffer.flip();
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, pic.rows, pic.nextW, rows, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, this.buffer);
            pic.rows += rows;
            this.budget -= rows * pic.nextW;
        }
        if (pic.rows >= pic.nextH) {
            this.drop(pic.texture);
            pic.texture = pic.next;
            pic.w = pic.nextW;
            pic.h = pic.nextH;
            pic.next = 0;
            pic.stamp = stamp;
            synchronized (pic) {
                if (pic.done == image) {
                    pic.done = null;
                }
            }
            this.trim(pic);
        }
    }

    private void trim(Pic keep) {
        long total = 0L;
        for (Pic p : this.pics.values()) {
            total += (long) p.w * p.h;
        }
        long now = System.currentTimeMillis();

        long most = atlas.util.render.DeviceProfile.isMobile() ? KEEP / 3 : KEEP;
        while (total > most || this.pics.size() > 260) {
            String oldest = null;
            Pic old = null;
            for (Map.Entry<String, Pic> e : this.pics.entrySet()) {
                Pic p = e.getValue();
                if (p != keep && p.next == 0 && now - p.usedAt > 1500L && (old == null || p.usedAt < old.usedAt)) {
                    old = p;
                    oldest = e.getKey();
                }
            }
            if (old == null) {
                return;
            }
            total -= (long) old.w * old.h;
            this.drop(old.texture);
            this.pics.remove(oldest);
        }
    }

    private void drop(int texture) {
        if (texture != 0) {
            if (this.raw) {
                GL11.glDeleteTextures(texture);
            } else {
                net.minecraft.client.renderer.GlStateManager.deleteTexture(texture);
            }
        }
    }

    void clear() {
        for (Iterator<Pic> it = this.pics.values().iterator(); it.hasNext(); ) {
            Pic p = it.next();
            this.drop(p.texture);
            this.drop(p.next);
            it.remove();
        }
    }
}
