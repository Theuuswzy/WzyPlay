package com.wzyplay.store.platform;

import android.os.ParcelFileDescriptor;

interface IShizukuInstallService {
    String installApk(in ParcelFileDescriptor apk, long sizeBytes);
}
