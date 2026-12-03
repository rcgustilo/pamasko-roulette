package ph.xmasroulette.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Christmas "pamasko" roulette: spin, tap STOP, and the wheel lands on a prize or Try Again.
 * Once a ₱1000 or ₱500 slot is won it is taken off the wheel; Reset puts the full wheel back.
 */
public class MainActivity extends Activity implements WheelView.Listener {

    private static final int GOLD = 0xFFFFC928, RED = 0xFFC62828, GREEN = 0xFF1B7A3E, CREAM = 0xFFFFF8E7;

    private WheelView wheel;
    private SnowView snow;
    private Button spinBtn, soundBtn;
    private EditText nameBox;
    private TextView resultTv, statsTv, prizesTv;
    private LinearLayout historyRow;
    private SharedPreferences prefs;
    private JSONArray history;
    private boolean sound;
    private float dp;
    private String spinnerName = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences("pamasko", MODE_PRIVATE);
        sound = prefs.getBoolean("sound", true);
        try {
            history = new JSONArray(prefs.getString("history", "[]"));
        } catch (Exception e) {
            history = new JSONArray();
        }

        FrameLayout root = new FrameLayout(this);
        snow = new SnowView(this);
        root.addView(snow, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setFitsSystemWindows(true);
        col.setPadding(px(16), px(12), px(16), px(12));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        TextView title = tv("🎄 Pamasko Roulette 🎁", 26, GOLD, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        TextView sub = tv("Tap SPIN, then STOP to reveal your aguinaldo!", 14, 0xCCFFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, px(2), 0, px(10));
        col.addView(sub);

        nameBox = new EditText(this);
        nameBox.setHint("Who's spinning? (optional)");
        nameBox.setHintTextColor(0x88FFFFFF);
        nameBox.setTextColor(Color.WHITE);
        nameBox.setSingleLine(true);
        nameBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nameBox.setGravity(Gravity.CENTER);
        nameBox.setBackground(round(0x33FFFFFF, 24, 0x55FFC928));
        nameBox.setPadding(px(14), px(8), px(14), px(8));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.setMargins(px(24), 0, px(24), px(6));
        col.addView(nameBox, nlp);

        FrameLayout wheelBox = new FrameLayout(this);
        wheel = new WheelView(this);
        wheel.setListener(this);
        wheel.setSound(sound);
        wheel.setSlots(loadSlots());
        FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        wheelBox.addView(wheel, wlp);
        col.addView(wheelBox, new LinearLayout.LayoutParams(-1, 0, 1));

        prizesTv = tv("", 13, CREAM, false);
        prizesTv.setGravity(Gravity.CENTER);
        prizesTv.setPadding(0, px(4), 0, 0);
        col.addView(prizesTv, new LinearLayout.LayoutParams(-1, -2));

        resultTv = tv(" ", 30, GOLD, true);
        resultTv.setGravity(Gravity.CENTER);
        col.addView(resultTv, new LinearLayout.LayoutParams(-1, -2));

        spinBtn = new Button(this);
        spinBtn.setTextSize(22);
        spinBtn.setTypeface(Typeface.DEFAULT_BOLD);
        spinBtn.setAllCaps(true);
        spinBtn.setOnClickListener(v -> {
            hideKeyboard();
            wheel.toggle();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, px(62));
        blp.setMargins(px(24), px(6), px(24), px(8));
        col.addView(spinBtn, blp);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        statsTv = tv("", 14, CREAM, true);
        bar.addView(statsTv, new LinearLayout.LayoutParams(0, -2, 1));
        soundBtn = smallBtn("");
        soundBtn.setOnClickListener(v -> {
            sound = !sound;
            wheel.setSound(sound);
            prefs.edit().putBoolean("sound", sound).apply();
            refreshSound();
        });
        bar.addView(soundBtn);
        Button reset = smallBtn("↺ Reset");
        reset.setOnClickListener(v -> {
            if (wheel.getState() != WheelView.IDLE) return;
            new AlertDialog.Builder(this)
                    .setTitle("Reset the roulette?")
                    .setMessage("Puts ₱1000 and both ₱500 back on the wheel and clears the giving list.")
                    .setPositiveButton("Reset all", (d, w) -> {
                        resetWheel();
                        history = new JSONArray();
                        save();
                        refreshHistory();
                    })
                    .setNeutralButton("Wheel only", (d, w) -> resetWheel())
                    .setNegativeButton("Cancel", null)
                    .show();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, -2);
        rlp.leftMargin = px(6);
        bar.addView(reset, rlp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        historyRow = new LinearLayout(this);
        historyRow.setPadding(0, px(6), 0, 0);
        hs.addView(historyRow);
        col.addView(hs, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        onStateChanged(WheelView.IDLE);
        refreshSound();
        refreshHistory();
        refreshPrizes();
    }

    // ---- wheel callbacks ----

    @Override
    public void onStateChanged(int state) {
        if (state == WheelView.SPINNING) {
            spinnerName = nameBox.getText().toString().trim();
            resultTv.setText("🎅 Spinning…");
            spinBtn.setText("⏸  STOP");
            spinBtn.setEnabled(true);
            spinBtn.setBackground(round(RED, 31, GOLD));
            spinBtn.setTextColor(Color.WHITE);
        } else if (state == WheelView.STOPPING) {
            resultTv.setText("✨ Slowing down…");
            spinBtn.setText("…");
            spinBtn.setEnabled(false);
            spinBtn.setBackground(round(0xFF555555, 31, 0xFF888888));
        } else {
            spinBtn.setText("▶  SPIN");
            spinBtn.setEnabled(true);
            spinBtn.setBackground(round(GREEN, 31, GOLD));
            spinBtn.setTextColor(Color.WHITE);
        }
    }

    @Override
    public void onResult(int amount, int index) {
        if (amount == WheelView.TRY_AGAIN) {
            resultTv.setText("🙂 Try again!");
            String who = spinnerName.isEmpty() ? "" : ", " + spinnerName;
            new AlertDialog.Builder(this)
                    .setTitle("🎄 Try again!")
                    .setMessage("Sayang" + who + "! Spin again for your aguinaldo.")
                    .setPositiveButton("OK", null)
                    .show();
            return;   // keep the name so the same person can spin again
        }
        String money = peso(amount);
        resultTv.setText("🎁 " + money);
        snow.burst();

        try {
            JSONObject o = new JSONObject();
            o.put("n", spinnerName);
            o.put("a", amount);
            history.put(o);
        } catch (Exception ignored) { }
        save();
        refreshHistory();

        String who = spinnerName.isEmpty() ? "" : ", " + spinnerName;
        String headline = amount >= 1000 ? "🎉 JACKPOT! " + money + " 🎉"
                : amount >= 300 ? "🌟 " + money + "!" : "🎁 " + money;
        boolean bigPrize = amount >= 500;
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(headline)
                .setMessage("Maligayang Pasko" + who + "! 🎄\nYour aguinaldo is " + money + "."
                        + (bigPrize ? "\n\nThis " + money + " will now be taken off the wheel." : ""))
                .setPositiveButton("Salamat!", null)
                .create();
        if (bigPrize) {
            // remove the won slot after the dialog closes, so the wheel doesn't jump under the pointer
            dlg.setOnDismissListener(d -> {
                wheel.removeSlot(index);
                saveSlots();
                refreshPrizes();
            });
        }
        dlg.show();
        nameBox.setText("");
    }

    // ---- helpers ----

    private void refreshHistory() {
        historyRow.removeAllViews();
        int total = 0;
        for (int i = history.length() - 1; i >= 0; i--) {
            JSONObject o = history.optJSONObject(i);
            if (o == null) continue;
            int a = o.optInt("a");
            total += a;
            String n = o.optString("n", "");
            TextView chip = tv((n.isEmpty() ? "#" + (i + 1) : n) + "  " + peso(a), 13,
                    a >= 1000 ? 0xFF8E1B1B : Color.WHITE, true);
            chip.setBackground(round(a >= 1000 ? GOLD : 0x44FFFFFF, 14, 0));
            chip.setPadding(px(10), px(5), px(10), px(5));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = px(6);
            historyRow.addView(chip, lp);
        }
        statsTv.setText("Spins: " + history.length() + "   Total: " + peso(total));
    }

    private void resetWheel() {
        wheel.resetSlots();
        saveSlots();
        refreshPrizes();
        resultTv.setText(" ");
    }

    private void refreshPrizes() {
        int k1000 = 0, k500 = 0;
        for (int v : wheel.getSlots()) {
            if (v == 1000) k1000++;
            else if (v == 500) k500++;
        }
        prizesTv.setText("Still on the wheel:  ₱1000 × " + k1000 + "   ₱500 × " + k500);
    }

    private int[] loadSlots() {
        try {
            JSONArray a = new JSONArray(prefs.getString("slots", ""));
            int[] s = new int[a.length()];
            for (int i = 0; i < s.length; i++) s[i] = a.getInt(i);
            return s.length >= 2 ? s : WheelView.FULL_WHEEL;
        } catch (Exception e) {
            return WheelView.FULL_WHEEL;
        }
    }

    private void saveSlots() {
        JSONArray a = new JSONArray();
        for (int v : wheel.getSlots()) a.put(v);
        prefs.edit().putString("slots", a.toString()).apply();
    }

    private void refreshSound() {
        soundBtn.setText(sound ? "🔊" : "🔇");
    }

    private void save() {
        prefs.edit().putString("history", history.toString()).apply();
    }

    private void hideKeyboard() {
        InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(nameBox.getWindowToken(), 0);
        nameBox.clearFocus();
    }

    private static String peso(int v) {
        return "₱" + NumberFormat.getIntegerInstance(Locale.US).format(v);
    }

    private Button smallBtn(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(Color.WHITE);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(px(14), px(6), px(14), px(6));
        b.setBackground(round(0x33FFFFFF, 18, 0));
        return b;
    }

    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable round(int fill, int radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(px(radiusDp));
        if (stroke != 0) g.setStroke(px(2), stroke);
        return g;
    }

    private int px(float v) {
        return Math.round(v * dp);
    }
}
