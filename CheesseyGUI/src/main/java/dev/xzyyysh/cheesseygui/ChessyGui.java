package dev.xzyyysh.cheesseygui;

import android.app.Activity;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.os.Handler;
import android.os.Looper;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import androidx.annotation.Keep;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.ContextThemeWrapper;

import android.widget.Toast;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.ref.WeakReference;
import java.util.function.IntConsumer;

import dev.xzyyysh.chessengine.Cheessey;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.engine.ChessyHuman;
import dev.xzyyysh.chessengine.engine.ChessyUci;
import dev.xzyyysh.chessengine.live.ChessyLive;
import dev.xzyyysh.chessengine.runtime.ChessyContext;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

@Keep
public final class ChessyGui {

    private static final String HOST_PACKAGE = "dev.xzyyysh.cheesseyloader";
    private static final String PREFS = "chessy_gui";
    private static final String KEY_BUTTON_X = "button_x";
    private static final String KEY_BUTTON_Y = "button_y";
    private static final String KEY_APPEARANCE = "appearance";
    private static final String KEY_LANGUAGE = "language";
    private static final String KEY_OPACITY = "opacity";
    private static final String KEY_MENU_SIZE = "menu_size";
    private static final String KEY_MENU_WIDTH = "menu_width";
    private static final String KEY_MENU_HEIGHT = "menu_height";
    private static final int MIN_OPACITY = 20;
    private static final int MAX_OPACITY = 100;
    private static final int DEFAULT_OPACITY = 95;
    private static final String DARK = "dark";
    private static final String LIGHT = "light";
    private static final String ENGLISH = "en";
    private static final int BUTTON_DP = 52;
    private static final int MIN_MENU_DP = 260;
    private static final int MAX_MENU_DP = 380;
    private static final int MARGIN_DP = 8;
    private static final long STATUS_MS = 500L;
    private static final long TITLE_MS = 60L;
    private static final long MANUAL_GRACE_MS = 1500L;

    private static volatile boolean switchingTheme;
    private static volatile boolean warming;
    private static volatile long manualAt;
    private static volatile boolean manualSaw;
    private static WeakReference<Activity> attached;
    private static FrameLayout overlay;
    private static View button;
    private static View menu;
    private static TextView title;
    private static String titleLabel;
    private static float hue;
    private static boolean open;
    private static boolean announced;
    private static boolean configOpen;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final Runnable titleTick = new Runnable() {
        @Override
        public void run() {
            if (title == null || !open) {
                return;
            }
            hue = (hue + 4f) % 360f;
            paintTitle();
            MAIN.postDelayed(this, TITLE_MS);
        }
    };

    private static final Runnable status = new Runnable() {
        @Override
        public void run() {
            if (!open) {
                return;
            }
            refresh();
            MAIN.postDelayed(this, STATUS_MS);
        }
    };

    private ChessyGui() {
    }

    public static void attachHome(Activity activity) {
        try {
            boolean ok = attach(activity);
            if (ok && !announced) {
                announced = true;
                Toast.makeText(activity, text(activity, R.string.chessy_gui_loaded),
                        Toast.LENGTH_LONG).show();
            } else if (!ok) {
                failure(activity, R.string.chessy_gui_failed,
                        text(activity, R.string.chessy_gui_no_host));
            }
        } catch (Throwable throwable) {
            Cheessey.e("gui home failed", throwable);
            failure(activity, R.string.chessy_gui_failed, stack(throwable));
        }
    }

