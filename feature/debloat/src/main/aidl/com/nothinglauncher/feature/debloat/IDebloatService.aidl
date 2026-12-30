package com.nothinglauncher.feature.debloat;

interface IDebloatService {
    String disablePackageForUser0(String packageName);
    String uninstallPackageKeepDataForUser0(String packageName);
    String enablePackageForUser0(String packageName);
    String restorePackageForUser0(String packageName);
    void destroy();
}
