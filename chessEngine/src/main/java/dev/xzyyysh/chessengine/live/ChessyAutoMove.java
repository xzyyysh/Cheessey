package dev.xzyyysh.chessengine.live;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;

public final class ChessyAutoMove {

    private static final long RETRY_MS = 900L;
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
        String input = ChessyBoard.play(activity, move) ? "board" : null;
        if (input == null && ChessyOverlay.play(activity, move)) {
            input = "touch";
        }
        if (input == null) {
            if (!warned) {
                warned = true;
                CheesseyInit.e("auto move board not ready " + activity.getClass().getName());
            }
            return;
        }
        sentFen = fen;
        CheesseyInit.i("auto move " + move + " input=" + input + " fen=" + fen);
        MAIN.postDelayed(() -> retry(activity, fen, move), RETRY_MS);
    }

    private static void retry(Activity activity, String fen, String move) {
        if (!ChessySettings.active().autoMove() || activity.isFinishing()) {
            return;
        }
        String current = ChessyLive.currentFen();
        if (current == null || !current.equals(fen)) {
            return;
        }
        CheesseyInit.w("auto move retry as taps " + move);
        if (!ChessyOverlay.tap(activity, move)) {
            CheesseyInit.e("auto move taps failed " + move);
        }
    }
}
