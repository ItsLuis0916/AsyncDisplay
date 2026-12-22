package dev.luis.asyncDisplay.image;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import sun.reflect.ReflectionFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImageDownloadTest {

    @Test
    void downloadsNameThemselvesBecauseSomeHostsRefuseTheJavaDefault() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            boolean named = "AsyncDisplay".equals(exchange.getRequestHeaders().getFirst("User-Agent"));
            exchange.sendResponseHeaders(named ? 200 : 403, named ? 3 : -1);
            if (named) exchange.getResponseBody().write(new byte[]{1, 2, 3});
            exchange.close();
        });
        server.start();
        try {
            ImageMaps maps = (ImageMaps) ReflectionFactory.getReflectionFactory()
                    .newConstructorForSerialization(ImageMaps.class, Object.class.getDeclaredConstructor())
                    .newInstance();
            set(maps, "timeout", Duration.ofSeconds(5));
            set(maps, "urls", true);
            set(maps, "maxBytes", 16);
            Method download = ImageMaps.class.getDeclaredMethod("download", String.class);
            download.setAccessible(true);
            byte[] bytes = (byte[]) download.invoke(maps, "http://127.0.0.1:" + server.getAddress().getPort() + "/a.png");
            assertEquals(3, bytes.length);
        } finally {
            server.stop(0);
        }
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = ImageMaps.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
