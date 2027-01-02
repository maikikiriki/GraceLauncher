package com.galaxyrio.gracelauncher.shizuku;

// Bounded app actions only: the action is an enum ordinal defined by
// ShizukuAppAction and the package name is validated on both sides.
// There is deliberately no arbitrary shell entry point.
interface IVistaShizukuService {
    int runAction(int action, String packageName) = 1;
    void destroy() = 16777114;
}
