package com.iqoo.iostheme;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** Restart only the existing SystemUI process, using the device's root manager. */
final class SystemUiRestart {
    enum Result { RESTARTED, ROOT_UNAVAILABLE, PROCESS_NOT_FOUND, WAITING_FOR_SYSTEM_UI, TIMED_OUT, FAILED }

    private static final String COMMAND = """
            [ "$(/system/bin/id -u)" = 0 ] || exit 10
            find_system_ui_pid() {
                pids=$(/system/bin/pidof com.android.systemui) || return 1
                match=
                for candidate in $pids; do
                    case "$candidate" in ''|*[!0-9]*) continue;; esac
                    [ "$candidate" -gt 1 ] || continue
                    name=$(/system/bin/tr '\\000' '\\n' < "/proc/$candidate/cmdline" | /system/bin/head -n 1)
                    [ "$name" = com.android.systemui ] || continue
                    [ -z "$match" ] || return 1
                    match=$candidate
                done
                [ -n "$match" ] && echo "$match"
            }
            pid=$(find_system_ui_pid) || exit 11
            kill -KILL "$pid" || exit 12
            ticks=0
            while [ "$ticks" -lt 15 ]; do
                /system/bin/sleep 1
                if new_pid=$(find_system_ui_pid) && [ "$new_pid" != "$pid" ]; then exit 0; fi
                ticks=$((ticks + 1))
            done
            exit 13
            """;

    private SystemUiRestart() { }

    static Result run() {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", COMMAND)
                    .redirectErrorStream(true)
                    .redirectOutput(new File("/dev/null"))
                    .start();
            process.getOutputStream().close();
            if (!process.waitFor(45, TimeUnit.SECONDS)) return Result.TIMED_OUT;
            return switch (process.exitValue()) {
                case 0 -> Result.RESTARTED;
                case 1, 10, 126, 127 -> Result.ROOT_UNAVAILABLE;
                case 11 -> Result.PROCESS_NOT_FOUND;
                case 13 -> Result.WAITING_FOR_SYSTEM_UI;
                default -> Result.FAILED;
            };
        } catch (IOException | SecurityException e) {
            return process == null ? Result.ROOT_UNAVAILABLE : Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.TIMED_OUT;
        } finally {
            if (process != null && process.isAlive()) process.destroy();
        }
    }
}
