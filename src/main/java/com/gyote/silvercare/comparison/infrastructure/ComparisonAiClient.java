package com.gyote.silvercare.comparison.infrastructure;

import com.fasterxml.jackson.annotation.JsonProperty;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

/** AI Backend에 비교 매칭·단위 검증을 요청하는 내부 전용 클라이언트입니다. */
public class ComparisonAiClient {

    private static final String TOKEN_HEADER = "X-Internal-Token";

    private final RestClient restClient;

    public ComparisonAiClient(RestClient.Builder builder, String baseUrl, String token) {
        this.restClient = builder.baseUrl(baseUrl.replaceAll("/+$", ""))
                .defaultHeader(TOKEN_HEADER, token)
                .build();
    }

    /** 비교 대상 문서 범위를 넘겨 매칭과 단위 검증을 요청합니다. */
    public void requestMatching(UUID comparisonId, MatchRequest request) {
        restClient.post()
                .uri("/internal/comparisons/{comparisonId}/match-tests", comparisonId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }

    /** AI가 비교할 문서 범위입니다. 권한 검증은 Spring이 끝낸 뒤 넘깁니다. */
    public record MatchRequest(
            @JsonProperty("currentDocumentIds") List<UUID> currentDocumentIds,
            @JsonProperty("previousDocumentIds") List<UUID> previousDocumentIds
    ) {
    }
}
