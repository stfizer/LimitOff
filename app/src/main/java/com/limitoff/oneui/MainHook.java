package com.limitoff.oneui;

import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import android.view.WindowManager;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * LimitOff - OneUI 9 restriction removal module, built on libxposed API 102.
 * Runs in system_server (android process).
 */
public class MainHook extends XposedModule {

    private static final String TAG = "LimitOff";
    private static final int FLAG_SECURE = 0x2000;

    public static final String K_DOWNGRADE = "allow_downgrade";
    public static final String K_SIGN = "remove_sign_verify";
    public static final String K_SHARED = "disable_share_user";
    public static final String K_AASA = "remove_aasa_limit";
    public static final String K_SCREENSHOT = "allow_screenshot";

    private SharedPreferences prefs;
    private ClassLoader hostCl;

    @Override
    public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        hostCl = param.getClassLoader();
        try {
            prefs = getRemotePreferences("conf");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "getRemotePreferences failed: " + t);
        }
        log(Log.INFO, TAG, "system_server starting, sdk=" + Build.VERSION.SDK_INT);

        if (enabled(K_DOWNGRADE)) hookDowngrade();
        if (enabled(K_SIGN)) hookSignature();
        if (enabled(K_SHARED)) hookSharedUser();
        if (enabled(K_AASA)) hookAasa();
        if (enabled(K_SCREENSHOT)) hookFlagSecure();
    }

    private boolean enabled(String key) {
        if (prefs == null) return true;
        try {
            return prefs.getBoolean(key, true);
        } catch (Throwable t) {
            return true;
        }
    }

    // ------------------------------------------------------------------ helpers

    private Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, hostCl);
        } catch (Throwable t) {
            return null;
        }
    }

    private void hook(Executable e, XposedInterface.Hooker hooker) {
        if (e == null) return;
        try {
            hook(e).intercept(hooker);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "hook failed: " + e + " -> " + t);
        }
    }

    private void deopt(Executable e) {
        if (e == null) return;
        try {
            deoptimize(e);
        } catch (Throwable ignore) {
        }
    }

    private void hookReturn(Executable e, final Object value) {
        hook(e, chain -> value);
    }

    // ---------------------------------------------------------------- downgrade

    private void hookDowngrade() {
        Class<?> utils = loadClass("com.android.server.pm.PackageManagerServiceUtils");
        if (utils == null) {
            log(Log.WARN, TAG, "downgrade: PackageManagerServiceUtils not found");
            return;
        }
        // Android 17 / OneUI 9
        try {
            Class<?> lite = loadClass("android.content.pm.PackageInfoLite");
            Method m = utils.getDeclaredMethod("checkDowngrade",
                    long.class, int.class, String[].class, int[].class, lite);
            deopt(m);
            hookReturn(m, null);
            log(Log.INFO, TAG, "downgrade: hooked SDK37 checkDowngrade(5 args)");
        } catch (Throwable t) {
            log(Log.WARN, TAG, "downgrade SDK37 not found: " + t);
        }
        // Fallbacks
        for (String arg : new String[]{
                "com.android.server.pm.pkg.AndroidPackage",
                "com.android.server.pm.PackageSetting",
                "com.android.internal.pm.parsing.pkg.AndroidPackage"}) {
            try {
                Class<?> c = loadClass(arg);
                Class<?> lite = loadClass("android.content.pm.PackageInfoLite");
                if (c == null || lite == null) continue;
                Method m = utils.getDeclaredMethod("checkDowngrade", c, lite);
                deopt(m);
                hookReturn(m, null);
                log(Log.INFO, TAG, "downgrade: hooked fallback " + arg);
            } catch (Throwable ignore) {
            }
        }
    }

    // ------------------------------------------------------- signature / system

    private void hookSignature() {
        Class<?> signingDetails = loadClass("android.content.pm.SigningDetails");
        if (signingDetails != null) {
            for (Method m : signingDetails.getDeclaredMethods()) {
                if ("checkCapability".equals(m.getName()) && m.getParameterCount() == 2
                        && m.getParameterTypes()[1] == int.class) {
                    deopt(m);
                    hook(m, chain -> {
                        int cap = (Integer) chain.getArg(1);
                        if (cap != 4 && cap != 16) return true;
                        return chain.proceed();
                    });
                } else if ("hasCommonAncestor".equals(m.getName())) {
                    deopt(m);
                    hook(m, chain -> {
                        if (calledFromSignatureCheck()) return true;
                        return chain.proceed();
                    });
                }
            }
            log(Log.INFO, TAG, "signature: hooked SigningDetails");
        }

        Class<?> helper = loadClass("com.android.server.pm.InstallPackageHelper");
        if (helper != null) {
            for (Method m : helper.getDeclaredMethods()) {
                if ("doesSignatureMatchForPermissions".equals(m.getName())) {
                    hook(m, chain -> {
                        Object r = chain.proceed();
                        if (Boolean.FALSE.equals(r)) {
                            try {
                                Object pkgName = chain.getArg(1).getClass()
                                        .getMethod("getPackageName").invoke(chain.getArg(1));
                                if (pkgName != null && pkgName.equals(chain.getArg(0))) return true;
                            } catch (Throwable ignore) {
                            }
                        }
                        return r;
                    });
                }
            }
            log(Log.INFO, TAG, "signature: hooked doesSignatureMatchForPermissions");
        }
    }

    private static boolean calledFromSignatureCheck() {
        for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
            String m = e.getMethodName();
            if (m.contains("verifySignatures") || m.contains("reconcilePackages")
                    || m.contains("scanPackage") || m.contains("preparePackage")) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------- shared user

    private void hookSharedUser() {
        Class<?> utils = loadClass("com.android.server.pm.PackageManagerServiceUtils");
        Class<?> signingDetails = loadClass("android.content.pm.SigningDetails");
        Class<?> sharedUser = loadClass("com.android.server.pm.SharedUserSetting");
        if (utils != null && signingDetails != null && sharedUser != null) {
            try {
                Method m = utils.getDeclaredMethod("canJoinSharedUserId",
                        String.class, signingDetails, sharedUser, int.class);
                deopt(m);
                hookReturn(m, true);
                log(Log.INFO, TAG, "sharedUser: hooked canJoinSharedUserId");
            } catch (Throwable t) {
                log(Log.WARN, TAG, "canJoinSharedUserId hook failed: " + t);
            }
        }
        Class<?> rpu = loadClass("com.android.server.pm.ReconcilePackageUtils");
        if (rpu != null) {
            try {
                Method m = rpu.getDeclaredMethod("reconcilePackages", java.util.List.class,
                        java.util.Map.class, java.util.Map.class,
                        loadClass("com.android.server.pm.SharedLibrariesImpl"),
                        loadClass("com.android.server.pm.KeySetManagerService"),
                        loadClass("com.android.server.pm.Settings"),
                        loadClass("com.android.server.SystemConfig"));
                deopt(m);
            } catch (Throwable ignore) {
            }
            try {
                Field f = rpu.getDeclaredField("ALLOW_NON_PRELOADS_SYSTEM_SHAREDUIDS");
                f.setAccessible(true);
                try {
                    Field af = Field.class.getDeclaredField("accessFlags");
                    af.setAccessible(true);
                    af.setInt(f, af.getInt(f) & ~Modifier.FINAL);
                } catch (Throwable ignore) {
                }
                f.set(null, true);
                log(Log.INFO, TAG, "sharedUser: ALLOW_NON_PRELOADS_SYSTEM_SHAREDUIDS = true");
            } catch (Throwable t) {
                log(Log.WARN, TAG, "ALLOW_NON_PRELOADS_SYSTEM_SHAREDUIDS failed: " + t);
            }
        }
    }

    // -------------------------------------------------------------------- AASA

    private void hookAasa() {
        Class<?> asks = loadClass("com.android.server.asks.ASKSManagerService");
        if (asks == null) {
            log(Log.WARN, TAG, "aasa: ASKSManagerService not found");
            return;
        }
        // 0 == allowed. Skip the original method to avoid calling the AASA provider.
        for (Method m : asks.getDeclaredMethods()) {
            if ("checkUnknownSourcePackage".equals(m.getName())) {
                deopt(m);
                hook(m, chain -> {
                    log(Log.INFO, TAG, "aasa: bypass checkUnknownSourcePackage");
                    return 0;
                });
            } else if ("isTrustedStore".equals(m.getName())) {
                hook(m, chain -> true);
            }
        }
        log(Log.INFO, TAG, "aasa: hooked ASKSManagerService");
    }

    // ------------------------------------------------------------- FLAG_SECURE

    private void hookFlagSecure() {
        XposedInterface.Hooker strip = chain -> {
            Object[] args = chain.getArgs().toArray();
            for (Object arg : args) {
                if (arg instanceof WindowManager.LayoutParams) {
                    WindowManager.LayoutParams lp = (WindowManager.LayoutParams) arg;
                    if ((lp.flags & FLAG_SECURE) != 0) {
                        lp.flags &= ~FLAG_SECURE;
                    }
                }
            }
            return chain.proceed(args);
        };
        Class<?> wms = loadClass("com.android.server.wm.WindowManagerService");
        if (wms != null) {
            for (Method m : wms.getDeclaredMethods()) {
                if ("addWindow".equals(m.getName())) hook(m, strip);
            }
            log(Log.INFO, TAG, "screenshot: hooked WindowManagerService.addWindow");
        }
        Class<?> ws = loadClass("com.android.server.wm.WindowState");
        if (ws != null) {
            for (Constructor<?> c : ws.getDeclaredConstructors()) {
                hook(c, strip);
            }
            log(Log.INFO, TAG, "screenshot: hooked WindowState constructors");
        }
    }
}
