package dev.xzyyysh.chessengine.live;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessyConfig;
import dev.xzyyysh.chessengine.ChessySettings;
import dev.xzyyysh.chessengine.engine.ChessyCandidate;
import dev.xzyyysh.chessengine.engine.ChessyEngine;
import dev.xzyyysh.chessengine.engine.ChessyUci;
import dev.xzyyysh.chessengine.runtime.ChessyFlags;
import dev.xzyyysh.chessengine.storage.CheesseyPaths;

public final class ChessyLive {

    private static final String BOARD_MODEL = "com.chess.chessboard.vm.CBViewModel";
    private static final String GAME_CLASS = "com.chess.live.client.game.e";
    private static final String POSITION_INTERFACE = "com.chess.chessboard.variants.e";
    private static final String POSITION_PACKAGE = "com.chess.chessboard.variants.";
    private static final String POSITION_EXT = "com.chess.chessboard.variants.PositionExtKt";
    private static final String STATE_FLOW = "kotlinx.coroutines.flow.StateFlow";
    private static final String MOVES_FIELD = "K";
    private static final String GUEST_PACKAGE = "com.chess";
    private static final String OBFUSCATED_PACKAGE = "com.google.android.";
    private static final int MAX_FIELDS = 600;
    private static final int MAX_REPORTED = 40;
    private static final int MAX_DEPTH = 3;
    private static final long SETTLE_MS = 1500L;
    private static final long POLL_MS = 350L;
    private static final int LINES = 1;
    private static final String BOARD_PATH = "ChessBoardView";

    private static volatile boolean running;
    private static volatile Activity target;
    private static volatile Method positionFen;
    private static volatile Method[] positionFenMethods;
    private static final Map<String, String> lastFens = new LinkedHashMap<>();
    private static String lastMoves;
    private static long lastTick;
    private static volatile String pendingFen;
    private static volatile String submittedFen;
    private static volatile CheesseyPaths paths;
    private static String lastInventory;
    private static volatile String lastFen;
    private static volatile String lastBest;
    private static volatile String lastLine;
    private static volatile List<String> lastArrows;
    private static volatile String lastError;
    private static volatile Object lastBoard;
    private static volatile String lastEp;

    private static volatile int lastCp;
    private static volatile int lastMate;
    private static volatile int lastDepth;
    private static volatile boolean lastPlayerTurn;
    private static volatile boolean analyzing;
    private static volatile boolean disabledStopped;
    private static final Object PENDING = new Object();

    private ChessyLive() {
    }

    public static void analyzeNow() {
        if (ChessySettings.active().autoRun()) {
            CheesseyInit.i("live analyze ignored: auto analyze enabled");
            return;
        }
        String fen = lastFen;
        if (fen == null) {
            Snapshot snapshot = target == null ? null : scan(target);
            fen = snapshot == null ? null : preferred(snapshot);
        }
        if (fen == null) {
            return;
        }
        lastFen = fen;
        synchronized (PENDING) {
            pendingFen = fen;
            PENDING.notifyAll();
        }
        CheesseyInit.i("live analyze requested fen=" + fen);
    }

    public static boolean inGame() {
        return target != null;
    }

    static Object board() {
        return lastBoard;
    }

    public static Status status() {
        return new Status(lastFen, lastBest, lastLine, lastError, lastCp, lastMate,
                lastDepth, lastPlayerTurn, analyzing);
    }

    public static final class Status {
        private final String fen;
        private final String best;
        private final String line;
        private final String error;
        private final int cp;
        private final int mate;
        private final int depth;
        private final boolean playerTurn;
        private final boolean analyzing;

        private Status(String fen, String best, String line, String error, int cp, int mate,
                       int depth, boolean playerTurn, boolean analyzing) {
            this.fen = fen;
            this.best = best;
            this.line = line;
            this.error = error;
            this.cp = cp;
            this.mate = mate;
            this.depth = depth;
            this.playerTurn = playerTurn;
            this.analyzing = analyzing;
        }

