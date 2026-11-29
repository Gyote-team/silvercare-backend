package com.gyote.silvercare.timeline;

import static org.assertj.core.api.Assertions.assertThat;

import com.gyote.silvercare.timeline.domain.DocumentProcessingStatus;

import org.junit.jupiter.api.Test;

class DocumentProcessingStatusTest {

    @Test
    void unknownStoredStatusBecomesUnknown() {
        assertThat(DocumentProcessingStatus.from("SOMETHING_NEW"))
                .isEqualTo(DocumentProcessingStatus.UNKNOWN);
    }
}
