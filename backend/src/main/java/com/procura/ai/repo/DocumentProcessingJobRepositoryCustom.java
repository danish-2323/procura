package com.procura.ai.repo;

public interface DocumentProcessingJobRepositoryCustom {

    int claimFreshJobAtomically(
        Long jobId,
        String workerId,
        String newLeaseToken,
        int leaseSeconds
    );

    int reclaimStaleJobAtomically(
        Long jobId,
        String workerId,
        String newLeaseToken,
        int leaseSeconds
    );

    int renewLeaseHeartbeat(
        Long jobId,
        String leaseToken,
        Long leaseVersion,
        int leaseSeconds
    );

    int scheduleRetryFenced(
        Long jobId,
        String leaseToken,
        Long leaseVersion,
        int delaySeconds,
        String errorMessage
    );
}
