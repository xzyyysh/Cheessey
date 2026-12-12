package dev.xzyyysh.chessengine.live;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;

public final class ChessyAutoMove {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile String pendingFen;
    private static volatile String sentFen;
    private static volatile boolean warned;

    private ChessyAutoMove() {
    }

    public static void offer(Activity activity, String fen, String move, int delayMs) {
        if (activity == null || fen == null || move == null || move.length() < 4) {
            return;
        }
        if (fen.equals(sentFen) || fen.equals(pendingFen)) {
            return;
        }
        pendingFen = fen;
        MAIN.postDelayed(() -> send(activity, fen, move), delayMs);
    }

    public static void reset() {
        pendingFen = null;
        MAIN.removeCallbacksAndMessages(null);
    }

    public static void clear() {
        reset();
        sentFen = null;
        warned = false;
    }

    private static void send(Activity activity, String fen, String move) {
        if (!fen.equals(pendingFen)) {
            return;
        }
        pendingFen = null;
        if (!ChessySettings.active().autoMove() || activity.isFinishing()) {
            return;
        }
        if (!ChessyBoard.play(activity, ChessyLive.board(), move)) {
            if (!warned) {
                warned = true;
                CheesseyInit.e("auto move input unavailable " + activity.getClass().getName());
            }
            return;
        }
        sentFen = fen;
        CheesseyInit.i("auto move " + move + " fen=" + fen);
    }
}
