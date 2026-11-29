package com.gyote.silvercare.timeline.query.model;

import java.util.UUID;

/**
 * 항목이 어느 개인·방문에 속하는지와 상세 화면이 가리킬 식별자입니다.
 *
 * <p>routeTargetId는 항목 자신이 아닐 수 있습니다. 쉬운 설명은 문서 화면으로 이동하므로
 * 문서 식별자를 담습니다.
 */
public record TimelineItemOwnerRow(
        UUID patientId,
        UUID visitId,
        UUID routeTargetId
) {
}
