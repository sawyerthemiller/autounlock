package com.autounlock.aa;

import android.app.Application;
import android.app.Instrumentation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.net.Socket;
import java.security.cert.X509Certificate;

import javax.net.ssl.SSLEngine;
import javax.net.ssl.X509ExtendedTrustManager;
import javax.net.ssl.X509TrustManager;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * Gets Android Auto past "Communication error 8 — your car's software didn't pass Android Auto
 * security checks."
 *
 * Why this works (gearhead 18.1.x):
 *   The car link is a TLS session where the phone is the SSL server with needClientAuth=true
 *   (class sqa, "CAR.GAL.SECURITY"). The head unit presents its Google Automotive Link
 *   certificate, which the phone validates with an X509TrustManager built from a keystore that
 *   holds only the GAL root (class spy). If that certificate is expired / not-yet-valid / fails
 *   the chain check, the handshake throws, sqa flips its state to 4 ("Authentication failed")
 *   and the UI shows error 8 — hence the message about the car's date and time.
 *
 *   That TrustManager (spy.a) is used ONLY for the car link, so we wrap it with one that runs the
 *   real validation but accepts the certificate even when validation fails. The TLS key exchange
 *   still happens normally, so the channel stays encrypted; we only override the trust decision for
 *   the head unit. Nothing else in Android Auto (Google API traffic, etc.) is touched.
 */
public class AaSecurityBypassHook implements IXposedHookLoadPackage {

    private static final String TAG = "AutoUnlock";
    private static final String AA_PKG = "com.google.android.projection.gearhead";
    private static final String SELF_PKG = "com.autounlock.aa";

    // Obfuscated class that builds the car-link TrustManager. Names are from gearhead 18.1.664484
    // (default package, classes.dex). An Android Auto update may rename them.
    private static final String[] KEYMANAGER_CLASSES = { "spy" };

    private static volatile boolean installed = false;

    @Override
    public void handleLoadPackage(LoadPackageParam lpparam) {
        // Our own app (when the user also adds it to the module's scope): light up the status row.
        if (SELF_PKG.equals(lpparam.packageName)) {
            try {
                XposedHelpers.findAndHookMethod(
                        SELF_PKG + ".MainActivity",
                        lpparam.classLoader,
                        "isModuleActive",
                        XC_MethodReplacement.returnConstant(true));
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": self-status hook failed: " + t);
            }
            return;
        }

        if (!AA_PKG.equals(lpparam.packageName)) {
            return;
        }
        XposedBridge.log(TAG + ": Android Auto process loading. Scheduling car-link certificate bypass.");

        // Attempt 1: immediately, with the classloader Xposed hands us. Often works; sometimes the
        // app dex classloader isn't ready this early, so we don't rely on it alone.
        tryInstall(lpparam.classLoader, "handleLoadPackage");