        public String fen() {
            return fen;
        }

        public String best() {
            return best;
        }

        public String line() {
            return line;
        }

        public String error() {
            return error;
        }

        public int cp() {
            return cp;
        }

        public int mate() {
            return mate;
        }

        public int depth() {
            return depth;
        }

        public boolean playerTurn() {
            return playerTurn;
        }

        public boolean analyzing() {
            return analyzing;
        }
    }

    private static void guiHome(Activity activity) {
        try {
            Class<?> type = Class.forName("dev.xzyyysh.cheesseygui.ChessyGui");
            type.getMethod("attachHome", Activity.class).invoke(null, activity);
        } catch (Throwable throwable) {
            CheesseyInit.e("gui home failed", throwable);
        }
    }

    private static boolean gui(Activity activity, boolean attach) {
        try {
            Class<?> type = Class.forName("dev.xzyyysh.cheesseygui.ChessyGui");
            if (!attach) {
                type.getMethod("detach", Activity.class).invoke(null, activity);
                return true;
            }
            Object result = type.getMethod("attach", Activity.class).invoke(null, activity);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable throwable) {
            CheesseyInit.e("gui " + (attach ? "attach" : "detach") + " skipped", throwable);
            return false;
        }
    }

    public static void attach(Activity activity) {
        String name = activity.getClass().getName();
        if (excluded(name)) {
            return;
        }
        if (ChessyConfig.HOME_ACTIVITY.equals(name)) {
            if (paths == null) {
                paths = resolve(activity);
            }
            if (paths != null) {
                ChessySettings.load(paths.getRoot());
            }
            guiHome(activity);
            return;
        }
        gui(activity, true);
        if (!isGameScreen(name)) {
            return;
        }
        CheesseyInit.i("live attach " + name);
        ChessyFlags.apply(activity.getClass().getClassLoader());
        if (paths == null) {
            paths = resolve(activity);
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> start(activity), SETTLE_MS);
    }

    public static void detach(Activity activity) {
        if (ChessyConfig.HOME_ACTIVITY.equals(activity.getClass().getName())) {
            gui(activity, false);
            return;
        }
        if (target == activity) {
            CheesseyInit.i("live detach " + activity.getClass().getName());
            gui(activity, false);
            disabledStopped = false;
            ChessyOverlay.hide(activity);
            target = null;
            resetAnalysis();
            ChessyAutoMove.clear();
            Thread release = new Thread(ChessyUci::stop, "chessy-uci-stop");
            release.setDaemon(true);
            release.start();
        }
    }

    private static List<String> moves(ChessyEngine.Analysis analysis) {
        List<String> moves = new ArrayList<>();
        if (analysis.move != null) {
            moves.add(analysis.move);
        }
        if (analysis.lines != null) {
            for (ChessyCandidate candidate : analysis.lines) {
                if (candidate.move != null && !moves.contains(candidate.move)
                        && moves.size() < ChessySettings.MAX_ARROWS) {
                    moves.add(candidate.move);
                }
            }
        }
        return moves;
    }

    private static void resetAnalysis() {
        lastFen = null;
        lastBest = null;
        lastLine = null;
        lastArrows = null;
        lastError = null;
        lastCp = 0;
        lastMate = 0;
        lastDepth = 0;
        lastPlayerTurn = false;
        pendingFen = null;
        submittedFen = null;
        analyzing = false;
        ChessyAutoMove.reset();
    }

    private static char turnOf(String fen) {
        if (fen == null) {
            return 'w';
        }
        String[] parts = fen.split("\\s+");
        return parts.length > 1 && parts[1].startsWith("b") ? 'b' : 'w';
    }

