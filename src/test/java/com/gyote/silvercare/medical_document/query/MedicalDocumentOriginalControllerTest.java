package com.gyote.silvercare.medical_document.query;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.medical_document.api.controller.MedicalDocumentQueryController;
import com.gyote.silvercare.medical_document.api.mapper.MedicalDocumentResponseMapper;
import com.gyote.silvercare.medical_document.error.AiDocumentErrorCode;
import com.gyote.silvercare.medical_document.query.application.MedicalDocumentQueryService;
import com.gyote.silvercare.medical_document.query.model.MedicalDocumentView;
import com.gyote.silvercare.user.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class MedicalDocumentOriginalControllerTest {
    private final MedicalDocumentQueryService queries = mock(MedicalDocumentQueryService.class);
    private final MedicalDocumentQueryController controller = new MedicalDocumentQueryController(
            queries, mock(MedicalDocumentResponseMapper.class));
    private final OAuth2User principal = mock(OAuth2User.class);
    private final User actor = mock(User.class);
    private final UUID id = UUID.randomUUID();

    @Test
    void redirectsToFreshSignedFileUrlWithoutCaching() {
        when(principal.getAttributes()).thenReturn(Map.of("id", "owner"));
        when(queries.requireUser("owner")).thenReturn(actor);
        var document = mock(MedicalDocumentView.class);
        when(document.signedUrl()).thenReturn("https://files.example.test/original.pdf?signature=test");
        when(queries.get(actor, id)).thenReturn(document);
        var response = controller.original(principal, id);
        assertThat(response.getStatusCode().value()).isEqualTo(302);
        assertThat(response.getHeaders().getLocation().toString()).isEqualTo(document.signedUrl());
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getHeaders().getFirst("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(response.getBody()).isNull();
    }

    @Test
    void revokedAccessNeverReturnsAFileRedirect() {
        when(principal.getAttributes()).thenReturn(Map.of("id", "revoked"));
        when(queries.requireUser("revoked")).thenReturn(actor);
        when(queries.get(actor, id)).thenThrow(new BusinessException(AiDocumentErrorCode.DOCUMENT_NOT_FOUND));
        assertThatThrownBy(() -> controller.original(principal, id)).isInstanceOf(BusinessException.class);
        verify(queries).get(actor, id);
    }
}
