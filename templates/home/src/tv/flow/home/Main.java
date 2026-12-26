package tv.flow.home;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** A quiet Home screen: a painted landscape, the time, your apps, Inputs and Settings. Hold OK on an app to move it. */
public class Main extends Activity {
    static final int WHITE = Color.WHITE, SOFT = 0xffd9cfee, GLASS = 0x33241d3d;
    static final String HIDE = "hide ";
    LinearLayout page;
    SharedPreferences saved;
    String view = "home", shape = "", painted = "", moving;
    Weather weather;
    Lake lake;
    int swallow, count;
    String happening = "";
    final Handler hand = new Handler(Looper.getMainLooper());
    final ContentObserver watcher = new ContentObserver(hand) {
        @Override public void onChange(boolean self) {
            take();
            stir();
            draw(true);
            scene();
        }
    };
    final Runnable minute = new Runnable() {
        @Override public void run() {
            scene();
            hand.postDelayed(this, 60000);
        }
    };
    // Everything that can be changed on the TV: key, title, then value and name pairs. The first value is the usual one.
    static final String[][] CHOICES = {
        {"season", "Season", "auto", "Today's", "winter", "Winter", "spring", "Spring", "summer", "Summer", "autumn", "Autumn"},
        {"time", "Time of day", "auto", "Now", "dawn", "Dawn", "day", "Day", "dusk", "Dusk", "night", "Night"},
        {"event", "Happening", "auto", "Hourly", "geese", "Geese", "lanterns", "Lanterns", "whale", "Whale", "koi", "Koi", "starlings", "Starlings", "balloons", "Balloons", "butterflies", "Butterflies", "dragon", "Dragon", "jellyfish", "Jellyfish", "lotus", "Lotus"},
        {"motion", "Movement", "on", "On", "off", "Off"},
        {"accent", "Highlight", "auto", "Seasonal", "gold", "Gold", "lilac", "Lilac", "rose", "Rose", "mint", "Mint", "ice", "Ice"},
        {"across", "Apps in a row", "10", "10", "5", "5", "6", "6", "7", "7", "8", "8", "9", "9"},
        {"rows", "Rows of apps", "1", "1", "2", "2"},
        {"names", "App names", "chosen", "Chosen app", "all", "All", "none", "None"},
        {"clock", "Clock", "large", "Large", "small", "Small", "none", "Off"},
        {"rest", "Hide apps", "3", "After 3 minutes", "10", "After 10", "never", "Never"}};

    static class Tile {
        String id, name;
        Drawable art;
        boolean banner;
        Intent open;
    }

