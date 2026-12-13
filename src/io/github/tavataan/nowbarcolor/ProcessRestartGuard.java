package io.github.tavataan.nowbarcolor;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure Java security validator for unprivileged cross-process restarts of SystemUI / AODService
 * dispatched via authenticated LSPosed hooks.
 */
public final class ProcessRestartGuard {

    public static final String MODULE_PACKAGE = "io.github.tavataan.nowbarcolor";
    public static final String PKG_SYSTEMUI = "com.android.systemui";
    public static final String PKG_AOD_SERVICE = "com.samsung.android.app.aodservice";
    public static final String PKG_CLOCKPACK = "com.samsung.android.app.clockpack";

    public static final String ACTION_RESTART_PROCESS = MODULE_PACKAGE + ".ACTION_RESTART_PROCESS";
    public static final String ACTION_AUTH_TOKEN = MODULE_PACKAGE + ".AUTH_TOKEN";

    public static final String EXTRA_CALLER_TOKEN = "caller_token";
    public static final String EXTRA_TARGET_PACKAGE = "target_package";
    public static final String EXTRA_SENT_ELAPSED_MS = "sent_elapsed_ms";

    public static final String SETTING_SYSUI_HOOK_INIT_MS = "nowbar_sysui_hook_init_ms";

    public static final long FRESHNESS_WINDOW_MS = 5_000L;
    public static final long SYSTEMUI_BOOT_COOLDOWN_MS = 35_000L;
    public static final long AOD_BOOT_COOLDOWN_MS = 5_000L;
    public static final long BOOT_COOLDOWN_MS = SYSTEMUI_BOOT_COOLDOWN_MS;
    public static final long SYSTEMUI_DELAY_MS = 250L;
    public static final long KILL_DELAY_MS = 60L;
    public static final long BUTTON_COOLDOWN_MS = 2_500L;

    public static final class ValidationResult {
        public final boolean allowed;
        public final String rejectReason;

        private ValidationResult(boolean allowed, String rejectReason) {
            this.allowed = allowed;
            this.rejectReason = rejectReason;
        }

        static ValidationResult allow() {
            return new ValidationResult(true, null);
        }

        static ValidationResult reject(String reason) {
            return new ValidationResult(false, reason);
        }
    }

    private ProcessRestartGuard() {
    }

    public static boolean isAodOrClockPackPackage(String pkg) {
        return PKG_AOD_SERVICE.equals(pkg) || PKG_CLOCKPACK.equals(pkg);
    }

    public static boolean isSupportedTargetPackage(String pkg) {
        return PKG_SYSTEMUI.equals(pkg) || isAodOrClockPackPackage(pkg);
    }

    public static long resolveBootCooldownMs(String receiverPackage) {
        return PKG_SYSTEMUI.equals(receiverPackage)
                ? SYSTEMUI_BOOT_COOLDOWN_MS
                : AOD_BOOT_COOLDOWN_MS;
    }

    /**
     * Computes remaining seconds until {@link #SYSTEMUI_BOOT_COOLDOWN_MS} clears.
     * Returns 0 if elapsed timestamp is absent or predates current boot ({@code hookInitElapsedMs > nowElapsedMs}).
     */
    public static int computeRemainingCooldownSeconds(long hookInitElapsedMs, long nowElapsedMs) {
        if (hookInitElapsedMs <= 0L || nowElapsedMs <= 0L || hookInitElapsedMs > nowElapsedMs) {
            return 0;
        }
        long elapsedSinceInit = nowElapsedMs - hookInitElapsedMs;
        long remainingMs = SYSTEMUI_BOOT_COOLDOWN_MS - elapsedSinceInit;
        if (remainingMs <= 0L) {
            return 0;
        }
        return (int) ((remainingMs + 999L) / 1000L);
    }

    /**
     * Validates an incoming restart broadcast strictly before touching the single-execution guard.
     */
    public static ValidationResult validate(
            String action,
            String targetPackage,
            String receiverPackage,
            String creatorPackage,
            int creatorUid,
            int expectedModuleUid,
            long sentElapsedMs,
            long nowElapsedMs,
            long processHookInitElapsedMs,
            AtomicBoolean singleExecutionGuard) {

        if (!ACTION_RESTART_PROCESS.equals(action)) {
            return ValidationResult.reject("invalid_action");
        }
        if (!isSupportedTargetPackage(receiverPackage)) {
            return ValidationResult.reject("unsupported_receiver");
        }
        if (!receiverPackage.equals(targetPackage)) {
            return ValidationResult.reject("target_mismatch");
        }
        if (!MODULE_PACKAGE.equals(creatorPackage)) {
            return ValidationResult.reject("invalid_creator_package");
        }
        if (creatorUid <= 0 || expectedModuleUid <= 0 || creatorUid != expectedModuleUid) {
            return ValidationResult.reject("uid_mismatch");
        }
        if (sentElapsedMs <= 0L || nowElapsedMs <= 0L) {
            return ValidationResult.reject("invalid_timestamp");
        }
        if (Math.abs(nowElapsedMs - sentElapsedMs) > FRESHNESS_WINDOW_MS) {
            return ValidationResult.reject("stale_or_future_timestamp");
        }
        long requiredCooldownMs = resolveBootCooldownMs(receiverPackage);
        if (processHookInitElapsedMs <= 0L
                || processHookInitElapsedMs > nowElapsedMs
                || (nowElapsedMs - processHookInitElapsedMs) < requiredCooldownMs) {
            return ValidationResult.reject("boot_cooldown_active");
        }
        if (singleExecutionGuard == null || !singleExecutionGuard.compareAndSet(false, true)) {
            return ValidationResult.reject("duplicate_request");
        }
        return ValidationResult.allow();
    }
}
