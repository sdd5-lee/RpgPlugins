package org.rpg.rpgCore.file;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 읽기와 쓰기를 스레드 하나에서 요청한 순서대로 처리한다. 쓸 때는 임시 파일에 쓴 뒤 교체한다. */
public final class FileSaver {

    private final Logger logger;
    private final ExecutorService io;

    public FileSaver(Logger logger, String threadName) {
        this.logger = logger;
        this.io = Executors.newSingleThreadExecutor(task -> new Thread(task, threadName));
    }

    /** 앞서 요청한 저장이 끝난 뒤의 내용을 읽는다. 파일이 없으면 빈 글자. */
    public String read(Path file) throws IOException {
        try {
            return io.submit(() -> Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "").get();
        } catch (ExecutionException e) {
            throw new IOException("파일을 읽지 못했습니다: " + file, e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("파일을 읽는 중에 중단되었습니다: " + file, e);
        }
    }

    public void write(Path file, String text) {
        io.execute(() -> {
            try {
                if (file.getParent() != null) Files.createDirectories(file.getParent());
                Path temp = file.resolveSibling(file.getFileName() + ".tmp");
                Files.writeString(temp, text, StandardCharsets.UTF_8);
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                logger.log(Level.SEVERE, "저장하지 못했습니다: " + file, e);
            }
        });
    }

    /** 남은 저장을 모두 끝낸 뒤 닫는다. */
    public void close() {
        io.shutdown();
        try {
            if (!io.awaitTermination(30, TimeUnit.SECONDS)) logger.severe("30초 안에 저장을 끝내지 못했습니다.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
