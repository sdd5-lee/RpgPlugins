package org.rpg.rpgHud.pack;

import io.netty.channel.Channel;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * 마인크래프트 서버의 포트로 리소스팩을 함께 내려 준다. 서버에 들어올 수 있는 유저는 리소스팩도 받을 수 있어서,
 * 공유기에서 포트를 더 열지 않아도 된다. Paper에만 있는 기능이라 이름으로 찾는다.
 */
final class PackServer {

    private static final String NETWORK = "io.papermc.paper.network.";
    private static final String KEY = "rpghud:pack";

    /** 네트워크 스레드가 읽는다. */
    private record File(String path, byte[] data) {
    }

    private volatile File file;
    private Method remove;
    private Object key;

    /** @param path /로 시작하는 주소 */
    void serve(String path, byte[] data) {
        file = new File(path, data);
    }

    /** @throws ReflectiveOperationException Paper가 아니거나 이 기능이 바뀌었으면 */
    void start() throws ReflectiveOperationException {
        Class<?> holder = Class.forName(NETWORK + "ChannelInitializeListenerHolder");
        Class<?> listener = Class.forName(NETWORK + "ChannelInitializeListener");
        Class<?> keyType = Class.forName("net.kyori.adventure.key.Key");
        key = keyType.getMethod("key", String.class).invoke(null, KEY);
        remove = holder.getMethod("removeListener", keyType);
        Object handler = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return answer(proxy, method, args);
            ((Channel) args[0]).pipeline().addFirst(KEY, new PackHandler(this::find));
            return null;
        });
        holder.getMethod("addListener", keyType, listener).invoke(null, key, handler);
    }

    /** 지도에 넣고 빼는 데 필요한 기본 메서드. */
    private static Object answer(Object proxy, Method method, Object[] args) {
        return switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            default -> KEY;
        };
    }

    private byte[] find(String path) {
        File now = file;
        return now != null && now.path().equals(path) ? now.data() : null;
    }

    void stop() throws ReflectiveOperationException {
        remove.invoke(null, key);
    }
}
