package com.personal.padmapper;

import com.personal.padmapper.IMapperListener;

interface IMapperService {
    void destroy() = 16777114;
    void exit() = 1;
    void setListener(IMapperListener l) = 2;
    void setConfig(String json) = 3;
    void setEnabled(boolean on) = 4;
    void setLearning(boolean on) = 5;
    String listDevices() = 6;
    boolean isEnabled() = 7;
    void startEngine() = 8;
    void stopEngine() = 9;
    String readK2er() = 10;
}
