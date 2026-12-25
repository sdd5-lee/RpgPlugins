package org.rpg.rpgCore.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 유저마다 파일 하나에 저장한다. 읽기, 쓰기, 보상 로그를 스레드 하나에서 요청한 순서대로 처리한다.
 * 저장 방식을 바꾸게 되면 이 클래스만 고친다.
 */
final class PlayerStore {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Path players;
    private final Path logs;
    private final Logger logger;
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> new Thread(task, "RpgCore-저장"));

    PlayerStore(Path folder, Logger logger) throws IOException {
        this.players = Files.createDirectories(folder.resolve("players"));
        this.logs = Files.createDirectories(folder.resolve("logs"));
        this.logger = logger;
    }

    /** 파일이 없으면 새 유저다. 읽지 못하면 초기값으로 덮어쓰지 않도록 예외를 던진다. */
    PlayerData load(UUID uuid) throws IOException {
        try {
            return io.submit(() -> read(uuid)).get();
        } catch (ExecutionException e) {
            throw new IOException("유저 파일을 읽지 못했습니다: " + uuid, e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("유저 파일을 읽는 중에 중단되었습니다: " + uuid, e);
        }
    }

    /** 메인 스레드에서 내용을 만들고 저장 스레드에서 쓴다. 성공하면 true로 끝난다. */
    CompletableFuture<Boolean> save(UUID uuid, PlayerData data) {
        String text = data.serialize();
        return CompletableFuture.supplyAsync(() -> attempt(uuid, () -> write(uuid, text)), io);
    }

    /** 접속하지 않은 유저의 보관함에 넣는다. */
    CompletableFuture<Boolean> addMail(UUID uuid, List<Mail> mails) {
        return CompletableFuture.supplyAsync(() -> attempt(uuid, () -> {
            PlayerData data = read(uuid);
            data.mailbox.addAll(mails);
            write(uuid, data.serialize());
        }), io);
    }

    /** 보상 로그에 한 줄을 남긴다. */
    void log(String line) {
        LocalDateTime now = LocalDateTime.now();
        io.execute(() -> {
            try {
                Files.writeString(logs.resolve("rewards-" + now.toLocalDate() + ".log"), now.format(TIME) + " " + line + System.lineSeparator(),
                        StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                logger.log(Level.SEVERE, "보상 로그를 남기지 못했습니다: " + line, e);
            }
        });
    }

    /** 남은 저장을 모두 끝낸 뒤 닫는다. */
    void close() {
        io.shutdown();
        try {
            if (!io.awaitTermination(30, TimeUnit.SECONDS)) logger.severe("30초 안에 유저 데이터 저장을 끝내지 못했습니다.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.severe("유저 데이터를 저장하는 중에 중단되었습니다.");
        }
    }

    private interface Task {
        void run() throws Exception;
    }

    private boolean attempt(UUID uuid, Task task) {
        try {
            task.run();
            return true;
        } catch (Exception e) {
            logger.log(Level.SEVERE, "유저 데이터를 저장하지 못했습니다: " + uuid, e);
            return false;
        }
    }

    private PlayerData read(UUID uuid) throws Exception {
        Path file = players.resolve(uuid + ".yml");
        return Files.notExists(file) ? new PlayerData() : new PlayerData(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 임시 파일에 다 쓴 뒤 바꿔치기해서, 쓰는 중에 서버가 꺼져도 원래 파일이 깨지지 않게 한다. */
    private void write(UUID uuid, String text) throws IOException {
        Path target = players.resolve(uuid + ".yml");
        Path temp = players.resolve(uuid + ".yml.tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
