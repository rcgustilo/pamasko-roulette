package ph.xmasroulette.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;

import java.util.Random;

/**
 * Christmas roulette wheel. start() spins it at full speed until stop() is called,
 * then it slows down smoothly and lands on a random amount.
 */
public class WheelView extends View {

    public interface Listener {
        void onResult(int amount);
        void onStateChanged(int state);
    }

    public static final int IDLE = 0, SPINNING = 1, STOPPING = 2;

    public static final int[] AMOUNTS = {50, 100, 200, 300, 400, 500, 600, 700};

    private static final int RED = 0xFFC62828, GREEN = 0xFF1B7A3E, GOLD = 0xFFFFC928,
            DARK_RED = 0xFF8E1B1B, CREAM = 0xFFFFF8E7;
    private static final int[] SEG_COLORS = {RED, GREEN, RED, GREEN, RED, GREEN, RED, GOLD};

    private static final float MAX_SPEED = 760f;   // degrees per second at full spin
    private static final float SPIN_UP_MS = 700f;

    private final Paint seg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bulb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointer = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointerEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path tri = new Path();
    private final Random rnd = new Random();

    private float angle = 0f;          // wheel rotation, clockwise degrees
    private int state = IDLE;
    private long lastFrame, spinStart;
    private float speed;

    // stopping animation
    private long stopStart;
    private float stopFrom, stopDelta, stopDur;
    private int targetIndex;

    private int lastTickIndex = -1;
    private boolean sound = true;
    private ToneGenerator tone;
    private Listener listener;