    public static boolean attach(Activity activity) {
        if (activity == null) {
            return false;
        }
        boolean restoreOpen = open;
        boolean restoreConfig = configOpen;
        Activity current = attached == null ? null : attached.get();
        if (current == activity && overlay != null && overlay.getParent() != null) {
            return true;
        }
        if (current != null && current != activity) {
            detach(current);
        }
        if (!(activity.getWindow().getDecorView() instanceof ViewGroup)) {
            return false;
        }
        Context host = host(activity);
        if (host == null) {
            Cheessey.e("gui host context missing for " + activity.getClass().getName());
            return false;
        }
        Context themed = new ContextThemeWrapper(host,
                LIGHT.equals(appearance(host)) ? R.style.ChessyGuiTheme_Light : R.style.ChessyGuiTheme);
        LayoutInflater inflater = LayoutInflater.from(themed);
        FrameLayout root = new FrameLayout(host);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                MAIN.post(ChessyGui::ensureVisible);
            }
        });

        View pill = inflater.inflate(R.layout.chessy_gui_button, root, false);
        View panel = inflater.inflate(R.layout.chessy_gui_menu, root, false);
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                menuWidth(host), menuHeight(host));
        panel.setLayoutParams(panelParams);
        panel.setVisibility(View.GONE);
        root.addView(panel);
        root.addView(pill);

        View grip = panel.findViewById(R.id.chessy_gui_resize);
        if (grip != null) {
            grip.setOnTouchListener(new Resize(panel));
        }
        ((ViewGroup) activity.getWindow().getDecorView()).addView(root);
        if (root.getParent() == null) {
            return false;
        }

        overlay = root;
        button = pill;
        menu = panel;
        open = false;
        configOpen = false;
        attached = new WeakReference<>(activity);

        title = panel.findViewById(R.id.chessy_gui_title);
        titleLabel = version(host);
        paintTitle();
        title.setOnTouchListener(new Drag(panel, null, ChessyGui::saveMenu, null));

        TextView footer = panel.findViewById(R.id.chessy_gui_footer);
        footer.setText(text(host, R.string.chessy_gui_footer, guestVersion(host)));

        Switch enable = panel.findViewById(R.id.chessy_gui_enable);
        CheckBox suggestions = panel.findViewById(R.id.chessy_gui_arrows);
        CheckBox autoMove = panel.findViewById(R.id.chessy_gui_automove);
        CheckBox auto = panel.findViewById(R.id.chessy_gui_auto);
        CheckBox humanize = panel.findViewById(R.id.chessy_gui_humanize);
        Button presetPrev = panel.findViewById(R.id.chessy_gui_preset_prev);
        Button presetNext = panel.findViewById(R.id.chessy_gui_preset_next);
        Button analyze = panel.findViewById(R.id.chessy_gui_analyze);
        Button close = panel.findViewById(R.id.chessy_gui_close);
        SeekBar depth = panel.findViewById(R.id.chessy_gui_depth);
        TextView depthValue = panel.findViewById(R.id.chessy_gui_depth_value);
        SeekBar delay = panel.findViewById(R.id.chessy_gui_delay);
        TextView delayValue = panel.findViewById(R.id.chessy_gui_delay_value);

        enable.setOnCheckedChangeListener((buttonView, checked) -> {
            ChessySettings settings = ChessySettings.active();
            save(host, checked, settings.autoRun(), settings.depth(), settings.humanize(),
                    settings.preset(), settings.arrows());
        });
        suggestions.setOnCheckedChangeListener((view, checked) -> {
            ChessySettings settings = ChessySettings.active();
            save(host, settings.enabled(), settings.autoRun(), settings.depth(), settings.humanize(),
                    settings.preset(),
                    checked ? ChessySettings.MAX_ARROWS : ChessySettings.MIN_ARROWS);
        });
        auto.setOnCheckedChangeListener((view, checked) -> {
            ChessySettings settings = ChessySettings.active();
            save(host, settings.enabled(), checked, settings.depth(), settings.humanize(),
                    settings.preset(), settings.arrows());
            updateAnalyze(analyze, auto, checked, manualBusy(ChessyLive.status()));
        });
        autoMove.setOnCheckedChangeListener((view, checked) -> saveAutoMove(host, checked));
        delay.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                delayValue.setText(delayText(host, delayMs(progress)));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                saveDelay(host, delayMs(bar.getProgress()));
            }
        });
        humanize.setOnCheckedChangeListener((view, checked) -> {
            ChessySettings settings = ChessySettings.active();
            save(host, settings.enabled(), settings.autoRun(), settings.depth(), checked,
                    settings.preset(), settings.arrows());
            updatePreset(panel, checked, ChessyHuman.preset(settings.preset()));
        });
        presetPrev.setOnClickListener(clicked -> shiftPreset(host, panel, -1));
        presetNext.setOnClickListener(clicked -> shiftPreset(host, panel, 1));
        analyze.setOnClickListener(clicked -> {
            if (!ChessySettings.active().enabled()) {
                note(host, text(host, R.string.chessy_gui_need_enable));
                return;
            }
            if (!ChessyLive.inGame()) {
                note(host, text(host, R.string.chessy_gui_need_game));
                return;
            }
            manualAt = System.currentTimeMillis();
            manualSaw = false;
            ChessyLive.analyzeNow();
            updateAnalyze(analyze, auto, ChessySettings.active().autoRun(),
                    manualBusy(ChessyLive.status()));
        });
        close.setOnClickListener(clicked -> {
            if (configOpen) {
                showConfig(host, false);
            } else {
                close(host);
            }
        });

        ImageButton settings = panel.findViewById(R.id.chessy_gui_settings);
        settings.setOnClickListener(clicked -> showConfig(host, true));
        bindSpinner(host, panel, R.id.chessy_gui_appearance_spinner,
                R.array.chessy_gui_appearance_entries, LIGHT.equals(appearance(host)) ? 1 : 0,
                position -> switchAppearance(host, position == 1));
        bindSpinner(host, panel, R.id.chessy_gui_language_spinner,
                R.array.chessy_gui_language_entries, 0,
                position -> {
                    pref(host).edit().putString(KEY_LANGUAGE, ENGLISH).apply();
                    rebuild(host, true);
                });

        SeekBar opacity = panel.findViewById(R.id.chessy_gui_opacity);
        TextView opacityValue = panel.findViewById(R.id.chessy_gui_opacity_value);
        opacity.setProgress(opacity(host) - MIN_OPACITY);
        opacityValue.setText(text(host, R.string.chessy_gui_opacity_value, opacity(host)));
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = MIN_OPACITY + progress;
                opacityValue.setText(text(host, R.string.chessy_gui_opacity_value, value));
                applyOpacity(value);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                pref(host).edit()
                        .putInt(KEY_OPACITY, MIN_OPACITY + bar.getProgress()).apply();
            }
        });
        applyOpacity(opacity(host));
        depth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                depthValue.setText(Integer.toString(ChessySettings.MIN_DEPTH + progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                ChessySettings settings = ChessySettings.active();
                int value = ChessySettings.MIN_DEPTH + bar.getProgress();
                save(host, settings.enabled(), settings.autoRun(), value, settings.humanize(),
                        settings.preset(), settings.arrows());
            }
        });

        pill.setOnTouchListener(new Drag(pill, ChessyGui::open, ChessyGui::saveButton, pill));
        sync(host, panel);
        positionButton(host);
        if (restoreOpen) {
            open();
            if (restoreConfig) {
                showConfig(host, true);
            }
        }
        return true;
    }

    public static void detach(Activity activity) {
        Activity current = attached == null ? null : attached.get();
        if (current != activity) {
            return;
        }
        MAIN.removeCallbacks(status);
        MAIN.removeCallbacks(titleTick);
        title = null;
        titleLabel = null;
        if (overlay != null) {
            ViewGroup parent = (ViewGroup) overlay.getParent();
            if (parent != null) {
                parent.removeView(overlay);
            }
        }
        overlay = null;
        button = null;
        menu = null;
        attached = null;
    }

    private static void showConfig(Context host, boolean config) {
        if (menu == null) {
            return;
        }
        View content = menu.findViewById(R.id.chessy_gui_content);
        View pane = menu.findViewById(R.id.chessy_gui_config);
        if (content == null || pane == null) {
            return;
        }
        configOpen = config;
        content.setVisibility(config ? View.GONE : View.VISIBLE);
        pane.setVisibility(config ? View.VISIBLE : View.GONE);
        if (config && pane instanceof android.widget.ScrollView) {
            ((android.widget.ScrollView) pane).scrollTo(0, 0);
        }
        Button close = menu.findViewById(R.id.chessy_gui_close);
        if (close != null) {
            close.setText(config ? R.string.chessy_gui_back : R.string.chessy_gui_close);
        }
    }

    private static void bindSpinner(Context host, View panel, int id, int entries, int selected,
                                    IntConsumer pick) {
        Spinner spinner = panel.findViewById(id);
        if (spinner == null) {
            return;
        }
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(panel.getContext(),
                entries, R.layout.chessy_gui_spinner_item);
        adapter.setDropDownViewResource(R.layout.chessy_gui_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected, false);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long itemId) {
                if (position == selected) {
                    return;
                }
                pick.accept(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private static void switchAppearance(Context host, boolean light) {
        if (switchingTheme) {
            return;
        }
        String value = light ? LIGHT : DARK;
        if (value.equals(appearance(host))) {
            return;
        }
        View panel = menu;
        if (panel == null) {
            pref(host).edit().putString(KEY_APPEARANCE, value).apply();
            rebuild(host, true);
            return;
        }
        switchingTheme = true;
        FrameLayout.LayoutParams old = (FrameLayout.LayoutParams) panel.getLayoutParams();
        int left = old == null ? 0 : old.leftMargin;
        int top = old == null ? 0 : old.topMargin;
        Bitmap ghost = snapshot(panel);
        pref(host).edit().putString(KEY_APPEARANCE, value).apply();
        rebuild(host, true);
        if (ghost == null || overlay == null) {
            if (ghost != null) {
                ghost.recycle();
            }
            switchingTheme = false;
            return;
        }
        ImageView view = new ImageView(host);
        view.setImageBitmap(ghost);
        view.setScaleType(ImageView.ScaleType.FIT_XY);
        FrameLayout.LayoutParams params =
                new FrameLayout.LayoutParams(ghost.getWidth(), ghost.getHeight());
        params.leftMargin = left;
        params.topMargin = top;
        overlay.addView(view, params);
        view.animate().alpha(0f).setDuration(190).withEndAction(() -> {
            if (overlay != null) {
                overlay.removeView(view);
            }
            ghost.recycle();
            switchingTheme = false;
        }).start();
    }

    private static Bitmap snapshot(View panel) {
        try {
            int width = panel.getWidth();
            int height = panel.getHeight();
            if (width <= 0 || height <= 0) {
                return null;
            }
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            panel.draw(new Canvas(bitmap));
            return bitmap;
        } catch (Throwable throwable) {
            return null;
        }
    }

    private static int themeColor(Context context, int attribute, int fallback) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attribute, value, true)
                && value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        return fallback;
    }

    private static void rebuild(Context host, boolean config) {
        Activity activity = attached == null ? null : attached.get();
        if (activity == null) {
            return;
        }
        detach(activity);
        if (!attach(activity)) {
            return;
        }
        open();
        showConfig(host(activity), config);
    }

    private static void applyOpacity(int percent) {
        if (menu == null) {
            return;
        }
        Drawable background = menu.getBackground();
        if (background == null) {
            return;
        }
        int alpha = Math.round(255f * percent / 100f);
        background.mutate().setAlpha(clamp(alpha, 0, 255));
    }

    private static int opacity(Context context) {
        Context host = host(context);
        if (host == null) {
            return DEFAULT_OPACITY;
        }
        int value = pref(host).getInt(KEY_OPACITY, DEFAULT_OPACITY);
        return clamp(value, MIN_OPACITY, MAX_OPACITY);
    }

    private static String appearance(Context context) {
        Context host = host(context);
        if (host == null) {
            return DARK;
        }
        return LIGHT.equals(pref(host).getString(KEY_APPEARANCE, DARK)) ? LIGHT : DARK;
    }

    private static void open() {
        if (overlay == null || menu == null || button == null) {
            return;
        }
        int width = menu.getLayoutParams().width;
        int height = menu.getLayoutParams().height;
        FrameLayout.LayoutParams bp = (FrameLayout.LayoutParams) button.getLayoutParams();
        int[] area = area(button.getContext());
        int margin = dp(button.getContext(), MARGIN_DP);
        int left = clamp(bp.leftMargin, margin, Math.max(margin, area[0] - width - margin));
        int top = clamp(bp.topMargin, margin, Math.max(margin, area[1] - height - margin));
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) menu.getLayoutParams();
        params.leftMargin = left;
        params.topMargin = top;
        menu.setLayoutParams(params);
        button.setVisibility(View.GONE);
        menu.setVisibility(View.VISIBLE);
        menu.bringToFront();
        open = true;
        MAIN.removeCallbacks(titleTick);
        MAIN.post(titleTick);
        sync(host(button.getContext()), menu);
        MAIN.removeCallbacks(status);
        MAIN.post(status);
        saveMenu();
    }

    private static void close(Context host) {
        if (menu == null || button == null) {
            return;
        }
        saveMenu();
        MAIN.removeCallbacks(status);
        MAIN.removeCallbacks(titleTick);
        open = false;
        menu.setVisibility(View.GONE);
        positionButton(host);
        button.setVisibility(View.VISIBLE);
        button.bringToFront();
    }

    private static void sync(Context host, View panel) {
        ChessySettings settings = ChessySettings.active();
        Switch enable = panel.findViewById(R.id.chessy_gui_enable);
        CheckBox suggestions = panel.findViewById(R.id.chessy_gui_arrows);
        CheckBox autoMove = panel.findViewById(R.id.chessy_gui_automove);
        CheckBox auto = panel.findViewById(R.id.chessy_gui_auto);
        CheckBox humanize = panel.findViewById(R.id.chessy_gui_humanize);
        Button analyze = panel.findViewById(R.id.chessy_gui_analyze);
        SeekBar depth = panel.findViewById(R.id.chessy_gui_depth);
        TextView depthValue = panel.findViewById(R.id.chessy_gui_depth_value);
        SeekBar delay = panel.findViewById(R.id.chessy_gui_delay);
        TextView delayValue = panel.findViewById(R.id.chessy_gui_delay_value);
        enable.setChecked(settings.enabled());
        suggestions.setChecked(settings.arrows() > ChessySettings.MIN_ARROWS);
        autoMove.setChecked(settings.autoMove());
        delay.setProgress(delayProgress(settings.autoMoveDelay()));
        delayValue.setText(delayText(host, settings.autoMoveDelay()));
        auto.setChecked(settings.autoRun());
        humanize.setChecked(settings.humanize());
        updateAnalyze(analyze, auto, settings.autoRun(), manualBusy(ChessyLive.status()));
        updatePreset(panel, settings.humanize(), ChessyHuman.preset(settings.preset()));
        depth.setProgress(settings.depth() - ChessySettings.MIN_DEPTH);
        depthValue.setText(Integer.toString(settings.depth()));
        refresh();
    }

    private static void paintTitle() {
        if (title == null || titleLabel == null) {
            return;
        }
        SpannableString text = new SpannableString(titleLabel);
        int accent = titleLabel.indexOf(' ') + 1;
        if (accent > 0 && accent < titleLabel.length()) {
            int color = Color.HSVToColor(new float[]{hue, 0.72f, 1f});
            text.setSpan(new ForegroundColorSpan(color), accent, titleLabel.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        title.setText(text);
    }

    private static void refresh() {
        if (menu == null || button == null) {
            return;
        }
        Context host = host(button.getContext());
        if (host == null) {
            return;
        }
        ChessySettings settings = ChessySettings.active();
        ChessyLive.Status status = ChessyLive.status();
        TextView engine = menu.findViewById(R.id.chessy_gui_engine);
        TextView eval = menu.findViewById(R.id.chessy_gui_eval);
        TextView line = menu.findViewById(R.id.chessy_gui_line);
        TextView depth = menu.findViewById(R.id.chessy_gui_depth_stat);
        boolean loaded = ChessyUci.available(host);
        String name = ChessyUci.name();
        boolean on = loaded && settings.enabled();
        boolean inGame = ChessyLive.inGame();
        boolean analyzing = manualBusy(status);
        if (on && name == null) {
            warmUp(host);
        }
        updateAnalyze(menu.findViewById(R.id.chessy_gui_analyze),
                menu.findViewById(R.id.chessy_gui_auto), settings.autoRun(), analyzing);
        engine.setText(text(host, R.string.chessy_gui_engine, on && name != null ? name : "-"));
        if (!inGame) {
            eval.setText(R.string.chessy_gui_eval_idle);
        } else if (status.analyzing()) {
            eval.setText(R.string.chessy_gui_eval_analyzing);
        } else if (status.error() != null) {
            eval.setText(text(host, R.string.chessy_gui_eval_error, status.error()));
        } else if (status.best() != null) {
            eval.setText(text(host, R.string.chessy_gui_eval_depth, evaluation(host, status),
                    status.depth()));
        } else {
            eval.setText(R.string.chessy_gui_eval_idle);
        }
        line.setText(text(host, R.string.chessy_gui_best,
                !inGame || !status.playerTurn() || status.best() == null ? "-" : status.best()));
        String stat = text(host, R.string.chessy_gui_depth_stat,
                inGame && status.depth() > 0 ? status.depth() : settings.depth(), settings.threads(),
                settings.hash());
        depth.setText(settings.humanize()
                ? text(host, R.string.chessy_gui_depth_human, stat, settings.preset())
                : stat);
    }

    private static String evaluation(Context host, ChessyLive.Status status) {
        int side = status.playerTurn() ? 1 : -1;
        if (status.mate() != 0) {
            return text(host, R.string.chessy_gui_eval_mate, status.mate() * side);
        }
        int cp = status.cp() * side;
        int value = Math.abs(cp);
        String sign = cp < 0 ? "-" : "+";
        return sign + (value / 100) + "." + String.format(java.util.Locale.US, "%02d", value % 100);
    }

    private static void save(Context host, boolean enabled, boolean autoRun, int depth,
                             boolean humanize, String preset, int arrows) {
        ChessySettings settings = ChessySettings.active();
        ChessySettings next = ChessySettings.of(enabled, settings.overlay(), autoRun, depth,
                settings.threads(), settings.hash(), settings.arrowColor(), settings.arrowScale(),
                humanize, preset, settings.humanTime(), arrows, settings.autoMove(),
                settings.autoMoveDelay());
        next.save(CheesseyPaths.of(host).getRoot());
    }

    private static void saveAutoMove(Context host, boolean autoMove) {
        ChessySettings settings = ChessySettings.active();
        ChessySettings.of(settings.enabled(), settings.overlay(), settings.autoRun(), settings.depth(),
                settings.threads(), settings.hash(), settings.arrowColor(), settings.arrowScale(),
                settings.humanize(), settings.preset(), settings.humanTime(), settings.arrows(),
                autoMove, settings.autoMoveDelay()).save(CheesseyPaths.of(host).getRoot());
    }

    private static void saveDelay(Context host, int delay) {
        ChessySettings settings = ChessySettings.active();
        ChessySettings.of(settings.enabled(), settings.overlay(), settings.autoRun(), settings.depth(),
                settings.threads(), settings.hash(), settings.arrowColor(), settings.arrowScale(),
                settings.humanize(), settings.preset(), settings.humanTime(), settings.arrows(),
                settings.autoMove(), delay).save(CheesseyPaths.of(host).getRoot());
    }

    private static int delayMs(int progress) {
        return ChessySettings.MIN_DELAY + progress * 1000;
    }

    private static int delayProgress(int delay) {
        int progress = (delay - ChessySettings.MIN_DELAY) / 1000;
        int max = (ChessySettings.MAX_DELAY - ChessySettings.MIN_DELAY) / 1000;
        return progress < 0 ? 0 : (progress > max ? max : progress);
    }

    private static String delayText(Context host, int delay) {
        return text(host, R.string.chessy_gui_delay_value, delay / 1000, (delay % 1000) / 100);
    }

    private static void note(Context host, String message) {
        Toast.makeText(host, message, Toast.LENGTH_SHORT).show();
    }
    private static void warmUp(Context host) {
        if (warming) {
            return;
        }
        warming = true;
        Thread thread = new Thread(() -> {
            try {
                ChessyUci.start(host);
            } finally {
                warming = false;
            }
        }, "chessy-uci-warmup");
        thread.setDaemon(true);
        thread.start();
    }

    private static void shiftPreset(Context host, View panel, int delta) {
        ChessySettings settings = ChessySettings.active();
        String next = ChessyHuman.shift(settings.preset(), delta);
        save(host, settings.enabled(), settings.autoRun(), settings.depth(), settings.humanize(),
                next, settings.arrows());
        updatePreset(panel, settings.humanize(), ChessyHuman.preset(next));
    }

    private static void updatePreset(View panel, boolean enabled, ChessyHuman.Preset preset) {
        if (panel == null) {
            return;
        }
        Button prev = panel.findViewById(R.id.chessy_gui_preset_prev);
        Button next = panel.findViewById(R.id.chessy_gui_preset_next);
        TextView value = panel.findViewById(R.id.chessy_gui_preset_value);
        float alpha = enabled ? 1f : 0.4f;
        prev.setEnabled(enabled);
        next.setEnabled(enabled);
        prev.setAlpha(alpha);
        next.setAlpha(alpha);
        value.setAlpha(alpha);
        value.setText(text(panel.getContext(), R.string.chessy_gui_preset_value,
                preset.name, preset.skill));
    }

    private static void positionButton(Context host) {
        if (button == null || overlay == null) {
            return;
        }
        SharedPreferences prefs = host.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int[] screen = screen(host);
        int size = dp(host, BUTTON_DP);
        int x = prefs.getInt(KEY_BUTTON_X, screen[0] - size - dp(host, 16));
        int y = prefs.getInt(KEY_BUTTON_Y, screen[1] / 3);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) button.getLayoutParams();
        if (params == null) {
            params = new FrameLayout.LayoutParams(size, size);
        }
        params.width = size;
        params.height = size;
        params.leftMargin = clamp(x, 0, Math.max(0, screen[0] - size));
        params.topMargin = clamp(y, 0, Math.max(0, screen[1] - size));
        button.setLayoutParams(params);
    }

    private static void saveButton() {
        if (button == null) {
            return;
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) button.getLayoutParams();
        pref(button.getContext()).edit()
                .putInt(KEY_BUTTON_X, params.leftMargin)
                .putInt(KEY_BUTTON_Y, params.topMargin)
                .apply();
    }

    private static void saveMenu() {
        if (menu == null || button == null) {
            return;
        }
        FrameLayout.LayoutParams mp = (FrameLayout.LayoutParams) menu.getLayoutParams();
        FrameLayout.LayoutParams bp = (FrameLayout.LayoutParams) button.getLayoutParams();
        bp.leftMargin = mp.leftMargin;
        bp.topMargin = mp.topMargin;
        button.setLayoutParams(bp);
        saveButton();
    }

    private static SharedPreferences pref(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void failure(Activity activity, int title, String message) {
        String label = text(activity, title);
        Context context = activity;
        try {
            new AlertDialog.Builder(context)
                    .setTitle(label)
                    .setMessage(message)
                    .setPositiveButton(text(activity, R.string.chessy_gui_ok),
                            (dialog, which) -> dialog.dismiss())
                    .setNegativeButton(text(activity, R.string.chessy_gui_copy),
                            (dialog, which) -> copy(context, message))
                    .show();
        } catch (Throwable throwable) {
            Toast.makeText(context, label + ": " + message, Toast.LENGTH_LONG).show();
        }
    }

    private static void copy(Context context, String message) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(
                    text(context, R.string.chessy_gui_clip_label), message));
            Toast.makeText(context, text(context, R.string.chessy_gui_copied),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private static String text(Context context, int resource, Object... args) {
        Context host = host(context);
        Context[] candidates = {host, context,
                context == null ? null : context.getApplicationContext()};
        for (Context candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            try {
                return args == null || args.length == 0
                        ? candidate.getString(resource) : candidate.getString(resource, args);
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    private static String stack(Throwable throwable) {
        StringWriter writer = new StringWriter();
        throwable.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    private static boolean manualBusy(ChessyLive.Status status) {
        if (manualAt == 0L) {
            return false;
        }
        if (status.analyzing()) {
            manualSaw = true;
            return true;
        }
        if (manualSaw || System.currentTimeMillis() - manualAt > MANUAL_GRACE_MS) {
            manualAt = 0L;
            manualSaw = false;
            return false;
        }
        return true;
    }

    private static void updateAnalyze(Button analyze, CheckBox auto, boolean autoRun,
                                      boolean analyzing) {
        if (analyze == null) {
            return;
        }
        boolean available = !autoRun && !analyzing;
        analyze.setEnabled(available);
        analyze.setAlpha(available ? 1f : 0.4f);
        Context context = analyze.getContext();
        analyze.setBackgroundResource(available
                ? R.drawable.chessy_gui_green_bg : R.drawable.chessy_gui_secondary_bg);
        analyze.setTextColor(available
                ? themeColor(context, R.attr.chessy_on_accent, 0xFF101010)
                : themeColor(context, R.attr.chessy_muted, 0xFF8C8C8C));
        analyze.setText(analyzing ? R.string.chessy_gui_analyzing : R.string.chessy_gui_analyze);
        if (auto != null) {
            auto.setEnabled(!analyzing);
            auto.setAlpha(analyzing ? 0.4f : 1f);
        }
    }

    private static void ensureVisible() {
        if (overlay == null) {
            return;
        }
        int width = overlay.getWidth();
        int height = overlay.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        if (button != null && button.getVisibility() == View.VISIBLE) {
            FrameLayout.LayoutParams bp = (FrameLayout.LayoutParams) button.getLayoutParams();
            int maxX = Math.max(0, width - bp.width);
            int maxY = Math.max(0, height - bp.height);
            int x = clamp(bp.leftMargin, 0, maxX);
            int y = clamp(bp.topMargin, 0, maxY);
            if (x != bp.leftMargin || y != bp.topMargin) {
                bp.leftMargin = x;
                bp.topMargin = y;
                button.setLayoutParams(bp);
                saveButton();
            }
        }
        if (open && menu != null) {
            FrameLayout.LayoutParams mp = (FrameLayout.LayoutParams) menu.getLayoutParams();
            int maxX = Math.max(0, width - mp.width);
            int maxY = Math.max(0, height - mp.height);
            int x = clamp(mp.leftMargin, 0, maxX);
            int y = clamp(mp.topMargin, 0, maxY);
            if (x != mp.leftMargin || y != mp.topMargin) {
                mp.leftMargin = x;
                mp.topMargin = y;
                menu.setLayoutParams(mp);
                saveMenu();
            }
        }
    }

    private static String guestVersion(Context host) {
        try {
            PackageInfo info = host.getPackageManager().getPackageInfo(ChessyConfig.PACKAGE_NAME, 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (Throwable throwable) {
            return ChessyConfig.SUPPORTED_VERSION_NAME + " (" + ChessyConfig.SUPPORTED_VERSION_CODE + ")";
        }
    }

    private static String version(Context host) {
        return "Cheessey " + ChessyConfig.LOADER_VERSION_NAME
                + " (" + ChessyConfig.LOADER_VERSION_CODE + ")";
    }

    private static Context host(Context context) {
        Context known = ChessyContext.host();
        if (known != null && isHost(known)) {
            return known;
        }
        Context current = context;
        while (current != null) {
            if (isHost(current)) {
                return current;
            }
            if (!(current instanceof ContextWrapper)) {
                break;
            }
            Context base = ((ContextWrapper) current).getBaseContext();
            if (base == null || base == current) {
                break;
            }
            current = base;
        }
        return isHost(context) ? context : null;
    }

    private static boolean isHost(Context context) {
        try {
            String name = context.getResources().getResourceName(R.layout.chessy_gui_menu);
            return name != null && name.startsWith(HOST_PACKAGE + ":");
        } catch (Throwable throwable) {
            return false;
        }
    }

    private static int[] area(Context context) {
        if (overlay != null && overlay.getWidth() > 0 && overlay.getHeight() > 0) {
            return new int[]{overlay.getWidth(), overlay.getHeight()};
        }
        return screen(context);
    }

    private static int[] screen(Context context) {
        WindowManager manager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (manager != null) {
            android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
            manager.getDefaultDisplay().getRealMetrics(metrics);
            return new int[]{metrics.widthPixels, metrics.heightPixels};
        }
        Resources resources = context.getResources();
        return new int[]{resources.getDisplayMetrics().widthPixels,
                resources.getDisplayMetrics().heightPixels};
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return value < min ? min : (value > max ? max : value);
    }

    private static int menuWidth(Context context) {
        return menuDimension(context, KEY_MENU_WIDTH);
    }

    private static int menuHeight(Context context) {
        return menuDimension(context, KEY_MENU_HEIGHT);
    }

    private static int menuDimension(Context context, String key) {
        int[] screen = screen(context);
        int stored = pref(context).getInt(key, pref(context).getInt(KEY_MENU_SIZE, 0));
        int value = stored > 0 ? dp(context, stored)
                : Math.round(Math.min(screen[0], screen[1]) * 0.88f);
        return clamp(value, dp(context, MIN_MENU_DP), dp(context, MAX_MENU_DP));
    }

    private static final class Resize implements View.OnTouchListener {

        private final View panel;
        private float downX;
        private float downY;
        private int startWidth;
        private int startHeight;

        private Resize(View panel) {
            this.panel = panel;
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    startWidth = panel.getLayoutParams().width;
                    startHeight = panel.getLayoutParams().height;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    int min = dp(panel.getContext(), MIN_MENU_DP);
                    int max = dp(panel.getContext(), MAX_MENU_DP);
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) panel.getLayoutParams();
                    params.width = clamp(startWidth + (int) (event.getRawX() - downX), min, max);
                    params.height = clamp(startHeight + (int) (event.getRawY() - downY), min, max);
                    panel.setLayoutParams(params);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    float density = panel.getResources().getDisplayMetrics().density;
                    pref(panel.getContext()).edit()
                            .putInt(KEY_MENU_WIDTH,
                                    Math.round(panel.getLayoutParams().width / density))
                            .putInt(KEY_MENU_HEIGHT,
                                    Math.round(panel.getLayoutParams().height / density))
                            .apply();
                    ensureVisible();
                    return true;
                default:
                    return false;
            }
        }
    }

    private static final class Drag implements View.OnTouchListener {

        private final View target;
        private final Runnable tap;
        private final Runnable save;
        private final View press;
        private final int slop;
        private float downX;
        private float downY;
        private int startLeft;
        private int startTop;
        private boolean moved;

        private Drag(View target, Runnable tap, Runnable save, View press) {
            this.target = target;
            this.tap = tap;
            this.save = save;
            this.press = press;
            this.slop = ViewConfiguration.get(target.getContext()).getScaledTouchSlop();
        }

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) target.getLayoutParams();
                    startLeft = params.leftMargin;
                    startTop = params.topMargin;
                    moved = false;
                    if (press != null) {
                        press.setPressed(true);
                        press.setAlpha(0.75f);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    if (!moved && Math.hypot(dx, dy) < slop) {
                        return true;
                    }
                    moved = true;
                    FrameLayout.LayoutParams moving = (FrameLayout.LayoutParams) target.getLayoutParams();
                    int[] screen = screen(target.getContext());
                    moving.leftMargin = clamp(startLeft + (int) dx, 0,
                            Math.max(0, screen[0] - moving.width));
                    moving.topMargin = clamp(startTop + (int) dy, 0,
                            Math.max(0, screen[1] - moving.height));
                    target.setLayoutParams(moving);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (press != null) {
                        press.setPressed(false);
                        press.setAlpha(1f);
                    }
                    if (moved) {
                        if (save != null) {
                            save.run();
                        }
                    } else if (event.getActionMasked() == MotionEvent.ACTION_UP && tap != null) {
                        tap.run();
                    }
                    return true;
                default:
                    return false;
            }
        }
    }
}
