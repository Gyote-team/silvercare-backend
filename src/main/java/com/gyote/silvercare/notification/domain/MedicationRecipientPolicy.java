package com.gyote.silvercare.notification.domain;

import com.gyote.silvercare.care_relation.domain.CareRelationStatus;
import com.gyote.silvercare.care_relation.domain.repository.CareRelationRepository;
import com.gyote.silvercare.patient.domain.repository.PatientRepository;
import com.gyote.silvercare.user.domain.*;
import com.gyote.silvercare.user.domain.repository.UserRepository;

import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class MedicationRecipientPolicy {
    private final PatientRepository patients;
    private final UserRepository users;
    private final CareRelationRepository relations;

    public MedicationRecipientPolicy(
            PatientRepository p, UserRepository u, CareRelationRepository r) {
        patients = p;
        users = u;
        relations = r;
    }

    /** 활성 개인과 현재 ACTIVE 보호자 역할 계정만 중복 없이 반환한다. */
    public List<User> recipients(UUID patientId) {
        var p = patients.findById(patientId).orElse(null);
        if (p == null) return List.of();
        var owner =
                users.findById(p.getUserId())
                        .filter(u -> u.getStatus() == UserStatus.ACTIVE && u.getDeletedAt() == null)
                        .orElse(null);
        if (owner == null) return List.of();
        Set<UUID> ids = new HashSet<>();
        ids.add(owner.getId());
        relations
                .findByPatientIdAndStatus(patientId, CareRelationStatus.ACTIVE)
                .forEach(r -> ids.add(r.getCaregiverId()));
        return users.findAllById(ids).stream()
                .filter(
                        u ->
                                u.getStatus() == UserStatus.ACTIVE
                                        && u.getDeletedAt() == null
                                        && (u.getId().equals(owner.getId())
                                                || u.getRole() == UserRole.CAREGIVER))
                .toList();
    }

    /** 발송 직전에도 현재 역할 계정의 수신 권한을 다시 확인한다. */
    public boolean canReceive(UUID patientId, UUID recipient) {
        return recipients(patientId).stream().anyMatch(u -> u.getId().equals(recipient));
    }
}
