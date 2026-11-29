package com.gyote.silvercare.ai_operation.infrastructure;

import com.fasterxml.jackson.annotation.JsonProperty;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/** AI Backend에 재시도 실행 발급을 요청하는 내부 전용 클라이언트입니다. */
public class AiOperationRetryClient {

    private static final String TOKEN_HEADER = "X-Internal-Token";

    private final RestClient restClient;

    public AiOperationRetryClient(RestClient.Builder builder, String baseUrl, String token) {
        this.restClient = builder.baseUrl(baseUrl.replaceAll("/+$", ""))
                .defaultHeader(TOKEN_HEADER, token)
                .build();
    }

    /**
     * 새 실행 순번 발급을 요청합니다.
     *
     * <p>실행 순번 발급과 이력 보존은 AI Backend가 담당합니다. Spring이 직접 행을 만들면
     * 같은 상태 기계를 두 곳에서 관리하게 됩니다.
     */
    public RetryResult requestRetry(String requestId, UUID requestedByUserId, String idempotencyKey) {
        return restClient.post()
                .uri(uri -> uri.path("/internal/ai-operations/{requestId}/retry")
                        .queryParam("requestedByUserId", requestedByUserId).build(requestId))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new RetryRequest(idempotencyKey))
                .retrieve()
                .body(RetryResult.class);
    }

    /** 재시도 요청 본문입니다. */
    public record RetryRequest(@JsonProperty("idempotencyKey") String idempotencyKey) {
    }

    /** AI Backend가 발급한 실행 정보입니다. */
    public record RetryResult(
            @JsonProperty("requestId") String requestId,
            @JsonProperty("executionNo") Integer executionNo,
            @JsonProperty("jobStatus") String jobStatus,
            @JsonProperty("resultStatus") String resultStatus,
            @JsonProperty("reused") Boolean reused
    ) {
    }
}