    int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        saved = getSharedPreferences("home", MODE_PRIVATE);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setClipToPadding(false);
        page.setPadding(dp(48), dp(30), dp(48), 0);
        weather = new Weather(this);
        FrameLayout all = new FrameLayout(this);
        lake = new Lake(this);
        all.addView(lake);
        all.addView(weather);
        all.addView(page);
        setContentView(all);
        getContentResolver().registerContentObserver(Settings.Global.getUriFor("tvflow_home"), false, watcher);
        take();
    }

    @Override protected void onDestroy() {
        getContentResolver().unregisterContentObserver(watcher);
        super.onDestroy();
    }

    @Override protected void onPause() {
        super.onPause();
        weather.wake(false);
        lake.wake(false);
        lake.onPause();
        hand.removeCallbacks(minute);
        hand.removeCallbacks(rest);
    }

    String get(String key) {
        for (String[] c : CHOICES) if (c[0].equals(key)) {
            String now = saved.getString(key, c[2]);
            for (int i = 2; i < c.length; i += 2) if (c[i].equals(now)) return now;
            return c[2];
        }
        return saved.getString(key, "");
    }

    /** Takes in what the computer sent. Each setting carries a number that goes up, so the newest choice wins, wherever it was made. */
    void take() {
        JSONObject sent = config();
        SharedPreferences.Editor edit = saved.edit();
        for (Iterator<String> keys = sent.keys(); keys.hasNext();) {
            String key = keys.next();
            JSONArray pair = sent.optJSONArray(key);
            if (pair == null || pair.optLong(1) <= saved.getLong("at " + key, 0)) continue;
            edit.putString(key, pair.optString(0)).putLong("at " + key, pair.optLong(1));
            if (key.equals("hide")) for (String old : saved.getAll().keySet()) if (old.startsWith(HIDE)) edit.remove(old);
        }
        edit.commit();
    }

    JSONArray list(String key) {
        try {
            return new JSONArray(saved.getString(key, "[]"));
        } catch (Exception none) {
            return new JSONArray();
        }
    }

    String season() {
        return get("season").equals("auto") ? Scene.now(Calendar.getInstance(), get("south").equals("yes")) : get("season");
    }

    int accent() {
        int[] seasonal = {0xfff3d9a0, 0xffffc2d6, 0xffffe08a, 0xffffbe7d};
        switch (get("accent")) {
            case "gold": return 0xfff0d59c;
            case "lilac": return 0xffd3bdfa;
            case "rose": return 0xffffb9cd;
            case "mint": return 0xffa9ecce;
            case "ice": return 0xffbfe4ff;
            default: return seasonal[Scene.index(season())];
        }
    }

    /** Paints a new picture when the day, season or light has changed. */
    void scene() {
        Calendar now = Calendar.getInstance();
        float hour = now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 10 / 6f;
        String season = season();
        Scene probe = new Scene(1, 1, 1, season, 0, now);
        switch (get("time")) {
            case "dawn": hour = probe.rise + .5f; break;
            case "day": hour = 11; break;
            case "dusk": hour = probe.set - .35f; break;
            case "night": hour = 23; break;
        }
        long seed = now.get(Calendar.YEAR) * 400L + now.get(Calendar.DAY_OF_YEAR);
        try {
            seed = Long.parseLong(get("landscape"));
        } catch (NumberFormatException daily) { }
        weather.moving = lake.moving = get("motion").equals("on");
        String event = get("event") + get("skip");
        if (!event.equals(happening)) {
            happening = event;
            lake.events.since = System.currentTimeMillis() - (get("skip").isEmpty() ? 0 : Long.parseLong(get("skip")) * 1000);
            lake.events.wanted = get("event");
        }
        lake.events.ahead = saved.getInt("ahead", 0);
        weather.wake(true);
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        String want = season + hour + " " + seed + now.get(Calendar.DAY_OF_YEAR);
        if (want.equals(painted)) return;
        painted = want;
        Scene next = new Scene(w, h, seed, season, hour, now);
        new Thread(() -> {
            next.paint();
            hand.post(() -> { if (want.equals(painted)) { lake.show(next); weather.show(next); } });
        }).start();
    }

    /** Moves on to the next event. The hour then goes on from there; if one event was chosen, the one after it is chosen. */
    void next() {
        if (get("event").equals("auto")) {
            int ahead = saved.getInt("ahead", 0) + 1;
            saved.edit().putInt("ahead", ahead).apply();
            lake.events.since = System.currentTimeMillis();
            lake.events.ahead = ahead;
        } else {
            int at = java.util.Arrays.asList(Show.ALL).indexOf(get("event"));
            put("event", Show.ALL[(at + 1) % Show.ALL.length]);
        }
        View now = page.findViewWithTag("happening");
        if (now != null) ((TextView) now).setText(happeningNow());
        View again = page.findViewWithTag("next");
        if (again != null) again.requestFocus();
    }

    String happeningNow() {
        String due = lake.events.due();
        for (String[] c : CHOICES) if (c[0].equals("event")) for (int i = 2; i < c.length; i += 2) if (c[i].equals(due)) return c[i + 1];
        return "";
    }

    /** The corner of Customize: a quiet button. While it is chosen the page steps back, so the event can be seen. */
    View corner() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView b = (TextView) button("Next event  \u203a", this::next);
        b.setTag("next");
        b.setTextColor(SOFT);
        b.setBackground(shape(0x14ffffff, 24, 0));
        ((LinearLayout.LayoutParams) b.getLayoutParams()).leftMargin = 0;
        b.setOnFocusChangeListener((v, on) -> {
            b.setBackground(shape(on ? 0x40ffffff : 0x14ffffff, 24, 0));
            b.setTextColor(on ? WHITE : SOFT);
            page.setBackgroundColor(on ? 0x200d0b22 : 0xa60d0b22);
            page.getChildAt(page.getChildCount() - 1).animate().alpha(on ? 0 : 1).setDuration(300).start();
        });
        row.addView(b);
        TextView now = text(happeningNow(), 12, SOFT);
        now.setTag("happening");
        now.setPadding(dp(10), 0, 0, 0);
        row.addView(now);
        return row;
    }

    @Override protected void onResume() {
        super.onResume();
        lake.onResume();
        lake.wake(true);
        stir();
        take();
        draw(false);
        hand.removeCallbacks(minute);
        minute.run();
    }

    /** The apps step aside when nobody is choosing. The first press brings them back, and does nothing else. */
    final Runnable rest = () -> { if (view.equals("home") && moving == null) page.animate().alpha(0).setDuration(2500).start(); };

    boolean stir() {
        boolean away = page.getAlpha() < .5f;
        page.animate().cancel();
        if (page.getAlpha() < 1) page.animate().alpha(1).setDuration(350).start();
        hand.removeCallbacks(rest);
        if (!get("rest").equals("never")) hand.postDelayed(rest, Integer.parseInt(get("rest")) * 60000L);
        return away;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && stir()) {
            swallow = e.getKeyCode();
            return true;
        }
        if (e.getKeyCode() == swallow) {
            if (e.getAction() == KeyEvent.ACTION_UP) swallow = 0;
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override protected void onNewIntent(Intent intent) {  // The Home button, pressed on Home.
        view = "home";
        moving = null;
        draw(false);
    }

    @Override public void onBackPressed() {
        if (moving != null) drop();
        else if (!view.equals("home")) {
            view = "home";
            draw(false);
        }
    }

    /** What ./tvflow home sent: {key: [value, number]}. Only adb can write it. */
    JSONObject config() {
        try {
            return new JSONObject(Settings.Global.getString(getContentResolver(), "tvflow_home"));
        } catch (Exception none) {
            return new JSONObject();
        }
    }

    static List<String> words(JSONArray from) {
        List<String> all = new ArrayList<>();
        for (int i = 0; from != null && i < from.length(); i++) all.add(from.optString(i));
        return all;
    }

    boolean hidden(String id, List<String> hide) {
        return saved.contains(HIDE + id) ? saved.getBoolean(HIDE + id, false) : hide.contains(id);
    }

    List<Tile> tiles() {
        PackageManager pm = getPackageManager();
        List<Tile> all = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo found : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            ActivityInfo a = found.activityInfo;
            if (a.packageName.equals(getPackageName()) || !seen.add(a.packageName)) continue;
            Tile t = new Tile();
            t.id = a.packageName;
            t.name = String.valueOf(found.loadLabel(pm));
            t.art = a.loadBanner(pm);
            t.banner = t.art != null;
            if (!t.banner) t.art = found.loadIcon(pm);
            t.open = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setComponent(new ComponentName(a.packageName, a.name));
            all.add(t);
        }
        JSONArray links = list("links");
        for (int i = 0; links != null && i < links.length(); i++) {
            JSONObject link = links.optJSONObject(i);
            if (link == null || !link.optString("url").matches("https?://.+")) continue;
            Tile t = new Tile();
            t.id = link.optString("url");
            t.name = link.optString("name", "Page");
            t.open = new Intent(Intent.ACTION_VIEW, Uri.parse(t.id));
            String app = link.optString("app");
            if (app.equals("tv.flow.shell")) t.open.setClassName(app, app + ".Main");
            else if (!app.isEmpty()) t.open.setPackage(app);
            all.add(t);
        }
        List<String> first = words(list("first"));
        Collections.sort(all, (a, b) -> {
            int x = first.indexOf(a.id), y = first.indexOf(b.id);
            x = x < 0 ? 999 : x;
            y = y < 0 ? 999 : y;
            return x != y ? Integer.compare(x, y) : a.name.compareToIgnoreCase(b.name);
        });
        return all;
    }

    void draw(boolean force) {
        List<String> hide = words(list("hide"));
        boolean apps = view.equals("home") || view.equals("all");
        List<Tile> tiles = new ArrayList<>();
        if (apps) for (Tile t : tiles()) if (view.equals("all") || !hidden(t.id, hide)) tiles.add(t);
        count = tiles.size();
        StringBuilder now = new StringBuilder(view + accent() + get("rows") + get("across") + get("names") + get("clock"));
        for (Tile t : tiles) now.append('\n').append(t.id).append(t.name).append(hidden(t.id, hide));
        if (!force && apps && shape.contentEquals(now)) return;  // Nothing changed, so the chosen tile stays chosen.
        shape = now.toString();
        page.removeAllViews();
        page.setBackgroundColor(view.equals("home") ? 0 : 0xa60d0b22);  // Lists need a calmer background than the view.
        page.addView(top());
        if (view.equals("inputs")) inputs();
        else if (view.equals("customize")) customize();
        else grid(tiles, hide);
    }

    View top() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        LinearLayout time = new LinearLayout(this);
        time.setOrientation(LinearLayout.VERTICAL);
        boolean large = get("clock").equals("large") && view.equals("home");
        if (view.equals("customize")) time.addView(corner());
        else if (!get("clock").equals("none")) {
            time.addView(clock("h:mm", "H:mm", large ? 76 : 40, WHITE, "sans-serif-thin"));
            time.addView(clock("EEEE, MMMM d", "EEEE, MMMM d", large ? 20 : 15, WHITE, "sans-serif-light"));
        }
        row.setGravity(Gravity.TOP);
        row.addView(time, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(button(view.equals("home") ? "All apps" : "Home", () -> { view = view.equals("home") ? "all" : "home"; draw(true); }));
        if (!view.equals("customize")) row.addView(button("Customize", () -> { view = "customize"; draw(true); }));
        if (!view.equals("inputs")) row.addView(button("Inputs", () -> { view = "inputs"; draw(true); }));
        row.addView(button("Settings", () -> open(new Intent(Settings.ACTION_SETTINGS))));
        return row;
    }

    TextView clock(String twelve, String day, int size, int color, String font) {
        TextClock c = new TextClock(this);
        c.setFormat12Hour(twelve);
        c.setFormat24Hour(day);
        c.setTextSize(size);
        c.setTextColor(color);
        c.setTypeface(Typeface.create(font, Typeface.NORMAL));
        c.setShadowLayer(dp(6), 0, dp(1), 0x800d0b22);
        c.setIncludeFontPadding(false);
        return c;
    }

    TextView text(String words, int size, int color) {
        TextView t = new TextView(this);
        t.setText(words);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setSingleLine();
        t.setShadowLayer(dp(4), 0, dp(1), 0x990d0b22);
        return t;
    }

    GradientDrawable shape(int fill, int radius, int line) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        if (line != 0) d.setStroke(dp(3), line);
        return d;
    }

    View button(String name, Runnable act) {
        TextView b = text(name, view.equals("customize") ? 12 : 14, WHITE);
        int side = dp(view.equals("customize") ? 10 : 15), high = dp(view.equals("customize") ? 4 : 6);
        b.setPadding(side, high, side, high);
        int glass = view.equals("home") ? GLASS : 0x24ffffff;
        b.setBackground(shape(glass, 24, 0));
        b.setFocusable(true);
        b.setOnClickListener(v -> act.run());
        b.setOnFocusChangeListener((v, on) -> {
            b.setBackground(shape(on ? accent() : glass, 24, 0));
            b.setTextColor(on ? 0xff2a2142 : WHITE);
            b.setShadowLayer(on ? 0 : dp(4), 0, dp(1), 0x990d0b22);
        });
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.leftMargin = dp(view.equals("customize") ? 4 : 8);
        b.setLayoutParams(at);
        return b;
    }

    GridLayout scroller(int rows) {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        int across = across();
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(across);
        grid.setClipToPadding(false);
        grid.setPadding(dp(30), dp(22), dp(30), dp(16));  // Room for the chosen tile to grow: a list cuts off what leaves its box.
        grid.setClipChildren(false);
        scroll.addView(grid);
        // Home shows two rows at the bottom and leaves the rest to the landscape. Other rows are a press away.
        if (rows > 0) page.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rows > 0 ? dp(22) + rows * (tall(across) + dp(labels() ? 47 : 22)) - dp(3) : 0, rows > 0 ? 0 : 1);
        at.leftMargin = at.rightMargin = -dp(30);
        page.addView(scroll, at);
        return grid;
    }

    /** Home can hold a slim row. Other lists need room for names. */
    int across() {
        int many = Integer.parseInt(get("across"));
        if (!view.equals("home")) return Math.min(many, 6);
        return get("rows").equals("1") && count <= 12 ? Math.max(many, count) : many;  // One or two more still fit in the row.
    }

    boolean labels() {
        return !get("names").equals("none");
    }

    int wide(int across) {
        return (getResources().getDisplayMetrics().widthPixels - dp(96) - dp(14) * (across - 1)) / across;
    }

    int tall(int across) {
        return wide(across) * 9 / 16;
    }

    /** Puts the held app down and remembers the order. */
    void drop() {
        moving = null;
        draw(true);
    }

    boolean move(GridLayout grid, View card, int code) {
        int across = grid.getColumnCount(), from = grid.indexOfChild(card), to = code == KeyEvent.KEYCODE_DPAD_LEFT ? from - 1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? from + 1 : code == KeyEvent.KEYCODE_DPAD_UP ? from - across : code == KeyEvent.KEYCODE_DPAD_DOWN ? from + across : -1;
        if (to < 0 || to >= grid.getChildCount()) return false;
        grid.removeView(card);
        grid.addView(card, to);
        card.requestFocus();
        JSONArray order = new JSONArray();
        for (int i = 0; i < grid.getChildCount(); i++) order.put(grid.getChildAt(i).getTag());
        saved.edit().putString("first", order.toString()).apply();
        return true;
    }

    void customize() {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setPadding(dp(22), dp(12), dp(22), dp(12));
        all.setBackground(shape(0xb31a1530, 18, 0));
        scroll.addView(all);
        for (String[] choice : CHOICES) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(2), 0, dp(2));
            row.addView(text(choice[1], 14, SOFT), new LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT));
            for (int i = 2; i < choice.length; i += 2) {
                String value = choice[i];
                boolean on = get(choice[0]).equals(value);
                View b = button((on ? "\u2713 " : "") + choice[i + 1], () -> put(choice[0], value));
                b.setTag(choice[0] + value);
                row.addView(b);
            }
            all.addView(row);
        }
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(2), 0, dp(2));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text("Landscape", 14, SOFT), new LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT));
        boolean daily = get("landscape").isEmpty();
        View each = button((daily ? "\u2713 " : "") + "New every day", () -> put("landscape", ""));
        each.setTag("landscape");
        row.addView(each);
        View other = button("Paint another", () -> put("landscape", String.valueOf(System.currentTimeMillis() / 1000 % 1000000)));
        other.setTag("landscape" + get("landscape"));
        row.addView(other);
        all.addView(row);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.topMargin = dp(16);
        page.addView(scroll, at);
        all.requestFocus();
    }

    void put(String key, String value) {
        saved.edit().putString(key, value).apply();
        draw(true);
        View again = page.findViewWithTag(key + value);
        if (again != null) again.requestFocus();
        scene();
        if (view.equals("customize")) ((TextView) page.findViewWithTag("happening")).setText(happeningNow());
    }

    void grid(List<Tile> tiles, List<String> hide) {
        if (view.equals("all")) page.addView(text("Bright apps are on Home. Hold OK on one to hide it, or on a dim one to show it.", 15, WHITE));
        GridLayout grid = scroller(view.equals("home") ? Math.min(Integer.parseInt(get("rows")), (tiles.size() - 1) / across() + 1) : 0);
        for (Tile t : tiles) {
            boolean off = hidden(t.id, hide);
            View card = card(t.name, t.art, t.banner, t.name, () -> open(t.open));
            if (view.equals("all") && off) card.setAlpha(.5f);
            card.setTag(t.id);
            card.setOnKeyListener((v, code, e) -> {
                if (!t.id.equals(moving) || code == KeyEvent.KEYCODE_BACK) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) { if (e.getRepeatCount() == 0) drop(); }
                    else move(grid, v, code);
                }
                return code != KeyEvent.KEYCODE_HOME;
            });
            card.setOnLongClickListener(v -> {
                if (view.equals("home")) {
                    moving = t.id;
                    v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(130).start();
                    Toast.makeText(this, "Move " + t.name + " with the arrows. Press OK to put it down.", Toast.LENGTH_LONG).show();
                    return true;
                }
                saved.edit().putBoolean(HIDE + t.id, !off).apply();
                Toast.makeText(this, t.name + (off ? " is on Home." : " is hidden. Find it in All apps."), Toast.LENGTH_SHORT).show();
                int spot = grid.indexOfChild(v);
                draw(true);
                GridLayout next = (GridLayout) ((ScrollView) page.getChildAt(page.getChildCount() - 1)).getChildAt(0);
                if (next.getChildCount() > 0) next.getChildAt(Math.min(spot, next.getChildCount() - 1)).requestFocus();
                return true;
            });
            grid.addView(card);
        }
        if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
    }

    View card(String name, Drawable art, boolean banner, String under, Runnable act) {
        int across = across(), wide = wide(across), tall = tall(across), accent = accent();
        float grow = across > 7 ? 1.22f : 1.07f;
        boolean named = view.equals("all") || view.equals("inputs") || get("names").equals("all");
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setClipChildren(false);
        all.setDefaultFocusHighlightEnabled(false);
        FrameLayout box = new FrameLayout(this);
        box.setBackground(shape(GLASS, 0, 0));
        box.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getHeight() * .34f);
            }
        });
        box.setClipToOutline(true);
        if (art != null) {
            ImageView picture = new ImageView(this);
            picture.setImageDrawable(art);
            picture.setScaleType(banner ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
            if (!banner) picture.setPadding(0, dp(16), 0, dp(16));
            box.addView(picture);
        } else {
            box.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xff5d4a94, 0xff9c84d0, 0xffe3c48c}));
            TextView big = text(name, 21, WHITE);
            big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            if (name.contains("\n")) big.setSingleLine(false);
            big.setGravity(Gravity.CENTER);
            big.setTextSize(across > 7 ? 11 : name.length() > 9 ? 16 : 21);
            big.setPadding(dp(across > 7 ? 1 : 6), 0, dp(across > 7 ? 1 : 6), 0);
            big.setEllipsize(android.text.TextUtils.TruncateAt.END);
            box.addView(big);
        }
        all.addView(box, new LinearLayout.LayoutParams(wide, tall));
        TextView label = text(under, 14, WHITE);
        label.setVisibility(named ? View.VISIBLE : View.INVISIBLE);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, dp(6), 0, 0);
        if (named || labels()) all.addView(label, new LinearLayout.LayoutParams(wide, ViewGroup.LayoutParams.WRAP_CONTENT));
        all.setFocusable(true);
        all.setContentDescription(name);
        all.setOnClickListener(v -> act.run());
        all.setOnFocusChangeListener((v, on) -> {
            box.setForeground(on ? shape(0, Math.round(tall * .34f / dp(1)), accent) : null);
            label.setTextColor(on ? accent : WHITE);
            v.setZ(on ? dp(8) : 0);
            label.setVisibility(named || on ? View.VISIBLE : View.INVISIBLE);
            v.animate().scaleX(on ? grow : 1).scaleY(on ? grow : 1).setDuration(130).start();
        });
        GridLayout.LayoutParams at = new GridLayout.LayoutParams();
        at.rightMargin = dp(14);
        at.bottomMargin = dp(view.equals("home") ? 22 : 14);
        all.setStateListAnimator(null);
        all.setLayoutParams(at);
        return all;
    }

    void inputs() {
        page.addView(text("What do you want to see?", 17, WHITE));
        GridLayout grid = scroller(0);
        TvInputManager manager = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        List<TvInputInfo> all = manager == null ? new ArrayList<>() : manager.getTvInputList();
        all = new ArrayList<>(all);
        Collections.sort(all, (a, b) -> label(a).compareTo(label(b)));
        View ready = null;
        for (TvInputInfo port : all) {
            if (!port.isPassthroughInput() || port.getParentId() != null) continue;
            String name = label(port), plugged = "";
            for (TvInputInfo child : all) if (port.getId().equals(child.getParentId())) plugged = label(child);
            boolean empty = manager.getInputState(port.getId()) == TvInputManager.INPUT_STATE_DISCONNECTED;
            View card = card((plugged.isEmpty() ? name : plugged).replace(" (", "\n("), null, false, plugged.isEmpty() ? empty ? "Nothing plugged in" : "Ready" : name,
                () -> open(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(port.getId()))));
            if (empty) card.setAlpha(.5f);
            else if (ready == null) ready = card;
            grid.addView(card);
        }
        if (grid.getChildCount() > 0) (ready == null ? grid.getChildAt(0) : ready).requestFocus();
        else page.addView(text("This TV did not list its inputs. Use the remote's Input button.", 17, SOFT), 1);
    }

    String label(TvInputInfo input) {
        CharSequence own = input.loadCustomLabel(this), name = own == null || own.length() == 0 ? input.loadLabel(this) : own;
        return name == null ? "Input" : name.toString();
    }

    void open(Intent what) {
        try {
            startActivity(what.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Exception e) {
            Toast.makeText(this, "That did not open.", Toast.LENGTH_SHORT).show();
        }
    }
}
