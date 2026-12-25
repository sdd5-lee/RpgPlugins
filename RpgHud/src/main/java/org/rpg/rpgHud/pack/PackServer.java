package org.rpg.rpgHud.pack;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 리소스팩 파일 하나만 내려 주는 작은 웹 서버. */
final class PackServer {

    private static final int THREADS = 8;
    /** 요청을 보내다 만 연결을 끊는 시간(초). JDK의 웹 서버가 처음 켜질 때 읽는다. */
    private static final String REQUEST_TIME = "sun.net.httpserver.maxReqTime";

    private final HttpServer server;
    private final ExecutorService threads;

    PackServer(int port) throws IOException {
        if (System.getProperty(REQUEST_TIME) == null) System.setProperty(REQUEST_TIME, "10");
        server = HttpServer.create(new InetSocketAddress(port), 0);
        threads = Executors.newFixedThreadPool(THREADS, task -> {
            Thread thread = new Thread(task, "RpgHud 리소스팩");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(threads);
        server.createContext("/", exchange -> answer(exchange, null));
        server.start();
    }

    /** @param path /로 시작하는 주소 */
    void serve(String path, byte[] file) {
        server.createContext(path, exchange -> answer(exchange, exchange.getRequestURI().getPath().equals(path) ? file : null));
    }

    private static void answer(HttpExchange exchange, byte[] file) throws IOException {
        try (exchange) {
            boolean head = exchange.getRequestMethod().equals("HEAD");
            if (file == null || !head && !exchange.getRequestMethod().equals("GET")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            exchange.sendResponseHeaders(200, head ? -1 : file.length);
            if (head) return;
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(file);
            }
        }
    }

    void stop() {
        server.stop(0);
        threads.shutdownNow();
    }
}
