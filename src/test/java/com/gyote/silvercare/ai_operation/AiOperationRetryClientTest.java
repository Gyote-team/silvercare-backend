package com.gyote.silvercare.ai_operation;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.gyote.silvercare.ai_operation.infrastructure.AiOperationRetryClient;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AiOperationRetryClientTest {
    @Test
    void sendsTheSelectedRequesterToAi() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new AiOperationRetryClient(builder, "http://ai.test", "test-only");
        UUID owner = UUID.randomUUID();
        server.expect(requestTo("http://ai.test/internal/ai-operations/shared/retry?requestedByUserId=" + owner))
                .andExpect(content().json("{\"idempotencyKey\":\"same-key\"}"))
                .andRespond(withSuccess("{\"requestId\":\"shared\",\"executionNo\":2,\"jobStatus\":\"QUEUED\"}",
                        MediaType.APPLICATION_JSON));
        client.requestRetry("shared", owner, "same-key");
        server.verify();
    }
}
