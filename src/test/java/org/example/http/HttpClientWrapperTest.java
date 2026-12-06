package org.example.http;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpClientWrapperTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    @Test
    void getReturnsBodyOn200() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/ok", ex -> {
            byte[] body = "{\"ok\":true}".getBytes();
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(body); }
        });
        server.start();

        HttpClientWrapper client = new HttpClientWrapper();
        String body = client.get("http://localhost:" + server.getAddress().getPort() + "/ok");

        assertThat(body).contains("\"ok\":true");
    }

    @Test
    void getThrowsOnNon200() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/err", ex -> ex.sendResponseHeaders(500, -1));
        server.start();

        HttpClientWrapper client = new HttpClientWrapper();

        assertThatThrownBy(() -> client.get("http://localhost:" + server.getAddress().getPort() + "/err"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("HTTP 500");
    }
}
