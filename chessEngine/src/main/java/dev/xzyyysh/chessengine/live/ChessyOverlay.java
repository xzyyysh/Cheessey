package dev.xzyyysh.chessengine.live;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;

public final class ChessyOverlay {

    private static final String BOARD_VIEW = "com.chess.chessboard.view.ChessBoardView";
    private static final String TAG = "cheessy-overlay";
    private static final int STEPS = 6;
    private static final long FRAME_MS = 16L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ChessyOverlay() {
    }

    public static void update(Activity activity, List<String> moves, char turn) {
        if (activity == null || moves == null || moves.isEmpty()) {
            return;
        }
        if (!ChessySettings.active().enabled()) {
            clear(activity);
            return;
        }
        MAIN.post(() -> draw(activity, moves, turn, 0));
    }

    public static void clear(Activity activity) {
        if (activity == null) {
            return;
        }
        MAIN.post(() -> {
            View content = content(activity);
            if (content instanceof ViewGroup) {
                View view = ((ViewGroup) content).findViewWithTag(TAG);
                if (view instanceof Arrow) {
                    ((Arrow) view).setMoves(null, null);
                }
            }
        });
    }

    public static void hide(Activity activity) {
        MAIN.post(() -> {
            View content = content(activity);
            if (content instanceof ViewGroup) {
                View stale = ((ViewGroup) content).findViewWithTag(TAG);
                if (stale != null) {
                    ((ViewGroup) content).removeView(stale);
                }
            }
        });
    }

    public static boolean play(Activity activity, String move) {
        return touch(activity, move, true);
    }

    public static boolean tap(Activity activity, String move) {
        return touch(activity, move, false);
    }

    private static boolean touch(Activity activity, String move, boolean drag) {
        if (activity == null || move == null || move.length() < 4) {
            return false;
        }
        View board = board(activity.getWindow().getDecorView());
        if (board == null || !board.isShown() || board.getWidth() <= 0 || board.getHeight() <= 0) {
            return false;
        }
        int left = board.getPaddingLeft();
        int top = board.getPaddingTop();
        float size = Math.min(board.getWidth() - left - board.getPaddingRight(),
                board.getHeight() - top - board.getPaddingBottom());
        if (size <= 0) {
            return false;
        }
        float cell = size / 8f;
        boolean flip = flipped(board);
        float fromX = left + (column(move.charAt(0), flip) + 0.5f) * cell;
        float fromY = top + (row(move.charAt(1), flip) + 0.5f) * cell;
        float toX = left + (column(move.charAt(2), flip) + 0.5f) * cell;
        float toY = top + (row(move.charAt(3), flip) + 0.5f) * cell;
        if (drag) {
            drag(board, fromX, fromY, toX, toY);
        } else {
            tap(board, fromX, fromY);
            tap(board, toX, toY);
        }
        return true;
    }

    private static void drag(View board, float fromX, float fromY, float toX, float toY) {
        long start = SystemClock.uptimeMillis();
        dispatch(board, start, MotionEvent.ACTION_DOWN, fromX, fromY);
        for (int step = 1; step <= STEPS; step++) {
            float ratio = step / (float) STEPS;
            dispatch(board, start + step * FRAME_MS, MotionEvent.ACTION_MOVE,
                    fromX + (toX - fromX) * ratio, fromY + (toY - fromY) * ratio);
        }
        dispatch(board, start + (STEPS + 1) * FRAME_MS, MotionEvent.ACTION_UP, toX, toY);
    }

    private static void tap(View board, float x, float y) {
        long now = SystemClock.uptimeMillis();
        dispatch(board, now, MotionEvent.ACTION_DOWN, x, y);
        dispatch(board, now + FRAME_MS, MotionEvent.ACTION_UP, x, y);
    }

    private static void dispatch(View board, long time, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(time, time, action, x, y, 0);
        try {
            board.dispatchTouchEvent(event);
        } catch (Throwable throwable) {
            CheesseyInit.e("overlay touch failed", throwable);
        } finally {
            event.recycle();
        }
    }

    private static int column(char file, boolean flip) {
        int index = file - 'a';
        return flip ? 7 - index : index;
    }