    public WheelView(Context c) {
        super(c);
        seg.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setColor(CREAM);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        rim.setStyle(Paint.Style.STROKE);
        pointer.setColor(RED);
        pointerEdge.setStyle(Paint.Style.STROKE);
        pointerEdge.setColor(GOLD);
        pointerEdge.setStrokeJoin(Paint.Join.ROUND);
        try {
            tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 55);
        } catch (RuntimeException e) {
            tone = null;
        }
        setOnClickListener(v -> toggle());
    }

    public void setListener(Listener l) { listener = l; }
    public void setSound(boolean on) { sound = on; }
    public int getState() { return state; }

    public void toggle() {
        if (state == IDLE) start();
        else if (state == SPINNING) stop();
    }

    public void start() {
        if (state != IDLE) return;
        state = SPINNING;
        spinStart = lastFrame = SystemClock.uptimeMillis();
        speed = 0;
        notifyState();
        postInvalidateOnAnimation();
    }

    /** "Pause": slow the wheel down and land on a random amount. */
    public void stop() {
        if (state != SPINNING) return;
        float v = Math.max(speed, MAX_SPEED * 0.5f);
        float seg = 360f / AMOUNTS.length;
        targetIndex = rnd.nextInt(AMOUNTS.length);
        float jitter = (rnd.nextFloat() - 0.5f) * 0.7f;           // not always dead-centre
        float under = (targetIndex + 0.5f + jitter) * seg;       // wheel position under the pointer
        float targetMod = mod(360f - under);
        float off = mod(targetMod - mod(angle));
        float wanted = v * 4.2f / 3f;                             // ~4 s slow-down
        int turns = Math.max(1, Math.round((wanted - off) / 360f));
        stopDelta = off + 360f * turns;
        stopDur = 3f * stopDelta / v * 1000f;                     // ease-out cubic starts at speed v
        stopFrom = angle;
        stopStart = SystemClock.uptimeMillis();
        state = STOPPING;
        notifyState();
    }

    private void notifyState() {
        if (listener != null) listener.onStateChanged(state);
    }

    private static float mod(float a) {
        a %= 360f;
        return a < 0 ? a + 360f : a;
    }

    private int indexUnderPointer() {
        float seg = 360f / AMOUNTS.length;
        return ((int) (mod(360f - mod(angle)) / seg)) % AMOUNTS.length;
    }

    private void step() {
        long now = SystemClock.uptimeMillis();
        if (state == SPINNING) {
            float dt = (now - lastFrame) / 1000f;
            float ramp = Math.min(1f, (now - spinStart) / SPIN_UP_MS);
            speed = MAX_SPEED * ramp * ramp;
            angle += speed * dt;
        } else if (state == STOPPING) {
            float t = Math.min(1f, (now - stopStart) / stopDur);
            float e = 1f - (1f - t) * (1f - t) * (1f - t);
            angle = stopFrom + stopDelta * e;
            if (t >= 1f) {
                angle = mod(angle);
                state = IDLE;
                speed = 0;
                notifyState();
                if (listener != null) listener.onResult(AMOUNTS[targetIndex]);
            }
        }
        lastFrame = now;
        angle = state == IDLE ? angle : angle % 3600f;

        int idx = indexUnderPointer();
        if (idx != lastTickIndex) {
            if (lastTickIndex != -1 && state != IDLE) tick();
            lastTickIndex = idx;
        }
    }

    private void tick() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (sound && tone != null) {
            try { tone.startTone(ToneGenerator.TONE_PROP_BEEP, 18); } catch (RuntimeException ignored) { }
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        int ws = MeasureSpec.getSize(w), hs = MeasureSpec.getSize(h);
        int size = Math.min(ws, hs == 0 ? ws : hs);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (state != IDLE) step();

        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float R = Math.min(w, h) / 2f * 0.86f;
        float rimW = R * 0.09f;
        int n = AMOUNTS.length;
        float sweep = 360f / n;

        // outer rim
        rim.setColor(DARK_RED);
        rim.setStrokeWidth(rimW);
        c.drawCircle(cx, cy + R * 0.02f, R + rimW / 2f, rimShadow());
        c.drawCircle(cx, cy, R + rimW / 2f, rim);

        // blinking bulbs
        long ms = SystemClock.uptimeMillis();
        int phase = (int) (ms / (state == IDLE ? 600 : 140)) % 2;
        int bulbs = 21;
        for (int i = 0; i < bulbs; i++) {
            double a = Math.toRadians(i * 360.0 / bulbs - 90);
            float bx = cx + (float) Math.cos(a) * (R + rimW / 2f);
            float by = cy + (float) Math.sin(a) * (R + rimW / 2f);
            boolean on = (i % 2) == phase;
            bulb.setColor(on ? 0xFFFFF3B0 : 0xFFB8860B);
            c.drawCircle(bx, by, rimW * (on ? 0.28f : 0.22f), bulb);
        }

        // segments
        c.save();
        c.rotate(angle, cx, cy);
        oval.set(cx - R, cy - R, cx + R, cy + R);
        line.setStrokeWidth(Math.max(2f, R * 0.012f));
        for (int i = 0; i < n; i++) {
            float start = -90f + i * sweep;
            seg.setColor(SEG_COLORS[i % SEG_COLORS.length]);
            c.drawArc(oval, start, sweep, true, seg);
            c.drawArc(oval, start, sweep, true, line);
        }
        // labels
        for (int i = 0; i < n; i++) {
            float mid = -90f + (i + 0.5f) * sweep;
            c.save();
            c.rotate(mid + 90f, cx, cy);
            boolean gold = SEG_COLORS[i % SEG_COLORS.length] == GOLD;
            String label = "₱" + AMOUNTS[i];
            float size = R * (AMOUNTS[i] >= 1000 ? 0.15f : 0.17f);
            text.setTextSize(size);
            text.setColor(gold ? DARK_RED : Color.WHITE);
            text.setShadowLayer(gold ? 0 : size * 0.12f, 0, size * 0.05f, 0x66000000);
            c.drawText(label, cx, cy - R * 0.68f + size * 0.35f, text);
            // small tree / star decoration
            text.setShadowLayer(0, 0, 0, 0);
            text.setTextSize(R * 0.11f);
            c.drawText(i % 2 == 0 ? "★" : "❄", cx, cy - R * 0.40f, text);
            c.restore();
        }
        c.restore();

        // hub
        bulb.setColor(GOLD);
        c.drawCircle(cx, cy, R * 0.20f, bulb);
        bulb.setColor(DARK_RED);
        c.drawCircle(cx, cy, R * 0.16f, bulb);
        text.setShadowLayer(0, 0, 0, 0);
        text.setColor(GOLD);
        text.setTextSize(R * 0.085f);
        String hub = state == SPINNING ? "STOP" : state == STOPPING ? "…" : "SPIN";
        c.drawText(hub, cx, cy + R * 0.03f, text);

        // pointer at the top
        float pw = R * 0.13f, ph = R * 0.20f, top = cy - R - rimW * 0.9f;
        tri.reset();
        tri.moveTo(cx - pw, top);
        tri.lineTo(cx + pw, top);
        tri.lineTo(cx, top + ph);
        tri.close();
        pointerEdge.setStrokeWidth(R * 0.025f);
        c.drawPath(tri, pointer);
        c.drawPath(tri, pointerEdge);

        postInvalidateOnAnimation();   // keep bulbs blinking
    }

    private Paint shadow;
    private Paint rimShadow() {
        if (shadow == null) {
            shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
            shadow.setStyle(Paint.Style.STROKE);
            shadow.setColor(0x55000000);
        }
        shadow.setStrokeWidth(rim.getStrokeWidth() * 1.1f);
        return shadow;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (tone != null) tone.release();
        tone = null;
    }
}
