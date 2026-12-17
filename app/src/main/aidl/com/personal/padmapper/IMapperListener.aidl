package com.personal.padmapper;

oneway interface IMapperListener {
    void onLearn(int key);
    void onEnabledChanged(boolean on);
    void onForegroundApp(String pkg);
    void onLog(String msg);
    /** 오버레이(떠있는 버튼/배치 표시) 숨기기·보이기 전용 단축키가 눌렸을 때 */
    void onOverlayToggleRequested();
}
