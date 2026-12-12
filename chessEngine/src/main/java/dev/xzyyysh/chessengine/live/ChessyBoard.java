package dev.xzyyysh.chessengine.live;

import android.app.Activity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import dev.xzyyysh.chessengine.CheesseyInit;

public final class ChessyBoard {

    private static final String MOVE = "com.chess.chessboard.n";
    private static final String MOVE_BASE = "com.chess.chessboard.l";
    private static final String POSITION = "com.chess.chessboard.variants.e";
    private static final String POSITION_INDEX = "com.chess.chessboard.variants.PositionExtKt";
    private static final String VERIFICATION = "com.chess.chessboard.vm.movesinput.MoveVerification";
    private static final String VERIFICATION_TYPE = "com.chess.chessboard.vm.movesinput.f0";
    private static final String SQUARE_FACTORY = "com.chess.chessboard.s$a";
    private static final String SQUARE = "com.chess.chessboard.s";
    private static final String STATE = "getState";

    private static volatile String lastStage;

    private ChessyBoard() {
    }

    public static boolean play(Activity activity, Object model, String move) {
        if (activity == null || model == null || move == null || move.length() < 4) {
            return false;
        }
        if (move.length() > 4) {
            return missing("promotion " + move);
        }
        try {
            ClassLoader loader = model.getClass().getClassLoader();
            Object state = call(model, STATE);
            Object position = state == null ? null : call(state, "getPosition");
            if (position == null) {
                return missing("position");
            }
            Object from = square(loader, move.charAt(0), move.charAt(1));
            Object to = square(loader, move.charAt(2), move.charAt(3));
            if (from == null || to == null) {
                return missing("square");
            }
            Class<?> squareType = loader.loadClass(SQUARE);
            Object value = loader.loadClass(MOVE).getConstructor(squareType, squareType)
                    .newInstance(from, to);
            Class<?> verification = loader.loadClass(VERIFICATION);
            Method submit = submit(model.getClass(), loader.loadClass(MOVE_BASE), verification);
            if (submit == null) {
                return missing("submit on " + model.getClass().getName());
            }
            int index = (Integer) loader.loadClass(POSITION_INDEX)
                    .getMethod("e", loader.loadClass(POSITION)).invoke(null, position);
            Object check = loader.loadClass(VERIFICATION_TYPE).getConstructor(int.class)
                    .newInstance(index);
            submit.setAccessible(true);
            submit.invoke(model, value, check, false);
            return true;
        } catch (Throwable throwable) {
            CheesseyInit.e("board move failed " + move, throwable);
            return false;
        }
    }

    private static Method submit(Class<?> type, Class<?> move, Class<?> verification) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getReturnType() != void.class) {
                    continue;
                }
                Class<?>[] types = method.getParameterTypes();
                if (types.length == 3 && types[0] == move && types[1] == verification
                        && types[2] == boolean.class) {
                    return method;
                }
            }
        }
        return null;
    }

    private static Object call(Object target, String name) {
        for (Class<?> current = target.getClass(); current != null && current != Object.class;
             current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name);
                method.setAccessible(true);
                return method.invoke(target);
            } catch (NoSuchMethodException ignored) {
                continue;
            } catch (Throwable throwable) {
                return null;
            }
        }
        return null;
    }

    private static Object square(ClassLoader loader, char file, char rank) {
        try {
            Class<?> factory = loader.loadClass(SQUARE_FACTORY);
            Method create = factory.getMethod("a", int.class, int.class, boolean.class);
            int fileIndex = file - 'a';
            int rankIndex = rank - '1';
            for (int fileSlot : new int[]{fileIndex, 7 - fileIndex}) {
                for (int rankSlot : new int[]{rankIndex, 7 - rankIndex}) {
                    Object square = create.invoke(null, fileSlot, rankSlot, false);
                    if (matches(square, fileIndex + 1, rankIndex + 1)) {
                        return square;
                    }
                }
            }
            return null;
        } catch (Throwable throwable) {
            CheesseyInit.e("board square failed " + file + rank, throwable);
            return null;
        }
    }

    private static boolean matches(Object square, int column, int row) {
        if (square == null) {
            return false;
        }
        try {
            Field file = square.getClass().getField("a");
            Field rank = square.getClass().getField("b");
            Object fileValue = file.get(square);
            Object rankValue = rank.get(square);
            return value(fileValue) == column && value(rankValue) == row;
        } catch (Throwable throwable) {
            return false;
        }
    }

    private static int value(Object constant) throws Exception {
        return (int) constant.getClass().getMethod("a").invoke(constant);
    }

    private static boolean missing(String stage) {
        if (!stage.equals(lastStage)) {
            lastStage = stage;
            CheesseyInit.w("board input unavailable: " + stage);
        }
        return false;
    }
}