    private static CheesseyPaths resolve(Activity activity) {
        CheesseyPaths known = ChessyEngine.getPaths();
        if (known != null && library(known) != null) {
            return known;
        }
        try {
            java.io.File dir = activity.getApplicationContext().getFilesDir();
            for (int depth = 0; depth < 4 && dir != null; depth++) {
                java.io.File candidate = new java.io.File(dir, "chessy");
                CheesseyPaths paths = CheesseyPaths.at(candidate);
                if (library(paths) != null) {
                    CheesseyInit.i("live paths resolved " + candidate.getAbsolutePath());
                    return paths;
                }
                dir = dir.getParentFile();
            }
        } catch (Throwable throwable) {
            CheesseyInit.e("live paths failed", throwable);
        }
        CheesseyInit.e("live paths unresolved");
        return null;
    }

    private static java.io.File library(CheesseyPaths paths) {
        java.io.File lib = new java.io.File(new java.io.File(paths.getLibDir(), ChessyConfig.REQUIRED_ABI), "libcee.so");
        return lib.isFile() ? lib : null;
    }

    private static boolean excluded(String name) {
        return name.contains("Splash") || name.contains("Login") || name.contains("Signup")
                || name.contains("SignUp") || name.contains("Welcome");
    }

    private static boolean isGameScreen(String name) {
        if (!name.contains("Game") || name.contains("SplashActivity")) {
            return false;
        }
        String[] excluded = {"Setup", "NewGame", "GameType", "GameExplorer", "GameCollections",
                "GameOver", "Games", "GameTime", "Review"};
        for (String exclude : excluded) {
            if (name.contains(exclude)) {
                return false;
            }
        }
        return true;
    }

    private static void start(Activity activity) {
        if (target != activity) {
            lastFens.clear();
            lastMoves = null;
            lastInventory = null;
            resetAnalysis();
        }
        target = activity;
        CheesseyPaths current = paths;
        if (current != null) {
            CheesseyInit.i("live settings " + ChessySettings.load(current.getRoot()).describe());
        }
        if (running) {
            return;
        }
        running = true;
        Thread thread = new Thread(ChessyLive::loop, "chessy-live");
        thread.setDaemon(true);
        thread.start();
        Thread analyze = new Thread(ChessyLive::analyzeLoop, "chessy-analyze");
        analyze.setDaemon(true);
        analyze.start();
    }

    private static void loop() {
        while (running) {
            Activity activity = target;
            if (activity == null) {
                pause();
                continue;
            }
            try {
                Snapshot snapshot = scan(activity);
                report(snapshot);
            } catch (Throwable throwable) {
                CheesseyInit.e("live scan failed", throwable);
            }
            pause();
        }
    }

    private static boolean finished(Object game) {
        if (game == null) {
            return false;
        }
        Object status = invoke(game, "c");
        if (status == null || !"com.chess.live.common.game.GameStatus".equals(
                status.getClass().getName())) {
            return false;
        }
        String name = status.toString();
        return "Finished".equals(name) || "Inactivated".equals(name);
    }

    private static String preferred(Snapshot snapshot) {
        for (Map.Entry<String, String> entry : snapshot.fens.entrySet()) {
            if (entry.getKey().startsWith(BOARD_PATH)) {
                return entry.getValue();
            }
        }
        for (Map.Entry<String, String> entry : snapshot.fens.entrySet()) {
            if (entry.getKey().contains(".state")) {
                return entry.getValue();
            }
        }
        return snapshot.fens.isEmpty() ? null : snapshot.fens.values().iterator().next();
    }

