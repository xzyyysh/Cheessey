package dev.xzyyysh.chessengine.live;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import dev.xzyyysh.chessengine.CheesseyInit;

public final class ChessyBoard {

    private static final String BOARD_VIEW = "com.chess.chessboard.view.ChessBoardView";
    private static final String BOARD_DEPS = "com.chess.chessboard.view.ChessBoardView$a";
    private static final String SQUARE_FACTORY = "com.chess.chessboard.s$a";
    private static final String SQUARE = "com.chess.chessboard.s";
    private static final String DEPENDENCIES = "getDependencies$cbview_release";
    private static final String INPUT = "com.chess.chessboard.vm.a";

    private static volatile String lastStage;

    private ChessyBoard() {
    }

    public static boolean play(Activity activity, String move) {
        if (activity == null || move == null || move.length() < 4) {
            return false;
        }
        try {
            View board = board(activity.getWindow().getDecorView());
            if (board == null || !board.isShown()) {
                return missing("board");
            }
            ClassLoader loader = board.getClass().getClassLoader();
            Object input = input(board, loader);
            if (input == null) {
                return missing("handler");
            }
            Class<?> squareType = loader.loadClass(SQUARE);
            Method tap = tap(input.getClass(), squareType);
            if (tap == null) {
                return missing("tap on " + input.getClass().getName());
            }
            Field selection = selection(input.getClass(), squareType);
            Field[] coordinates = coordinates(input.getClass());
            if (selection == null || coordinates == null) {
                return missing("state on " + input.getClass().getName());
            }
            Object from = square(loader, move.charAt(0), move.charAt(1));
            Object to = square(loader, move.charAt(2), move.charAt(3));
            if (from == null || to == null) {
                return missing("square");
            }
            tap.setAccessible(true);
            selection.setAccessible(true);
            selection.set(input, from);
            for (Field coordinate : coordinates) {
                coordinate.setAccessible(true);
                coordinate.setFloat(input, 0f);
            }
            return (Boolean) tap.invoke(input, to, 0f, 0f);
        } catch (Throwable throwable) {
            CheesseyInit.e("board input failed", throwable);
            return false;
        }
    }

    private static Field selection(Class<?> type, Class<?> square) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (field.getType() == square) {
                    return field;
                }
            }
        }
        return null;
    }

    private static Field[] coordinates(Class<?> type) {
        List<Field> found = new ArrayList<>();
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (field.getType() == float.class) {
                    found.add(field);
                }
            }
        }
        return found.size() == 2 ? new Field[]{found.get(0), found.get(1)} : null;
    }

    private static boolean missing(String stage) {
        if (!stage.equals(lastStage)) {
            lastStage = stage;
            CheesseyInit.w("board input unavailable: " + stage);
        }
        return false;
    }

    private static Object input(View board, ClassLoader loader) throws Exception {
        Object dependencies = board.getClass().getMethod(DEPENDENCIES).invoke(board);
        if (dependencies == null) {
            return null;
        }
        for (Method method : loader.loadClass(BOARD_DEPS).getMethods()) {
            if (method.getParameterCount() == 0 && INPUT.equals(method.getReturnType().getName())) {
                return method.invoke(dependencies);
            }
        }
        return null;
    }

    private static Method tap(Class<?> type, Class<?> square) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getReturnType() != boolean.class) {
                    continue;
                }
                Class<?>[] types = method.getParameterTypes();
                if (types.length == 3 && types[0] == square && types[1] == float.class
                        && types[2] == float.class) {
                    return method;
                }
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
        return best == null && found.isEmpty() ? null : (best == null ? found.get(0) : best);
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
}
