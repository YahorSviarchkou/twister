package com.twister.desktop;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;

/**
 * Another process for {@link DataFolderLockTest}: tries the lock of the folder in its first argument, prints {@code
 * LOCKED} or {@code REFUSED}, and keeps a taken lock until its standard input ends or it is killed.
 */
final class DataFolderLockHolder {

    private DataFolderLockHolder() {}

    public static void main(String[] args) throws IOException {
        var lock = DataFolderLock.tryAcquire(Path.of(args[0]));
        System.out.println(lock.isPresent() ? "LOCKED" : "REFUSED");
        System.out.flush();
        System.in.transferTo(OutputStream.nullOutputStream());
    }
}
