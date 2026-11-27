package com.procura.payment.service;

import com.procura.payment.dto.RemittanceAdviceDto;
import com.procura.payment.repo.RemittanceAdviceRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.supplier.repo.SupplierUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class RemittanceService {

    private final RemittanceAdviceRepository remittanceRepository;
    private final SupplierUserRepository supplierUserRepository;

    @Transactional(readOnly = true)
    public List<RemittanceAdviceDto> getAllRemittances() {
        return remittanceRepository.findAll().stream()
            .map(RemittanceAdviceDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public RemittanceAdviceDto getRemittanceById(Long id) {
        return remittanceRepository.findById(id)
            .map(RemittanceAdviceDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("RemittanceAdvice", id));
    }

    @Transactional(readOnly = true)
    public List<RemittanceAdviceDto> getSupplierRemittances(CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        return remittanceRepository.findBySupplierId(supplierId).stream()
            .map(RemittanceAdviceDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public RemittanceAdviceDto getSupplierRemittanceById(Long id, CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        var remittance = remittanceRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("RemittanceAdvice", id));

        if (!remittance.getSupplier().getId().equals(supplierId)) {
            log.warn("BR-40 Violation: Supplier user {} attempted to access remittance {} owned by supplier {}",
                user.getUsername(), id, remittance.getSupplier().getId());
            throw new BusinessRuleException("BR-40", "BR-40: Access denied: You can only view remittance advice issued to your supplier.");
        }

        return RemittanceAdviceDto.from(remittance);
    }
}
