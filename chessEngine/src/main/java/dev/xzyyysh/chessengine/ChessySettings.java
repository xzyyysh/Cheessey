package dev.xzyyysh.chessengine;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

public final class ChessySettings {

    public static final String FILE_NAME = "settings.properties";
    public static final int MIN_DEPTH = 1;
    public static final int MAX_DEPTH = 26;
    public static final int MIN_THREADS = 1;
    public static final int MAX_THREADS = 8;
    public static final int MIN_HASH = 16;
    public static final int MAX_HASH = 512;
    public static final int MIN_SCALE = 50;
    public static final int MAX_SCALE = 200;
    public static final int MIN_HUMAN_TIME = 0;
    public static final int MAX_HUMAN_TIME = 8000;
    public static final int MIN_ARROWS = 1;
    public static final int MAX_ARROWS = 3;
    public static final int MIN_DELAY = 1000;
    public static final int MAX_DELAY = 10000;

    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_OVERLAY = "overlay";
    private static final String KEY_AUTO_RUN = "auto_run";
    private static final String KEY_DEPTH = "depth";
    private static final String KEY_THREADS = "threads";
    private static final String KEY_HASH = "hash";
    private static final String KEY_ARROW_COLOR = "arrow_color";
    private static final String KEY_ARROW_SCALE = "arrow_scale";
    private static final String KEY_HUMANIZE = "humanize";
    private static final String KEY_PRESET = "human_preset";
    private static final String KEY_HUMAN_TIME = "human_time";
    private static final String KEY_ARROWS = "arrows";
    private static final String KEY_AUTO_MOVE = "auto_move";
    private static final String KEY_AUTO_MOVE_DELAY = "auto_move_delay";

    private static final boolean DEFAULT_ENABLED = false;
    private static final boolean DEFAULT_OVERLAY = true;
    private static final boolean DEFAULT_AUTO_RUN = true;
    private static final int DEFAULT_DEPTH = 4;
    private static final int DEFAULT_THREADS = 2;
    private static final int DEFAULT_HASH = 64;
    private static final int DEFAULT_ARROW_COLOR = 0xD981B64C;
    private static final int DEFAULT_ARROW_SCALE = 100;
    private static final boolean DEFAULT_HUMANIZE = false;
    private static final String DEFAULT_PRESET = "master";
    private static final int DEFAULT_HUMAN_TIME = 0;
    private static final int DEFAULT_ARROWS = MIN_ARROWS;
    private static final boolean DEFAULT_AUTO_MOVE = false;
    private static final int DEFAULT_AUTO_MOVE_DELAY = MIN_DELAY;

    private static volatile ChessySettings active = new ChessySettings(DEFAULT_ENABLED,
            DEFAULT_OVERLAY, DEFAULT_AUTO_RUN, DEFAULT_DEPTH, DEFAULT_THREADS, DEFAULT_HASH,
            DEFAULT_ARROW_COLOR, DEFAULT_ARROW_SCALE, DEFAULT_HUMANIZE, DEFAULT_PRESET,
            DEFAULT_HUMAN_TIME, DEFAULT_ARROWS, DEFAULT_AUTO_MOVE, DEFAULT_AUTO_MOVE_DELAY);

    private final boolean enabled;
    private final boolean overlay;
    private final boolean autoRun;
    private final int depth;
    private final int threads;
    private final int hash;
    private final int arrowColor;
    private final int arrowScale;
    private final boolean humanize;
    private final String preset;
    private final int humanTime;
    private final int arrows;
    private final boolean autoMove;
    private final int autoMoveDelay;

    private ChessySettings(boolean enabled, boolean overlay, boolean autoRun, int depth, int threads,
                           int hash, int arrowColor, int arrowScale, boolean humanize, String preset,
                           int humanTime, int arrows, boolean autoMove, int autoMoveDelay) {
        this.enabled = enabled;
        this.overlay = overlay;
        this.autoRun = autoRun;
        this.depth = depth;
        this.threads = threads;
        this.hash = hash;
        this.arrowColor = arrowColor;
        this.arrowScale = arrowScale;
        this.humanize = humanize;
        this.preset = preset;
        this.humanTime = humanTime;
        this.arrows = arrows;
        this.autoMove = autoMove;
        this.autoMoveDelay = autoMoveDelay;
    }

    public static ChessySettings active() {
        return active;
    }

    public static ChessySettings of(boolean enabled, boolean overlay, boolean autoRun, int depth,
                                    int threads, int hash, int arrowColor, int arrowScale,
                                    boolean humanize, String preset, int humanTime, int arrows,
                                    boolean autoMove, int autoMoveDelay) {
        return new ChessySettings(enabled, overlay, autoRun, clamp(depth, MIN_DEPTH, MAX_DEPTH),
                clamp(threads, MIN_THREADS, MAX_THREADS), clamp(hash, MIN_HASH, MAX_HASH),
                arrowColor, clamp(arrowScale, MIN_SCALE, MAX_SCALE), humanize,
                preset == null ? DEFAULT_PRESET : preset.trim().toLowerCase(),
                clamp(humanTime, MIN_HUMAN_TIME, MAX_HUMAN_TIME),
                clamp(arrows, MIN_ARROWS, MAX_ARROWS), autoMove,
                clamp(autoMoveDelay, MIN_DELAY, MAX_DELAY));
    }

