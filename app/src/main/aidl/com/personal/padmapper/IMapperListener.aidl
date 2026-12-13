package com.personal.padmapper;

oneway interface IMapperListener {
    void onLearn(int key);
    void onEnabledChanged(boolean on);
    void onForegroundApp(String pkg);
    void onLog(String msg);
}
