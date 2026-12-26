package org.rpg.rpgHud.pack;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.JarURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 리소스팩에 넣는 파일들. 이름은 팩 안에서의 자리다. */
public final class PackFiles {

    /** 그대로 리소스팩이 되는 폴더. */
    public static final String PACK = "pack";
    /** {@link Pictures}가 크기를 맞춰서 넣는 그림의 폴더. */
    public static final String PICTURES = "pictures";
    /** 내용이 같으면 언제 만들어도 같은 파일이 되게 한다. 그래야 유저가 다시 받지 않는다. */
    private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2000, 1, 1, 0, 0);

    private PackFiles() {
    }

    /** 플러그인 안의 폴더에 든 파일. 이름은 그 폴더 안에서의 자리다. */
    public static Map<String, byte[]> bundled(String folder) throws IOException {
        URL mark = PackFiles.class.getClassLoader().getResource(PACK + "/pack.mcmeta");
        if (mark == null) throw new IOException("플러그인 안에 리소스팩이 없습니다.");
        try {
            if (mark.openConnection() instanceof JarURLConnection jar) {
                try (FileSystem files = FileSystems.newFileSystem(Path.of(jar.getJarFileURL().toURI()))) {
                    return read(files.getPath(folder));
                }
            }
            return read(Path.of(URI.create(mark.toString())).getParent().resolveSibling(folder));
        } catch (URISyntaxException e) {
            throw new IOException(e);
        }
    }

    private static Map<String, byte[]> read(Path root) throws IOException {
        Map<String, byte[]> result = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(Files::isRegularFile).forEach(file -> {
                try {
                    result.put(root.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return result;
    }

    public static byte[] zip(Map<String, byte[]> files) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> file : new TreeMap<>(files).entrySet()) {
                ZipEntry entry = new ZipEntry(file.getKey());
                entry.setTimeLocal(FIXED_TIME);
                zip.putNextEntry(entry);
                zip.write(file.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e); // 메모리에 쓰므로 일어나지 않는다
        }
        return bytes.toByteArray();
    }

    /** 클라이언트가 받은 파일을 확인하는 값. */
    public static byte[] sha1(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-1").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