    public static ChessySettings load(File root) {
        File file = file(root);
        if (file == null || !file.isFile()) {
            active.save(root);
            return active;
        }
        ChessySettings loaded = read(root);
        active = loaded;
        return loaded;
    }

    public static ChessySettings read(File root) {
        File file = file(root);
        if (file == null || !file.isFile()) {
            return active;
        }
        Properties properties = new Properties();
        try (FileInputStream stream = new FileInputStream(file)) {
            properties.load(stream);
        } catch (Throwable throwable) {
            CheesseyInit.e("settings read failed", throwable);
            return active;
        }
        ChessySettings current = active;
        return of(flag(properties, KEY_ENABLED, current.enabled),
                flag(properties, KEY_OVERLAY, current.overlay),
                flag(properties, KEY_AUTO_RUN, current.autoRun),
                number(properties, KEY_DEPTH, current.depth),
                number(properties, KEY_THREADS, current.threads),
                number(properties, KEY_HASH, current.hash),
                number(properties, KEY_ARROW_COLOR, current.arrowColor),
                number(properties, KEY_ARROW_SCALE, current.arrowScale),
                flag(properties, KEY_HUMANIZE, current.humanize),
                text(properties, KEY_PRESET, current.preset),
                number(properties, KEY_HUMAN_TIME, current.humanTime),
                number(properties, KEY_ARROWS, current.arrows),
                flag(properties, KEY_AUTO_MOVE, current.autoMove),
                number(properties, KEY_AUTO_MOVE_DELAY, current.autoMoveDelay));
    }

    public boolean save(File root) {
        File file = file(root);
        if (file == null) {
            return false;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            CheesseyInit.e("settings dir failed " + parent.getAbsolutePath());
            return false;
        }
        Properties properties = new Properties();
        properties.setProperty(KEY_ENABLED, Boolean.toString(enabled));
        properties.setProperty(KEY_OVERLAY, Boolean.toString(overlay));
        properties.setProperty(KEY_AUTO_RUN, Boolean.toString(autoRun));
        properties.setProperty(KEY_DEPTH, Integer.toString(depth));
        properties.setProperty(KEY_THREADS, Integer.toString(threads));
        properties.setProperty(KEY_HASH, Integer.toString(hash));
        properties.setProperty(KEY_ARROW_COLOR, Integer.toString(arrowColor));
        properties.setProperty(KEY_ARROW_SCALE, Integer.toString(arrowScale));
        properties.setProperty(KEY_HUMANIZE, Boolean.toString(humanize));
        properties.setProperty(KEY_PRESET, preset);
        properties.setProperty(KEY_HUMAN_TIME, Integer.toString(humanTime));
        properties.setProperty(KEY_ARROWS, Integer.toString(arrows));
        properties.setProperty(KEY_AUTO_MOVE, Boolean.toString(autoMove));
        properties.setProperty(KEY_AUTO_MOVE_DELAY, Integer.toString(autoMoveDelay));
        try (FileOutputStream stream = new FileOutputStream(file)) {
            properties.store(stream, null);
        } catch (Throwable throwable) {
            CheesseyInit.e("settings write failed", throwable);
            return false;
        }
        active = this;
        return true;
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean overlay() {
        return overlay;
    }

    public boolean autoRun() {
        return autoRun;
    }

    public int depth() {
        return depth;
    }

    public int threads() {
        return threads;
    }

    public int hash() {
        return hash;
    }

    public int arrowColor() {
        return arrowColor;
    }

    public int arrowScale() {
        return arrowScale;
    }

    public float arrowFactor() {
        return arrowScale / 100f;
    }

    public boolean humanize() {
        return humanize;
    }

    public String preset() {
        return preset;
    }

    public int humanTime() {
        return humanTime;
    }

    public int arrows() {
        return arrows;
    }

    public boolean autoMove() {
        return autoMove;
    }

    public int autoMoveDelay() {
        return autoMoveDelay;
    }

    public String describe() {
        return "enabled=" + enabled + " overlay=" + overlay + " autoRun=" + autoRun
                + " depth=" + depth + " threads=" + threads + " hash=" + hash
                + " color=" + Integer.toHexString(arrowColor) + " scale=" + arrowScale
                + " humanize=" + humanize + " preset=" + preset + " humanTime=" + humanTime
                + " arrows=" + arrows + " autoMove=" + autoMove + " autoMoveDelay=" + autoMoveDelay;
    }

    private static File file(File root) {
        return root == null ? null : new File(root, FILE_NAME);
    }

    private static int number(Properties properties, String key, int fallback) {
        String value = properties.getProperty(key);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException malformed) {
            return fallback;
        }
    }

    private static boolean flag(Properties properties, String key, boolean fallback) {
        String value = properties.getProperty(key);
        if (value == null) {
            return fallback;
        }
        return Boolean.parseBoolean(value.trim());
    }

    private static String text(Properties properties, String key, String fallback) {
        String value = properties.getProperty(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
