package com.procura.requisition.domain;

import com.procura.shared.exception.BusinessRuleException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
public class RequisitionStateMachine {

    private static final Map<RequisitionStatus, Set<RequisitionStatus>> ALLOWED_TRANSITIONS = Map.of(
        RequisitionStatus.DRAFT, Set.of(RequisitionStatus.SUBMITTED, RequisitionStatus.PENDING_APPROVAL, RequisitionStatus.CANCELLED),
        RequisitionStatus.SUBMITTED, Set.of(RequisitionStatus.PENDING_APPROVAL, RequisitionStatus.CANCELLED),
        RequisitionStatus.PENDING_APPROVAL, Set.of(RequisitionStatus.APPROVED, RequisitionStatus.REJECTED, RequisitionStatus.CANCELLED),
        RequisitionStatus.APPROVED, Set.of(RequisitionStatus.CANCELLED),
        RequisitionStatus.REJECTED, Set.of(),
        RequisitionStatus.CANCELLED, Set.of()
    );

    public void validateTransition(RequisitionStatus from, RequisitionStatus to) {
        Set<RequisitionStatus> targets = ALLOWED_TRANSITIONS.getOrDefault(from, Set.of());
        if (!targets.contains(to)) {
            throw new BusinessRuleException(
                "STATE_MACHINE",
                String.format("Invalid transition from state %s to %s for requisition", from, to)
            );
        }
    }
}
