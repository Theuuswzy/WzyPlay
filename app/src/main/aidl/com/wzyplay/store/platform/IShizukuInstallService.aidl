package com.wzyplay.store.platform;

import android.os.ParcelFileDescriptor;

interface IShizukuInstallService {
    void destroy() = 16777114;
    String installApk(in ParcelFileDescriptor apk, long sizeBytes) = 1;
}