    private static void analyzeLoop() {
        while (running) {
            String fen = pendingFen;
            if (fen == null) {
                waitPending();
                continue;
            }
            pendingFen = null;
            CheesseyPaths current = paths;
            Activity activity = target;
            if (current == null || activity == null) {
                continue;
            }
            ChessySettings settings = ChessySettings.active();
            if (!settings.enabled()) {
                analyzing = false;
                stopEngine("disabled");
                ChessyOverlay.clear(target);
                continue;
            }
            disabledStopped = false;
            analyzing = true;
            lastFen = fen;
            lastError = null;
            long began = System.currentTimeMillis();
            android.content.Context app = activity.getApplicationContext();
            ChessyEngine.Analysis analysis = ChessyUci.analyze(app, fen, settings.depth());
            // no fallback to the game's cee on purpose: if our local stockfish dies we want the error
            // and its stack trace, not a quiet engine_id=0 (torch) gameplan
            long elapsed = System.currentTimeMillis() - began;
            if (pendingFen != null) {
                analyzing = false;
                CheesseyInit.i("live drop stale result fen=" + fen);
                continue;
            }
            if (activity != target || target == null || !ChessySettings.active().enabled()) {
                analyzing = false;
                CheesseyInit.i("live discard stale analysis fen=" + fen);
                continue;
            }
            analyzing = false;
            lastDepth = settings.depth();
            lastPlayerTurn = (turnOf(fen) == 'b') == ChessyOverlay.flipped(activity);
            if (analysis.ok) {
                lastBest = analysis.move;
                lastCp = analysis.cp;
                lastMate = analysis.mate;
                lastLine = analysis.line;
                lastArrows = moves(analysis);
                lastFen = fen;
            } else {
                lastBest = null;
                lastLine = null;
                lastCp = 0;
                lastMate = 0;
                lastError = analysis.error;
            }
            CheesseyInit.i("live best=" + analysis.describe() + " ms=" + elapsed + " fen=" + fen);
            ChessySettings latest = ChessySettings.active();
            if (analysis.ok && latest.enabled()) {
                if (latest.overlay()) {
                    ChessyOverlay.update(target, lastArrows, turnOf(fen));
                } else {
                    ChessyOverlay.clear(target);
                }
            } else if (!latest.enabled() || ChessyUci.GAME_OVER.equals(analysis.error)) {
                ChessyOverlay.clear(target);
            }
            if (analysis.ok && latest.enabled() && latest.autoMove() && lastPlayerTurn) {
                ChessyAutoMove.offer(target, fen, analysis.move, latest.autoMoveDelay());
            }
        }
    }

    private static void stopEngine(String reason) {
        if (disabledStopped) {
            return;
        }
        disabledStopped = true;
        CheesseyInit.i("live engine stopped: " + reason);
        Thread release = new Thread(ChessyUci::stop, "chessy-uci-stop");
        release.setDaemon(true);
        release.start();
    }

    private static void report(Snapshot snapshot) {
        ChessySettings settings = ChessySettings.active();
        boolean finished = finished(snapshot.game);
        String live = finished ? null : preferred(snapshot);
        if (live != null && !live.equals(lastFen)) {
            ChessyOverlay.clear(target);
        }
        if (finished || snapshot.fens.isEmpty()) {
            boolean had = lastFen != null || lastBest != null || lastLine != null
                    || lastError != null || pendingFen != null;
            resetAnalysis();
            if (had) {
                ChessyOverlay.clear(target);
                CheesseyInit.i("live analysis cleared " + (finished ? "finished" : "no board"));
            }
        } else if (live != null) {
            lastFen = live;
        }
        if (!settings.enabled()) {
            pendingFen = null;
            submittedFen = null;
            analyzing = false;
            stopEngine("disabled");
            ChessyOverlay.clear(target);
        } else {
            disabledStopped = false;
        }
        if (live != null && !live.equals(submittedFen) && settings.enabled() && settings.autoRun()) {
            submittedFen = live;
            synchronized (PENDING) {
                pendingFen = live;
                PENDING.notifyAll();
            }
        }
        for (Map.Entry<String, String> entry : snapshot.fens.entrySet()) {
            String path = entry.getKey();
            String fen = entry.getValue();
            if (!fen.equals(lastFens.get(path))) {
                lastFens.put(path, fen);
                CheesseyInit.i("live fen[" + path + "]=" + fen);
            }
        }
        for (String path : new ArrayList<>(lastFens.keySet())) {
            if (!snapshot.fens.containsKey(path)) {
                lastFens.remove(path);
            }
        }
        long now = System.currentTimeMillis();
        if (!snapshot.fens.isEmpty() && now - lastTick > 5000L) {
            lastTick = now;
            Map.Entry<String, String> first = snapshot.fens.entrySet().iterator().next();
            CheesseyInit.i("live tick[" + first.getKey() + "]=" + first.getValue());
        }
        if (snapshot.moves != null && !snapshot.moves.equals(lastMoves)) {
            lastMoves = snapshot.moves;
            CheesseyInit.i("live moves=" + snapshot.moves);
        }
        if (snapshot.fens.isEmpty() && snapshot.moves == null) {
            String inventory = snapshot.inventory();
            if (!inventory.equals(lastInventory)) {
                lastInventory = inventory;
                CheesseyInit.i("live inventory " + inventory);
            }
        }
    }