    private static int row(char rank, boolean flip) {
        int index = rank - '1';
        return flip ? index : 7 - index;
    }

    public static boolean flipped(Activity activity) {
        if (activity == null) {
            return false;
        }
        return flipped(board(activity.getWindow().getDecorView()));
    }

    private static boolean flipped(View board) {
        if (board == null) {
            return false;
        }
        String[] methods = {"getFlipBoard", "isBoardFlipped", "isFlipped"};
        for (String name : methods) {
            try {
                Method method = board.getClass().getMethod(name);
                Object value = method.invoke(board);
                return value instanceof Boolean && (Boolean) value;
            } catch (Throwable throwable) {
            }
        }
        return false;
    }

    private static void draw(Activity activity, List<String> moves, char turn, int attempt) {
        try {
            View board = board(activity.getWindow().getDecorView());
            View root = content(activity);
            if (!(root instanceof ViewGroup) || board == null) {
                if (attempt < 20 && !activity.isFinishing()) {
                    MAIN.postDelayed(() -> draw(activity, moves, turn, attempt + 1), 250L);
                }
                return;
            }
            ViewGroup group = (ViewGroup) root;
            Arrow view = (Arrow) group.findViewWithTag(TAG);
            if (view == null) {
                view = new Arrow(activity);
                view.setTag(TAG);
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                group.addView(view, params);
            }
            boolean flip = flipped(board);
            boolean puzzle = activity.getClass().getName().contains("puzzle");
            boolean ours = (turn == 'b') == flip;
            CheesseyInit.d("overlay ours=" + ours + " flip=" + flip + " puzzle=" + puzzle
                    + " board=" + board.getWidth() + "x" + board.getHeight());
            view.setMoves(board, ours ? moves : null);
        } catch (Throwable throwable) {
            CheesseyInit.e("overlay failed", throwable);
        }
    }

    private static View content(Activity activity) {
        return activity.findViewById(android.R.id.content);
    }

    private static View board(View root) {
        List<View> found = new ArrayList<>();
        boards(root, found);
        View best = null;
        int area = 0;
        for (View view : found) {
            if (!view.isShown()) {
                continue;
            }
            int size = view.getWidth() * view.getHeight();
            if (size > area) {
                area = size;
                best = view;
            }
        }
        if (best != null) {
            return best;
        }
        return found.isEmpty() ? null : found.get(0);
    }

