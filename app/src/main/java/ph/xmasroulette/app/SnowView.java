package ph.xmasroulette.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Night-sky background with falling snow, plus a confetti burst for wins. */
public class SnowView extends View {

    private static class P {
        float x, y, vx, vy, r, spin, rot;
        int color;
        boolean confetti;
    }

    private static final int[] CONFETTI = {0xFFFFC928, 0xFFC62828, 0xFF2EBD5F, 0xFFFFFFFF, 0xFF4FC3F7};

    private final List<P> flakes = new ArrayList<>();
    private final List<P> confetti = new ArrayList<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bg = new Paint();
    private final Random rnd = new Random();
    private long last;

    public SnowView(Context c) {
        super(c);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        bg.setShader(new LinearGradient(0, 0, 0, h, 0xFF0B2E1F, 0xFF071A2E, Shader.TileMode.CLAMP));
        flakes.clear();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < 70; i++) {
            P f = new P();
            f.x = rnd.nextFloat() * w;
            f.y = rnd.nextFloat() * h;
            f.r = (1.2f + rnd.nextFloat() * 2.6f) * d;
            f.vy = (18 + rnd.nextFloat() * 40) * d;
            f.vx = (rnd.nextFloat() - 0.5f) * 14 * d;
            f.color = 0xCCFFFFFF;
            flakes.add(f);
        }
    }

    public void burst() {
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        for (int i = 0; i < 140; i++) {
            P f = new P();
            f.confetti = true;
            f.x = w / 2f + (rnd.nextFloat() - 0.5f) * w * 0.3f;
            f.y = getHeight() * 0.35f;
            double a = Math.toRadians(-90 + (rnd.nextFloat() - 0.5f) * 140);
            float sp = (250 + rnd.nextFloat() * 450) * d;
            f.vx = (float) Math.cos(a) * sp;
            f.vy = (float) Math.sin(a) * sp;
            f.r = (3 + rnd.nextFloat() * 4) * d;
            f.spin = (rnd.nextFloat() - 0.5f) * 720;
            f.color = CONFETTI[rnd.nextInt(CONFETTI.length)];
            confetti.add(f);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? 0 : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        int w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density;

        c.drawRect(0, 0, w, h, bg);

        for (P f : flakes) {
            f.y += f.vy * dt;
            f.x += f.vx * dt;
            if (f.y > h + 10) { f.y = -10; f.x = rnd.nextFloat() * w; }
            if (f.x < -10) f.x = w + 10;
            if (f.x > w + 10) f.x = -10;
            p.setColor(f.color);
            c.drawCircle(f.x, f.y, f.r, p);
        }

        Iterator<P> it = confetti.iterator();
        while (it.hasNext()) {
            P f = it.next();
            f.vy += 900 * d * dt;           // gravity
            f.vx *= (1 - 1.2f * dt);         // air drag
            f.x += f.vx * dt;
            f.y += f.vy * dt;
            f.rot += f.spin * dt;
            if (f.y > h + 20) { it.remove(); continue; }
            p.setColor(f.color);
            c.save();
            c.rotate(f.rot, f.x, f.y);
            c.drawRect(f.x - f.r, f.y - f.r * 0.5f, f.x + f.r, f.y + f.r * 0.5f, p);
            c.restore();
        }
        postInvalidateOnAnimation();
    }
}
