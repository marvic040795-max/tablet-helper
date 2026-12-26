package com.tablethelper.app;

/** Расчёты без Android, чтобы их можно было проверить тестами. */
final class Logic {
    static final int SEGMENTS = 10;

    private Logic() {}

    /** Какое деление горит при системном уровне громкости index из max. */
    static int toSegment(int index, int max) {
        if (index <= 0 || max <= 0) return 0;
        return Math.max(1, Math.min(SEGMENTS, Math.round(index * (float) SEGMENTS / max)));
    }

    /** Какой системный уровень поставить для деления. */
    static int toIndex(int segment, int max) {
        int s = Math.max(0, Math.min(SEGMENTS, segment));
        if (s == 0) return 0;
        return Math.max(1, Math.round(s * (float) max / SEGMENTS));
    }

    /** 0 — заряда хватает, 1 — первый порог, 2 — второй. */
    static int stage(int level, int first, int second) {
        if (level <= second) return 2;
        return level <= first ? 1 : 0;
    }

    /**
     * Новое значение «о каком пороге уже предупредили».
     * Предупреждать нужно, когда оно выросло. Небольшие скачки процента вверх повтор не вызывают.
     */
    static int nextFired(int level, boolean charging, int first, int second, int fired) {
        if (charging || level > first + 3) return 0;
        return Math.max(fired, stage(level, first, second));
    }

    /** Порог с запасом, если планшет выключился при уровне level. 0 — совет не нужен. */
    static int suggestedFirst(int level, int first) {
        if (level < 0 || level > 40) return 0;
        int s = Math.min(50, (level + 10 + 4) / 5 * 5);
        return s > first ? s : 0;
    }
}
