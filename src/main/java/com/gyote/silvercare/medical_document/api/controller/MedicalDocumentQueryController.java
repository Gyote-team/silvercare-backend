package com.gyote.silvercare.medical_document.api.controller;

import com.gyote.silvercare.medical_document.api.dto.request.MedicalDocumentListRequestDto;
import com.gyote.silvercare.medical_document.api.dto.response.MedicalDocumentDetailResponseDto;
import com.gyote.silvercare.medical_document.api.dto.response.MedicalDocumentListResponseDto;
import com.gyote.silvercare.medical_document.api.mapper.MedicalDocumentResponseMapper;
import com.gyote.silvercare.medical_document.query.application.MedicalDocumentQueryService;
import com.gyote.silvercare.user.domain.User;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@RestController
public class MedicalDocumentQueryController {

    private final MedicalDocumentQueryService queries;
    private final MedicalDocumentResponseMapper responseMapper;

    public MedicalDocumentQueryController(
            MedicalDocumentQueryService queries,
            MedicalDocumentResponseMapper responseMapper
    ) {
        this.queries = queries;
        this.responseMapper = responseMapper;
    }

    @GetMapping("/api/documents")
    public MedicalDocumentListResponseDto list(
            @AuthenticationPrincipal OAuth2User user,
            MedicalDocumentListRequestDto request
    ) {
        User me = queries.requireUser(kakaoId(user));
        return responseMapper.toPageResponse(queries.list(
                me, request.patientId(), request.visitId(), request.cursor(), request.size()));
    }

    @GetMapping("/api/documents/{documentId}")
    public MedicalDocumentDetailResponseDto get(
            @AuthenticationPrincipal OAuth2User user,
            @PathVariable UUID documentId
    ) {
        User me = queries.requireUser(kakaoId(user));
        return responseMapper.toResponse(queries.get(me, documentId));
    }

    private static String kakaoId(OAuth2User user) {
        Object id = user.getAttributes().get("id");
        return id == null ? "" : String.valueOf(id);
    }

    /** 권한을 매번 확인한 뒤 유효기간이 짧은 원본 파일 주소로 이동합니다. JSON 상세 조회와 구분합니다. */
    @GetMapping("/api/documents/{documentId}/original")
    public ResponseEntity<Void> original(
            @AuthenticationPrincipal OAuth2User user,
            @PathVariable UUID documentId
    ) {
        User me = queries.requireUser(kakaoId(user));
        var document = queries.get(me, documentId);
        return ResponseEntity.status(HttpStatus.FOUND)
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .location(URI.create(document.signedUrl()))
                .build();
    }
}