    private static void boards(View root, List<View> found) {
        if (root == null) {
            return;
        }
        String name = root.getClass().getName();
        if (name.equals(BOARD_VIEW) || name.endsWith(".ChessBoardView")) {
            found.add(root);
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int index = 0; index < group.getChildCount(); index++) {
                boards(group.getChildAt(index), found);
            }
        }
    }

    private static final class Arrow extends View {

        private final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shaft = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Path head = new Path();
        private boolean logged;
        private View board;
        private List<String> moves;

        private Arrow(Activity activity) {
            super(activity);
            setClickable(false);
            setFocusable(false);
            setWillNotDraw(false);
            arrow.setStyle(Paint.Style.FILL);
            arrow.setColor(ChessySettings.active().arrowColor());
            shaft.setStyle(Paint.Style.STROKE);
            shaft.setStrokeJoin(Paint.Join.MITER);
            shaft.setStrokeCap(Paint.Cap.BUTT);
            shaft.setColor(ChessySettings.active().arrowColor());
        }

        private void setMoves(View board, List<String> moves) {
            this.board = board;
            this.moves = moves;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!ChessySettings.active().enabled()) {
                postInvalidateDelayed(250L);
                return;
            }
            if (board == null || moves == null || moves.isEmpty() || !board.isShown()
                    || board.getWidth() <= 0 || board.getHeight() <= 0) {
                postInvalidateDelayed(250L);
                return;
            }
            int[] anchor = new int[2];
            int[] self = new int[2];
            board.getLocationOnScreen(anchor);
            getLocationOnScreen(self);
            float left = anchor[0] - self[0];
            float top = anchor[1] - self[1];
            float size = Math.min(board.getWidth(), board.getHeight());
            if (size <= 0) {
                return;
            }
            if (!logged) {
                logged = true;
                CheesseyInit.i("overlay board=" + board.getWidth() + "x" + board.getHeight()
                        + " self=" + getWidth() + "x" + getHeight()
                        + " pad=" + board.getPaddingLeft() + "," + board.getPaddingTop()
                        + "," + board.getPaddingRight() + "," + board.getPaddingBottom()
                        + " origin=" + left + "," + top + " cell=" + size / 8f);
            }
            float cell = size / 8f;
            boolean flip = flipped(board);
            ChessySettings settings = ChessySettings.active();
            int checkpoint = canvas.save();
            canvas.clipRect(left, top, left + size, top + size);
            float factor = settings.arrowFactor();
            int total = moves.size();
            for (int index = 0; index < total; index++) {
                String move = moves.get(index);
                if (move == null || move.length() < 4) {
                    continue;
                }
                float scale = total > 1 ? 1f - 0.5f * index / (total - 1) : 1f;
                int color = index == 0 ? settings.arrowColor() : secondary(scale);
                arrow.setColor(color);
                shaft.setColor(color);
                drawArrow(canvas, left, top, cell, factor * scale,
                        ChessyOverlay.column(move.charAt(0), flip),
                        ChessyOverlay.row(move.charAt(1), flip),
                        ChessyOverlay.column(move.charAt(2), flip),
                        ChessyOverlay.row(move.charAt(3), flip));
            }
            canvas.restoreToCount(checkpoint);
        }

        private static int secondary(float scale) {
            return ((int) (0.7f * scale * 255f) << 24) | 0x3B82F6;
        }

        private void drawArrow(Canvas canvas, float left, float top, float cell, float factor,
                               int fromColumn, int fromRow, int toColumn, int toRow) {
            float headLength = cell / 2.75f;
            float center = cell / 2.0f;
            float headWidth = (cell / 4.0f) * factor;
            float halfShaft = (cell / 8.0f) * 0.85f * factor;
            float startX = left + fromColumn * cell + center;
            float startY = top + fromRow * cell + center;
            float endX = left + toColumn * cell + center;
            float endY = top + toRow * cell + center;
            float cornerX = 0f;
            float cornerY = 0f;
            boolean bent = knight(fromColumn, fromRow, toColumn, toRow);
            if (bent) {
                int cornerColumn = Math.abs(fromRow - toRow) == 1 ? toColumn : fromColumn;
                int cornerRow = Math.abs(fromRow - toRow) == 1 ? fromRow : toRow;
                cornerX = left + cornerColumn * cell + center;
                cornerY = top + cornerRow * cell + center;
            }
            float lastX = bent ? cornerX : startX;
            float lastY = bent ? cornerY : startY;
            float deltaX = endX - lastX;
            float deltaY = endY - lastY;
            float length = (float) Math.hypot(deltaX, deltaY);
            if (length < headLength) {
                return;
            }
            float baseX = endX - deltaX / length * headLength;
            float baseY = endY - deltaY / length * headLength;
            path.reset();
            path.moveTo(startX, startY);
            if (bent) {
                path.lineTo(cornerX, cornerY);
            }
            path.lineTo(baseX, baseY);
            shaft.setStrokeWidth(halfShaft * 2f);
            canvas.drawPath(path, shaft);
            head.reset();
            head.moveTo(headLength, 0f);
            head.lineTo(0f, -headWidth);
            head.lineTo(0f, headWidth);
            head.close();
            Matrix matrix = new Matrix();
            matrix.postRotate((float) (Math.atan2(deltaY, deltaX) * 180.0 / Math.PI));
            matrix.postTranslate(baseX, baseY);
            head.transform(matrix);
            canvas.drawPath(head, arrow);
        }

        private static boolean knight(int fromColumn, int fromRow, int toColumn, int toRow) {
            int columns = Math.abs(fromColumn - toColumn);
            int rows = Math.abs(fromRow - toRow);
            return (columns == 2 && rows == 1) || (columns == 1 && rows == 2);
        }

    }
}
