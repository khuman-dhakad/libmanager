package com.librarysaas.repository;

import com.librarysaas.domain.entity.SaasSubscriptionInvoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SaasSubscriptionInvoiceRepository extends JpaRepository<SaasSubscriptionInvoice, UUID> {
    Optional<SaasSubscriptionInvoice> findByGatewayOrderId(String gatewayOrderId);
    List<SaasSubscriptionInvoice> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
