package io.youfy.foundation;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

/** The non-inheritable handle stays open for the JVM lifetime. */
final class WindowsProcessJob {
    private static final int EXTENDED_LIMIT_INFORMATION = 9;
    private static final int KILL_ON_JOB_CLOSE = 0x2000;
    // JOBOBJECT_EXTENDED_LIMIT_INFORMATION for the Windows x64 ABI.
    private static final int EXTENDED_LIMIT_SIZE = 144;
    private static final int LIMIT_FLAGS_OFFSET = 16;

    private WindowsProcessJob() {}

    static void containCurrentProcess() {
        if (!com.sun.jna.Platform.isWindows() || Native.POINTER_SIZE != 8) {
            throw new IllegalStateException("A contenção de processos exige Windows x64.");
        }
        var kernel = Native.load("kernel32", Kernel.class);
        Pointer job = kernel.CreateJobObjectW(null, null);
        if (job == null) throw new IllegalStateException("Não foi possível criar o Job Object.");
        try (var limits = new Memory(EXTENDED_LIMIT_SIZE)) {
            limits.clear();
            limits.setInt(LIMIT_FLAGS_OFFSET, KILL_ON_JOB_CLOSE);
            if (!kernel.SetInformationJobObject(job, EXTENDED_LIMIT_INFORMATION, limits, EXTENDED_LIMIT_SIZE) ||
                !kernel.AssignProcessToJobObject(job, kernel.GetCurrentProcess())) {
                kernel.CloseHandle(job);
                throw new IllegalStateException("Não foi possível associar o backend ao Job Object.");
            }
        }
    }

    public interface Kernel extends StdCallLibrary {
        Pointer CreateJobObjectW(Pointer attributes, Pointer name);
        boolean SetInformationJobObject(Pointer job, int type, Pointer data, int size);
        boolean AssignProcessToJobObject(Pointer job, Pointer process);
        Pointer GetCurrentProcess();
        boolean CloseHandle(Pointer handle);
    }
}
