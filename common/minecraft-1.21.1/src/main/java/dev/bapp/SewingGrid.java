package dev.bapp;

/** Screen and container share coordinates. Menu slot indices stay loader-specific. */
public final class SewingGrid {
    private SewingGrid() {}

    public static final int WORK_X = 29, WORK_Y = 46, INV_X = 56, INV_Y = 139;
    public static final int COLUMNS = 9, ROWS = 2, PAGE = COLUMNS * ROWS;

    public static int lastPage(int size) {
        return Math.max(0, (size - 1) / PAGE);
    }

    public static int cell(int dx, int dy, int page, int size) {
        if (dx < 0
                || dx >= 20 * COLUMNS
                || dy < 0
                || dy >= 22 * ROWS
                || page < 0
                || page > lastPage(size)) {
            return -1;
        }
        int index = page * PAGE + dx / 20 + COLUMNS * (dy / 22);
        return index < size ? index : -1;
    }
}