        // Attempt 2 (reliable): once the Application is created, re-run using the classloader taken
        // straight from the Application object — that one definitely has the app's dex.
        try {
            XposedHelpers.findAndHookMethod(
                    Instrumentation.class,
                    "callApplicationOnCreate",
                    Application.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Application app = (Application) param.args[0];
                                if (app != null && AA_PKG.equals(app.getPackageName())) {
                                    tryInstall(app.getClassLoader(), "Application.onCreate");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + ": deferred install error: " + t);
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": could not schedule deferred install: " + t);
        }
    }

    private synchronized void tryInstall(ClassLoader cl, String phase) {
        if (installed) {
            return;
        }
        if (cl == null) {
            XposedBridge.log(TAG + ": [" + phase + "] null classloader, skipping.");
            return;
        }

        boolean hookedAny = false;
        for (String className : KEYMANAGER_CLASSES) {
            Class<?> clazz = loadClass(cl, className, phase);
            if (clazz != null) {
                hookedAny |= hookConstructors(clazz, className);
            }
        }

        if (hookedAny) {
            installed = true;
            XposedBridge.log(TAG + ": [" + phase + "] bypass installed. Error 8 should no longer block the car.");
        } else {
            XposedBridge.log(TAG + ": [" + phase + "] nothing hooked yet (target class not loadable in this phase).");
        }
    }

    private Class<?> loadClass(ClassLoader cl, String name, String phase) {
        // Try the most direct routes; log which one (if any) works so we can see it in the log.
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable ignored) {
        }
        try {
            return cl.loadClass(name);
        } catch (Throwable ignored) {
        }
        try {
            return XposedHelpers.findClass(name, cl);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": [" + phase + "] could not load class '" + name + "': " + t);
        }
        return null;
    }

    private boolean hookConstructors(Class<?> clazz, String className) {
        XC_MethodHook afterCtor = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    wrapTrustManagerField(param.thisObject);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + ": failed to wrap TrustManager: " + t);
                }
            }
        };

        int hookedCtors = 0;
        for (Constructor<?> ctor : clazz.getDeclaredConstructors()) {
            try {
                XposedBridge.hookMethod(ctor, afterCtor);
                hookedCtors++;
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": could not hook constructor " + ctor + " (" + t + ")");
            }
        }
        XposedBridge.log(TAG + ": hooked " + hookedCtors + " constructor(s) of " + className + ".");
        return hookedCtors > 0;
    }

    /** Finds the X509TrustManager field on the just-built key manager and swaps in a lenient one. */
    private void wrapTrustManagerField(Object keyManager) {
        if (keyManager == null) {
            return;
        }
        for (Field field : keyManager.getClass().getDeclaredFields()) {
            if (!X509TrustManager.class.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object current = field.get(keyManager);
                if (current instanceof LenientTrustManager) {
                    return; // already wrapped
                }
                if (current instanceof X509TrustManager) {
                    LenientTrustManager lenient = new LenientTrustManager((X509TrustManager) current);
                    XposedHelpers.setObjectField(keyManager, field.getName(), lenient);
                    XposedBridge.log(TAG + ": wrapped car-link TrustManager (field '"
                            + field.getName() + "'). Head-unit certificate will now be accepted.");
                }
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": could not replace field '" + field.getName() + "': " + t);
            }
            return;
        }
        XposedBridge.log(TAG + ": no X509TrustManager field found on "
                + keyManager.getClass().getName());
    }

    /**
     * Runs the real certificate validation, but if it fails it accepts the certificate anyway
     * (logging why). Scoped to the head-unit link only. Extends X509ExtendedTrustManager so that
     * Conscrypt calls into it directly rather than wrapping it.
     */
    static final class LenientTrustManager extends X509ExtendedTrustManager {
        private final X509TrustManager delegate;
        private final X509ExtendedTrustManager extendedDelegate;

        LenientTrustManager(X509TrustManager delegate) {
            this.delegate = delegate;
            this.extendedDelegate =
                    (delegate instanceof X509ExtendedTrustManager)
                            ? (X509ExtendedTrustManager) delegate
                            : null;
        }

        private void accept(Throwable t) {
            XposedBridge.log(TAG + ": accepting head-unit certificate despite validation error: " + t);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
            try {
                delegate.checkClientTrusted(chain, authType);
            } catch (Throwable t) {
                accept(t);
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
            try {
                delegate.checkServerTrusted(chain, authType);
            } catch (Throwable t) {
                accept(t);
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) {
            try {
                if (extendedDelegate != null) {
                    extendedDelegate.checkClientTrusted(chain, authType, socket);
                } else {
                    delegate.checkClientTrusted(chain, authType);
                }
            } catch (Throwable t) {
                accept(t);
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) {
            try {
                if (extendedDelegate != null) {
                    extendedDelegate.checkServerTrusted(chain, authType, socket);
                } else {
                    delegate.checkServerTrusted(chain, authType);
                }
            } catch (Throwable t) {
                accept(t);
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {
            try {
                if (extendedDelegate != null) {
                    extendedDelegate.checkClientTrusted(chain, authType, engine);
                } else {
                    delegate.checkClientTrusted(chain, authType);
                }
            } catch (Throwable t) {
                accept(t);
            }
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {
            try {
                if (extendedDelegate != null) {
                    extendedDelegate.checkServerTrusted(chain, authType, engine);
                } else {
                    delegate.checkServerTrusted(chain, authType);
                }
            } catch (Throwable t) {
                accept(t);
            }
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return delegate.getAcceptedIssuers();
        }
    }
}