    private static final class Snapshot {

        private final Map<String, String> fens = new java.util.LinkedHashMap<>();
        private String moves;
        private Object game;
        private final List<String> positions = new ArrayList<>();
        private final List<String> chessFields = new ArrayList<>();

        private String inventory() {
            return "positions=" + positions + " game=" + (game == null ? "-" : game.getClass().getName())
                    + " fields=" + chessFields;
        }
    }

    private static Snapshot scan(Activity activity) {
        Snapshot snapshot = new Snapshot();
        IdentityHashMap<Object, Boolean> seen = new IdentityHashMap<>();
        List<Object> models = viewModels(activity);
        inspect(activity, "activity", 0, snapshot, seen);
        for (Object model : models) {
            inspect(model, model.getClass().getSimpleName(), 0, snapshot, seen);
        }
        for (Object view : views(activity)) {
            inspect(view, view.getClass().getSimpleName(), 0, snapshot, seen);
        }
        if (snapshot.game != null) {
            snapshot.moves = moves(snapshot.game);
        }
        return snapshot;
    }

    private static void inspect(Object value, String label, int depth, Snapshot snapshot, IdentityHashMap<Object, Boolean> seen) {
        if (value == null || depth > MAX_DEPTH || snapshot.chessFields.size() >= MAX_FIELDS) {
            return;
        }
        if (seen.put(value, Boolean.TRUE) != null) {
            return;
        }
        Object state = flowValue(value);
        if (state != value && state != null) {
            inspect(state, label + ">flow", depth, snapshot, seen);
            return;
        }
        if (isBoardModel(value)) {
            lastBoard = value;
            Object boardState = invoke(value, "getState");
            Object boardPosition = boardState == null ? null : invoke(boardState, "getPosition");
            if (isPosition(boardPosition)) {
                snapshot.positions.add(label + ".state:" + boardPosition.getClass().getSimpleName());
                String stateFen = fen(boardPosition);
                if (stateFen != null && !snapshot.fens.containsKey(label + ".state")) {
                    snapshot.fens.put(label + ".state", stateFen);
                }
            }
        }
        if (isPosition(value)) {
            snapshot.positions.add(label + ":" + value.getClass().getSimpleName());
            String fen = fen(value);
            if (fen != null && !snapshot.fens.containsKey(label)) {
                snapshot.fens.put(label, fen);
            }
            return;
        }
        if (GAME_CLASS.equals(value.getClass().getName())) {
            if (snapshot.game == null) {
                snapshot.game = value;
            }
            return;
        }
        String type = value.getClass().getName();
        if (!type.startsWith(GUEST_PACKAGE) && !type.startsWith(OBFUSCATED_PACKAGE)) {
            return;
        }
        for (Class<?> current = value.getClass(); current != null && current != Object.class; current = current.getSuperclass()) {
            String owner = current.getName();
            if (owner.startsWith("android.") || owner.startsWith("java.")) {
                break;
            }
            Field[] declared;
            try {
                declared = current.getDeclaredFields();
            } catch (Throwable throwable) {
                break;
            }
            for (Field field : declared) {
                Class<?> fieldType = field.getType();
                if (fieldType.isPrimitive() || fieldType == String.class || fieldType.isArray()) {
                    continue;
                }
                String fieldTypeName = fieldType.getName();
                if (!fieldTypeName.startsWith(GUEST_PACKAGE)
                        && !fieldTypeName.startsWith(OBFUSCATED_PACKAGE)
                        && !fieldTypeName.startsWith("java.util")) {
                    continue;
                }
                if (snapshot.chessFields.size() < MAX_REPORTED && fieldTypeName.startsWith(GUEST_PACKAGE)) {
                    snapshot.chessFields.add(field.getName() + ":" + fieldType.getSimpleName());
                }
                Object inner;
                try {
                    field.setAccessible(true);
                    inner = field.get(value);
                } catch (Throwable throwable) {
                    continue;
                }
                if (inner == null) {
                    continue;
                }
                inspect(inner, label + "." + field.getName(), depth + 1, snapshot, seen);
            }
        }
    }

