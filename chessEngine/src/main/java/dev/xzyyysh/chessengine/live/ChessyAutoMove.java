package dev.xzyyysh.chessengine.live;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;

public final class ChessyAutoMove {

    private static final String GAME_MANAGER = "com.chess.live.client.game.GameManager";
    private static final String CLIENT_FIELD = "a";
    private static final String MAKE_MOVE = "makeMove";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile String pendingFen;
    private static volatile String sentFen;
    private static volatile Object managerGame;
    private static volatile Object manager;
    private static volatile boolean warned;

    private ChessyAutoMove() {
    }

    public static void offer(Object game, String fen, String move, int delayMs) {
        if (game == null || fen == null || move == null || move.isEmpty()) {
            return;
        }
        if (fen.equals(sentFen) || fen.equals(pendingFen)) {
            return;
        }
        pendingFen = fen;
        MAIN.postDelayed(() -> send(game, fen, move), delayMs);
    }

    public static void reset() {
        pendingFen = null;
        managerGame = null;
        manager = null;
        MAIN.removeCallbacksAndMessages(null);
    }

    public static void clear() {
        reset();
        sentFen = null;
        warned = false;
    }

    private static void send(Object game, String fen, String move) {
        if (!fen.equals(pendingFen)) {
            return;
        }
        pendingFen = null;
        if (!ChessySettings.active().autoMove()) {
            return;
        }
        try {
            Object sender = manager(game);
            if (sender == null) {
                if (!warned) {
                    warned = true;
                    CheesseyInit.e("auto move sender not found for " + game.getClass().getName());
                }
                return;
            }
            Method makeMove = sender.getClass().getMethod(MAKE_MOVE, game.getClass(), String.class);
            makeMove.setAccessible(true);
            makeMove.invoke(sender, game, move);
            sentFen = fen;
            CheesseyInit.i("auto move sent " + move + " fen=" + fen);
        } catch (Throwable throwable) {
            CheesseyInit.e("auto move failed move=" + move, throwable);
        }
    }

    private static Object manager(Object game) {
        Object cached = manager;
        if (cached != null && managerGame == game) {
            return cached;
        }
        try {
            Object client = field(game);
            if (client == null) {
                return null;
            }
            Class<?> type = Class.forName(GAME_MANAGER, false, game.getClass().getClassLoader());
            Method lookup = client.getClass().getMethod("a", Class.class);
            lookup.setAccessible(true);
            Object found = lookup.invoke(client, type);
            if (found == null) {
                return null;
            }
            manager = found;
            managerGame = game;
            return found;
        } catch (Throwable throwable) {
            CheesseyInit.e("auto move manager lookup failed", throwable);
            return null;
        }
    }

    private static Object field(Object game) {
        for (Class<?> current = game.getClass(); current != null && current != Object.class;
             current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(CLIENT_FIELD);
                field.setAccessible(true);
                return field.get(game);
            } catch (NoSuchFieldException ignored) {
                continue;
            } catch (Throwable throwable) {
                return null;
            }
        }
        return null;
    }
}
