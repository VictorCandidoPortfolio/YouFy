package io.youfy.storage;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

final class WindowsFileIdentity {
    private static final int SHARE_READ_WRITE = 3;
    private static final int OPEN_EXISTING = 3;
    private static final int OPEN_REPARSE_POINT = 0x00200000;
    private static final int BACKUP_SEMANTICS = 0x02000000;
    private static final int REPARSE_POINT = 0x400;
    private static final int DELETE_ACCESS = 0x00010000;
    private static final int FILE_DISPOSITION_INFO = 4;
    private static final Kernel KERNEL = Native.load("kernel32", Kernel.class);

    static boolean localVolume(Path root) {
        int driveType = KERNEL.GetDriveTypeW(new WString(root.toString()));
        return driveType == 2 || driveType == 3;
    }

    static HeldPath hold(Path path) throws IOException {
        var held = new HeldPath();
        try {
            Path component = path.getRoot();
            held.add(component);
            for (Path name : path) {
                component = component.resolve(name);
                held.add(component);
            }
            return held;
        } catch (IOException | RuntimeException error) {
            held.close();
            throw error;
        }
    }

    static void delete(Path path, String expectedIdentity) throws IOException {
        try (var parent = hold(path.getParent()); var entry = new HeldPath(); var disposition = new Memory(1)) {
            Pointer handle = entry.add(path, DELETE_ACCESS);
            if (!expectedIdentity.equals(entry.identity())) throw new StoragePaths.Failure("UNSAFE_PATH");
            disposition.setByte(0, (byte) 1);
            if (!KERNEL.SetFileInformationByHandle(handle, FILE_DISPOSITION_INFO, disposition, 1)) {
                throw new IOException("CLEANUP_FAILED");
            }
        }
    }

    static final class HeldPath implements AutoCloseable {
        private final List<Pointer> handles = new ArrayList<>();
        private String identity;

        private void add(Path path) throws IOException {
            add(path, 0);
        }

        private Pointer add(Path path, int access) throws IOException {
            Pointer handle = KERNEL.CreateFileW(new WString(path.toString()), access, SHARE_READ_WRITE, null,
                OPEN_EXISTING, OPEN_REPARSE_POINT | BACKUP_SEMANTICS, null);
            if (handle == null || Pointer.nativeValue(handle) == -1) throw new IOException("PATH_UNAVAILABLE");
            handles.add(handle);
            try (var info = new Memory(52)) {
                if (!KERNEL.GetFileInformationByHandle(handle, info) || (info.getInt(0) & REPARSE_POINT) != 0) {
                    throw new IOException("UNSAFE_PATH");
                }
                identity = "%08x:%08x%08x:%08x%08x".formatted(info.getInt(28), info.getInt(44), info.getInt(48),
                    info.getInt(8), info.getInt(4));
            }
            return handle;
        }

        String identity() { return identity; }

        @Override public void close() {
            for (var handle : handles.reversed()) KERNEL.CloseHandle(handle);
        }
    }

    public interface Kernel extends StdCallLibrary {
        Pointer CreateFileW(WString name, int access, int share, Pointer security, int creation, int flags, Pointer template);
        boolean GetFileInformationByHandle(Pointer handle, Pointer information);
        boolean CloseHandle(Pointer handle);
        int GetDriveTypeW(WString root);
        boolean SetFileInformationByHandle(Pointer handle, int informationClass, Pointer information, int size);
    }
}