    private static boolean isBoardModel(Object value) {
        for (Class<?> current = value.getClass(); current != null && current != Object.class; current = current.getSuperclass()) {
            if (BOARD_MODEL.equals(current.getName())) {
                return true;
            }
        }
        return false;
    }

    private static Object invoke(Object receiver, String method) {
        if (receiver == null) {
            return null;
        }
        for (Class<?> current = receiver.getClass(); current != null && current != Object.class; current = current.getSuperclass()) {
            try {
                Method found = current.getDeclaredMethod(method);
                found.setAccessible(true);
                return found.invoke(receiver);
            } catch (NoSuchMethodException ignored) {
                continue;
            } catch (Throwable throwable) {
                return null;
            }
        }
        return null;
    }

    private static List<Object> views(Activity activity) {
        List<Object> result = new ArrayList<>();
        try {
            android.view.Window window = activity.getWindow();
            if (window == null) {
                return result;
            }
            collect(window.getDecorView(), result, 0);
        } catch (Throwable throwable) {
            CheesseyInit.e("live views failed", throwable);
        }
        return result;
    }

    private static void collect(Object view, List<Object> result, int depth) {
        if (view == null || depth > 24 || result.size() >= 60) {
            return;
        }
        if (!(view instanceof android.view.View)) {
            return;
        }
        String name = view.getClass().getName();
        if (name.startsWith(GUEST_PACKAGE)) {
            result.add(view);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            int count = group.getChildCount();
            for (int index = 0; index < count; index++) {
                collect(group.getChildAt(index), result, depth + 1);
            }
        }
    }

    private static boolean isPosition(Object value) {
        if (value == null) {
            return false;
        }
        if (value.getClass().getName().startsWith(POSITION_PACKAGE)) {
            return true;
        }
        return implementsInterface(value.getClass(), POSITION_INTERFACE, 0);
    }

    private static Object flowValue(Object value) {
        if (!implementsInterface(value.getClass(), STATE_FLOW, 0)) {
            return value;
        }
        try {
            Method method = value.getClass().getMethod("getValue");
            method.setAccessible(true);
            Object inner = method.invoke(value);
            return inner == null ? value : inner;
        } catch (Throwable throwable) {
            return value;
        }
    }

    private static boolean implementsInterface(Class<?> type, String name, int depth) {
        if (type == null || depth > 8) {
            return false;
        }
        for (Class<?> candidate : type.getInterfaces()) {
            if (name.equals(candidate.getName()) || implementsInterface(candidate, name, depth + 1)) {
                return true;
            }
        }
        return implementsInterface(type.getSuperclass(), name, depth + 1);
    }

