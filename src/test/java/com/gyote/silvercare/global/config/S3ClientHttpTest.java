package com.gyote.silvercare.global.config;

import com.gyote.silvercare.medical_document.domain.DocumentStorageException;
import com.gyote.silvercare.medical_document.infrastructure.S3DocumentStorage;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.util.TestPropertyValues;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 실제 S3Client를 로컬 HTTP 서버에 연결해 url-connection-client로 요청이 나가는지 확인합니다. AWS를 부르지 않습니다. */
class S3ClientHttpTest {

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private HttpServer server;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes());
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI()
                    + " " + exchange.getRequestHeaders().getFirst("Content-Type") + " " + body);
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void sendsPutAndDeleteToEndpoint() {
        withStorage(storage -> {
            storage.storeOriginal("documents/a.pdf", "data".getBytes(), "application/pdf");
            status = 204;
            storage.deleteOriginal("documents/a.pdf");
        });

        assertThat(requests).hasSize(2);
        assertThat(requests.get(0)).isEqualTo("PUT /test-bucket/documents/a.pdf application/pdf data");
        assertThat(requests.get(1)).startsWith("DELETE /test-bucket/documents/a.pdf");
    }

    @Test
    void httpErrorBecomesDocumentStorageException() {
        status = 403;
        withStorage(storage -> assertThatThrownBy(
                () -> storage.storeOriginal("documents/a.pdf", "data".getBytes(), "application/pdf"))
                .isInstanceOf(DocumentStorageException.class));
        assertThat(requests).hasSize(1);
    }

    private void withStorage(Consumer<S3DocumentStorage> action) {
        TestPropertyValues.of("aws.accessKeyId=test", "aws.secretAccessKey=test").applyToSystemProperties(() -> {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort();
            try (S3Client client = new S3StorageConfig("test-bucket", "", endpoint).s3Client()) {
                action.accept(new S3DocumentStorage(client, null, "test-bucket"));
            }
            return null;
        });
    }
}
