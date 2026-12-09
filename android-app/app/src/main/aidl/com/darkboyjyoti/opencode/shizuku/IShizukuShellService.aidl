package com.darkboyjyoti.opencode.shizuku;

interface IShizukuShellService {
    void destroy() = 16777114;
    int getUid() = 1;
    String exec(String command, int timeoutSec, int maxOutputBytes) = 2;
}
