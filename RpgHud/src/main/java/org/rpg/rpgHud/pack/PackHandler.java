package org.rpg.rpgHud.pack;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/**
 * 새 연결의 첫 글자를 보고, 웹 요청이면 리소스팩을 보내고 끊는다. 마인크래프트의 연결이면 손대지 않고 넘긴다.
 * 마인크래프트의 첫 패킷은 두 번째 바이트가 항상 0이라 "GET "과 헷갈리지 않는다.
 */
final class PackHandler extends ChannelInboundHandlerAdapter {

    private static final byte[] GET = "GET ".getBytes(StandardCharsets.US_ASCII);
    private static final String END = "\r\n\r\n";
    private static final int MAX_REQUEST = 8192;

    private final Function<String, byte[]> files;
    private ByteBuf received = Unpooled.EMPTY_BUFFER;
    private boolean answered;

    /** @param files 주소를 받아 파일을 돌려준다. 없으면 null. 네트워크 스레드에서 부른다 */
    PackHandler(Function<String, byte[]> files) {
        this.files = files;
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        if (!(message instanceof ByteBuf bytes)) {
            context.fireChannelRead(message);
            return;
        }
        if (answered) {
            bytes.release();
            return;
        }
        received = Unpooled.wrappedBuffer(received, bytes);
        if (!isRequest()) {
            ByteBuf all = received;
            received = Unpooled.EMPTY_BUFFER;
            context.pipeline().remove(this);
            context.fireChannelRead(all);
            return;
        }
        String request = received.toString(StandardCharsets.US_ASCII);
        if (request.contains(END) || request.length() > MAX_REQUEST) answer(context, request);
    }

    /** 아직 네 글자가 안 왔으면 지금까지 온 것만 비교한다. */
    private boolean isRequest() {
        for (int i = 0; i < Math.min(GET.length, received.readableBytes()); i++) {
            if (received.getByte(received.readerIndex() + i) != GET[i]) return false;
        }
        return true;
    }

    private void answer(ChannelHandlerContext context, String request) {
        answered = true;
        String[] line = request.lines().findFirst().orElse("").split(" ");
        byte[] file = request.contains(END) && line.length > 1 ? files.apply(line[1]) : null;
        String head = (file == null ? "HTTP/1.1 404 Not Found\r\n" : "HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\n")
                + "Content-Length: " + (file == null ? 0 : file.length) + "\r\nConnection: close" + END;
        ByteBuf response = Unpooled.wrappedBuffer(head.getBytes(StandardCharsets.US_ASCII), file == null ? new byte[0] : file);
        context.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    /** 연결이 끊기거나 이 단계가 빠질 때 모아 둔 것을 버린다. */
    @Override
    public void handlerRemoved(ChannelHandlerContext context) {
        received.release();
        received = Unpooled.EMPTY_BUFFER;
    }
}