    private static List<Object> viewModels(Activity activity) {
        List<Object> result = new ArrayList<>();
        Object store = call(activity, "getViewModelStore");
        if (store == null) {
            return result;
        }
        for (Class<?> current = store.getClass(); current != null && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object map = field.get(store);
                    if (map instanceof Map) {
                        Collection<?> values = ((Map<?, ?>) map).values();
                        for (Object model : values) {
                            if (model != null) {
                                result.add(model);
                            }
                        }
                    }
                } catch (Throwable ignored) {
                    continue;
                }
                if (!result.isEmpty()) {
                    return result;
                }
            }
        }
        return result;
    }

    private static Object call(Object receiver, String method) {
        for (Class<?> current = receiver.getClass(); current != null && current != Object.class; current = current.getSuperclass()) {
            try {
                Method found = current.getDeclaredMethod(method);
                found.setAccessible(true);
                return found.invoke(receiver);
            } catch (NoSuchMethodException ignored) {
                continue;
            } catch (Throwable throwable) {
                return null;
            }
        }
        return null;
    }

    private static String fen(Object position) {
        String base = baseFen(position);
        if (base == null) {
            return null;
        }
        String enPassant = enPassant(position, base);
        return enPassant == null ? base : base + " " + enPassant;
    }

    private static String baseFen(Object position) {
        Method cached = positionFen;
        if (cached != null) {
            String value = apply(cached, position);
            if (looksFen(value)) {
                return value;
            }
            positionFen = null;
        }
        Method[] methods = positionFenMethods;
        if (methods == null) {
            methods = fenMethods(position);
            positionFenMethods = methods;
        }
        for (Method candidate : methods) {
            String value = apply(candidate, position);
            if (looksFen(value)) {
                positionFen = candidate;
                return value;
            }
        }
        return null;
    }

    private static String enPassant(Object position, String current) {
        String[] fields = current.split("\\s+");
        if (fields.length >= 4) {
            return null;
        }
        Object previous = previousPosition(position, current);
        if (previous == null) {
            return null;
        }
        String before = baseFen(previous);
        if (before == null) {
            return null;
        }
        String[] previousFields = before.split("\\s+");
        if (previousFields.length < 1) {
            return null;
        }
        Map<String, Character> previousBoard = board(previousFields[0]);
        Map<String, Character> currentBoard = board(fields[0]);
        String origin = null;
        String destination = null;
        for (String square : currentBoard.keySet()) {
            Character beforePiece = previousBoard.get(square);
            Character afterPiece = currentBoard.get(square);
            if (same(beforePiece, afterPiece)) {
                continue;
            }
            if (beforePiece != null && afterPiece == null && origin == null) {
                origin = square;
                continue;
            }
            if (beforePiece == null && afterPiece != null && destination == null) {
                destination = square;
                continue;
            }
            return null;
        }
        for (String square : previousBoard.keySet()) {
            if (currentBoard.containsKey(square)) {
                continue;
            }
            if (origin == null) {
                origin = square;
            } else {
                return null;
            }
        }
        if (origin == null || destination == null || origin.length() != 2 || destination.length() != 2) {
            return null;
        }
        Character piece = currentBoard.get(destination);
        if (piece == null || Character.toLowerCase(piece) != 'p') {
            return null;
        }
        if (origin.charAt(0) != destination.charAt(0)) {
            return null;
        }
        int fromRank = origin.charAt(1) - '0';
        int toRank = destination.charAt(1) - '0';
        if (Math.abs(fromRank - toRank) != 2) {
            return null;
        }
        String square = origin.charAt(0) + Integer.toString((fromRank + toRank) / 2);
        if (!square.equals(lastEp)) {
            lastEp = square;
            CheesseyInit.d("live ep=" + square + " previous=" + before);
        }
        return square;
    }

    private static Object previousPosition(Object position, String current) {
        try {
            Method history = position.getClass().getMethod("i");
            Object value = history.invoke(position);
            if (!(value instanceof List)) {
                return null;
            }
            List<?> entries = (List<?>) value;
            for (int index = entries.size() - 1; index >= 0; index--) {
                Object entry = entries.get(index);
                if (entry == null) {
                    continue;
                }
                Object candidate = historyPosition(entry);
                if (candidate == null) {
                    continue;
                }
                String candidateFen = baseFen(candidate);
                if (candidateFen != null && !candidateFen.equals(current)) {
                    return candidate;
                }
            }
        } catch (Throwable throwable) {
            return null;
        }
        return null;
    }

    private static Object historyPosition(Object entry) {
        for (Class<?> current = entry.getClass(); current != null && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(entry);
                    if (isPosition(value)) {
                        return value;
                    }
                } catch (Throwable ignored) {
                    continue;
                }
            }
        }
        return null;
    }

    private static Map<String, Character> board(String value) {
        Map<String, Character> squares = new LinkedHashMap<>();
        int rank = 8;
        int file = 0;
        for (int index = 0; index < value.length(); index++) {
            char symbol = value.charAt(index);
            if (symbol == '/') {
                rank--;
                file = 0;
                continue;
            }
            if (symbol >= '1' && symbol <= '8') {
                file += symbol - '0';
                continue;
            }
            squares.put((char) ('a' + file) + Integer.toString(rank), symbol);
            file++;
        }
        return squares;
    }

    private static boolean same(Character left, Character right) {
        return left == null ? right == null : left.equals(right);
    }

    private static Method[] fenMethods(Object position) {
        List<Method> found = new ArrayList<>();
        try {
            ClassLoader loader = position.getClass().getClassLoader();
            for (Method candidate : loader.loadClass(POSITION_EXT).getDeclaredMethods()) {
                if (!Modifier.isStatic(candidate.getModifiers())
                        || candidate.getReturnType() != String.class
                        || candidate.getParameterCount() != 1
                        || !candidate.getParameterTypes()[0].isInstance(position)) {
                    continue;
                }
                candidate.setAccessible(true);
                found.add(candidate);
            }
        } catch (Throwable throwable) {
            return new Method[0];
        }
        found.sort((left, right) -> left.getName().compareTo(right.getName()));
        return found.toArray(new Method[0]);
    }

    private static String apply(Method method, Object position) {
        try {
            Object value = method.invoke(null, position);
            return value instanceof String ? (String) value : null;
        } catch (Throwable throwable) {
            return null;
        }
    }

    private static boolean looksFen(String value) {
        if (value == null) {
            return false;
        }
        String[] parts = value.trim().split("\\s+");
        if (parts.length < 2) {
            return false;
        }
        String[] rows = parts[0].split("/");
        if (rows.length != 8) {
            return false;
        }
        for (String row : rows) {
            if (row.isEmpty()) {
                return false;
            }
            for (int index = 0; index < row.length(); index++) {
                char square = row.charAt(index);
                if (!Character.isDigit(square) && "pnbrqkPNBRQK".indexOf(square) < 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private static String moves(Object game) {
        try {
            Field field = game.getClass().getDeclaredField(MOVES_FIELD);
            field.setAccessible(true);
            Object value = field.get(game);
            if (value instanceof java.util.concurrent.atomic.AtomicReference) {
                Object inner = ((java.util.concurrent.atomic.AtomicReference<?>) value).get();
                return inner instanceof String ? (String) inner : null;
            }
            return null;
        } catch (Throwable throwable) {
            return null;
        }
    }

    private static void waitPending() {
        synchronized (PENDING) {
            if (pendingFen != null || !running) {
                return;
            }
            try {
                PENDING.wait(POLL_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                running = false;
            }
        }
    }

    private static void pause() {
        try {
            Thread.sleep(POLL_MS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }
}
