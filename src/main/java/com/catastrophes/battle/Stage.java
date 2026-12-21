package com.catastrophes.battle;

public enum Stage {
    COLOSSUS("СТАДИЯ 1", "Колосс", "colossus", 1.00D, 0.72D),
    DOUBLE("СТАДИЯ 2", "Двойник", "double", 0.72D, 0.72D),
    WORLDS("СТАДИЯ 3", "Парад миров", "worlds", 0.72D, 0.72D),
    ESCAPE("ПОБЕГ", "Не оглядывайся", "escape", 0.72D, 0.72D),
    FACE("СТАДИЯ 4", "Лицо", "face", 0.72D, 0.45D),
    DEAD("СТАДИЯ 5", "Парад мёртвых", "dead", 0.45D, 0.45D),
    QUIET("ПЕРЕДЫШКА", "Тихая комната", "quiet", 0.45D, 0.45D),
    END_OF_WORLD("СТАДИЯ 6", "Конец света", "end1", 0.45D, 0.22D),
    HEART("СТАДИЯ 6.5", "Сердце разлома", "end2", 0.22D, 0.22D),
    OBLIVION("СТАДИЯ 7", "Забвение", "end3", 0.22D, 0.0D),
    FNF("ФИНАЛ", "Я не сдамся так просто", "", 0.0D, 0.0D),
    DECAY("РАСПАД", "Продержись", "", 0.0D, 0.0D),
    SILENCE("ТИШИНА", "", "", 0.0D, 0.0D),
    OVER("", "", "", 0.0D, 0.0D),
    SECRET("СЕКРЕТНАЯ КОНЦОВКА", "Тихий разлом", "", 0.0D, 0.0D);

    public final String label;
    public final String title;
    public final String track;
    public final double hpTop;
    public final double hpFloor;

    Stage(String label, String title, String track, double hpTop, double hpFloor) {
        this.label = label;
        this.title = title;
        this.track = track;
        this.hpTop = hpTop;
        this.hpFloor = hpFloor;
    }

    public boolean isHard() {
        return this == END_OF_WORLD || this == HEART || this == OBLIVION || this == FNF;
    }

    public static Stage byOrdinal(int i) {
        Stage[] all = values();
        return i >= 0 && i < all.length ? all[i] : COLOSSUS;
    }
}
