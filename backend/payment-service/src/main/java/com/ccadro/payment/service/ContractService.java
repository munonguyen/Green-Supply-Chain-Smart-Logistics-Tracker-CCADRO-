package com.ccadro.payment.service;

import java.time.Instant;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.pagination.utils.TextSearchUtils;
import com.ccadro.payment.configuration.PaymentProperties;
import com.ccadro.payment.dto.request.CreateContractRequest;
import com.ccadro.payment.dto.request.RecordSlaEventRequest;
import com.ccadro.payment.dto.request.SettleContractRequest;
import com.ccadro.payment.dto.request.SignContractRequest;
import com.ccadro.payment.dto.response.B2bContractResponse;
import com.ccadro.payment.dto.response.ContractSlaEventResponse;
import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.entity.ContractSlaEvent;
import com.ccadro.payment.entity.PaymentAuditLog;
import com.ccadro.payment.exception.AppException;
import com.ccadro.payment.exception.ErrorCode;
import com.ccadro.payment.mapper.ContractMapper;
import com.ccadro.payment.repository.B2bContractRepository;
import com.ccadro.payment.repository.ContractSlaEventRepository;
import com.ccadro.payment.repository.PaymentAuditLogRepository;
import com.ccadro.payment.repository.PaymentTransactionRepository;
import com.ccadro.payment.validation.FinancialGovernanceValidator;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ContractService {

    private final ContractMapper contractMapper;
    private final B2bContractRepository contractRepository;
    private final ContractSlaEventRepository slaEventRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentAuditLogRepository paymentAuditLogRepository;
    private final PaymentProperties paymentProperties;
    private final FinancialGovernanceValidator financialValidator;

    public ContractService(
            ContractMapper contractMapper,
            B2bContractRepository contractRepository,
            ContractSlaEventRepository slaEventRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAuditLogRepository paymentAuditLogRepository,
            PaymentProperties paymentProperties) {
        this(
                contractMapper,
                contractRepository,
                slaEventRepository,
                paymentTransactionRepository,
                paymentAuditLogRepository,
                paymentProperties,
                new FinancialGovernanceValidator());
    }

    @Autowired
    public ContractService(
            ContractMapper contractMapper,
            B2bContractRepository contractRepository,
            ContractSlaEventRepository slaEventRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAuditLogRepository paymentAuditLogRepository,
            PaymentProperties paymentProperties,
            FinancialGovernanceValidator financialValidator) {
        this.contractMapper = contractMapper;
        this.contractRepository = contractRepository;
        this.slaEventRepository = slaEventRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAuditLogRepository = paymentAuditLogRepository;
        this.paymentProperties = paymentProperties;
        this.financialValidator = financialValidator != null ? financialValidator : new FinancialGovernanceValidator();
    }

    @Transactional(readOnly = true)
    public List<B2bContractResponse> getContracts(
            String customerId, String contractType, String status, String shipmentCode) {
        return getContracts(customerId, contractType, status, shipmentCode, null, false);
    }

    @Transactional(readOnly = true)
    public List<B2bContractResponse> getContracts(
            String customerId,
            String contractType,
            String status,
            String shipmentCode,
            String q,
            boolean includeDeleted) {
        List<B2bContract> list;
        if (shipmentCode != null && !shipmentCode.isBlank()) {
            list = contractRepository
                    .findTopByShipmentCodeOrderByCreatedAtDesc(shipmentCode.trim())
                    .map(List::of)
                    .orElse(List.of());
        } else if (customerId != null && !customerId.isBlank() && status != null && !status.isBlank()) {
            list = contractRepository.findByCustomerIdAndContractStatusOrderByCreatedAtDesc(
                    customerId.trim(), status.trim().toUpperCase());
        } else if (customerId != null && !customerId.isBlank()) {
            list = contractRepository.findByCustomerIdOrderByCreatedAtDesc(customerId.trim());
        } else {
            list = contractRepository.findAllByOrderByCreatedAtDesc();
        }

        if (contractType != null && !contractType.isBlank()) {
            String typeNorm = contractType.trim().toUpperCase();
            list = list.stream()
                    .filter(c -> typeNorm.equals(c.getContractType()))
                    .toList();
        }

        if (status != null && !status.isBlank()) {
            String statusNorm = status.trim().toUpperCase();
            list = list.stream()
                    .filter(c -> statusNorm.equals(c.getContractStatus()))
                    .toList();
        }

        List<B2bContract> active = list.stream()
                .filter(c -> includeDeleted || !Boolean.TRUE.equals(c.getIsDeleted()))
                .filter(c -> customerId == null || customerId.isBlank() || customerId.equals(c.getCustomerId()))
                .toList();

        List<B2bContract> ranked = TextSearchUtils.filterAndRank(
                active,
                q,
                c -> List.of(
                        new TextSearchUtils.WeightedField(c.getContractNumber(), 5.0),
                        new TextSearchUtils.WeightedField(c.getShipmentCode(), 4.5),
                        new TextSearchUtils.WeightedField(c.getCustomerName(), 4.0),
                        new TextSearchUtils.WeightedField(c.getCustomerId(), 3.5),
                        new TextSearchUtils.WeightedField(c.getCorridorScope(), 3.0),
                        new TextSearchUtils.WeightedField(c.getLicensePlate(), 2.5),
                        new TextSearchUtils.WeightedField(c.getContractType(), 2.0),
                        new TextSearchUtils.WeightedField(c.getContractStatus(), 1.5)));
        return ranked.stream().map(contractMapper::toResponse).toList();
    }

    @Transactional
    public B2bContractResponse softDeleteContract(String contractNumber, String deletedBy) {
        B2bContract contract = findOrThrow(contractNumber);
        contract.setIsDeleted(true);
        contract.setDeletedAt(Instant.now());
        contract.setDeletedBy(deletedBy != null && !deletedBy.isBlank() ? deletedBy : "ADMIN");
        return contractMapper.toResponse(contractRepository.save(contract));
    }

    @Transactional
    public B2bContractResponse restoreContract(String contractNumber) {
        B2bContract contract = findOrThrow(contractNumber);
        contract.setIsDeleted(false);
        contract.setDeletedAt(null);
        contract.setDeletedBy(null);
        return contractMapper.toResponse(contractRepository.save(contract));
    }

    @Transactional(readOnly = true)
    public B2bContractResponse getContract(String contractNumber) {
        return contractMapper.toResponse(findOrThrow(contractNumber));
    }

    @Transactional(readOnly = true)
    public List<ContractSlaEventResponse> getContractEvents(String contractNumber) {
        findOrThrow(contractNumber);
        return slaEventRepository.findByContractNumberOrderByCreatedAtDesc(contractNumber).stream()
                .map(contractMapper::audit)
                .toList();
    }

    @Transactional
    public B2bContractResponse createContract(CreateContractRequest request) {
        String type =
                request.getContractType() != null && !request.getContractType().isBlank()
                        ? request.getContractType().trim().toUpperCase()
                        : "SPOT_TRIP";

        if (!Set.of("MASTER_MSA", "SPOT_TRIP").contains(type)) {
            throw new AppException(ErrorCode.CONTRACT_INVALID_STATE, "Loại hợp đồng không hợp lệ");
        }
        if ("MASTER_MSA".equals(type)
                && request.getShipmentCode() != null
                && !request.getShipmentCode().isBlank()) {
            throw new AppException(
                    ErrorCode.CONTRACT_INVALID_STATE, "Hợp đồng hợp tác không gắn với một chuyến vận tải");
        }
        String year = String.valueOf(Year.now().getValue());
        String suffix = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String contractNumber = "MASTER_MSA".equals(type)
                ? "HDK-CCADRO-" + year + "-" + suffix
                : (request.getShipmentCode() != null
                                && !request.getShipmentCode().isBlank()
                        ? "HD-" + request.getShipmentCode().trim()
                        : "HD-" + year + "-" + suffix);

        String parentMsa = request.getParentContractNumber();
        if ((parentMsa == null || parentMsa.isBlank()) && !"MASTER_MSA".equals(type)) {
            parentMsa = contractRepository
                    .findTopByCustomerIdAndContractTypeAndContractStatusOrderByCreatedAtDesc(
                            request.getCustomerId().trim(), "MASTER_MSA", "SIGNED_ACTIVE")
                    .map(B2bContract::getContractNumber)
                    .orElse(null);
        }

        long valueVnd = request.getContractValueVnd() != null ? request.getContractValueVnd() : 0L;
        long creditLimit = request.getCreditLimitVnd() != null
                ? request.getCreditLimitVnd()
                : paymentProperties.getDefaultCreditLimitVnd();

        if (Boolean.TRUE.equals(request.getAutoSign())) {
            throw new AppException(
                    ErrorCode.CONTRACT_INVALID_STATE, "Cần phát hành và thẩm định hợp đồng trước khi kích hoạt");
        }
        boolean autoSign = false;
        Instant now = Instant.now();
        String signer = request.getSignedByCustomerUser() != null
                        && !request.getSignedByCustomerUser().isBlank()
                ? request.getSignedByCustomerUser().trim()
                : request.getCustomerId().trim();

        B2bContract entity = B2bContract.builder()
                .contractNumber(contractNumber)
                .contractType(type)
                .parentContractNumber(parentMsa)
                .shipmentCode(request.getShipmentCode())
                .customerId(request.getCustomerId().trim())
                .customerName(request.getCustomerName().trim())
                .signedByCustomerUser(autoSign ? signer : null)
                .customerSignatureHash(null)
                .corridorScope(request.getCorridorScope())
                .containerCode(request.getContainerCode())
                .eSealNumber(request.getESealNumber())
                .vehicleType(request.getVehicleType())
                .licensePlate(request.getLicensePlate())
                .slaOnTimeRatePct(
                        request.getSlaOnTimeRatePct() != null
                                ? request.getSlaOnTimeRatePct()
                                : paymentProperties.getDefaultSlaOnTimePct())
                .slaMaxTempDeviationC(
                        request.getSlaMaxTempDeviationC() != null
                                ? request.getSlaMaxTempDeviationC()
                                : paymentProperties.getDefaultMaxTempDeviationC())
                .slaPenaltyPctPerBreach(
                        request.getSlaPenaltyPctPerBreach() != null
                                ? request.getSlaPenaltyPctPerBreach()
                                : paymentProperties.getDefaultSlaPenaltyPct())
                .minCo2ReductionKg(request.getMinCo2ReductionKg() != null ? request.getMinCo2ReductionKg() : 0.0)
                .creditLimitVnd(creditLimit)
                .usedCreditVnd(0L)
                .contractValueVnd(valueVnd)
                .slaPenaltyDeductionVnd(0L)
                .finalSettlementVnd(valueVnd)
                .paymentTerms(
                        request.getPaymentTerms() != null
                                ? request.getPaymentTerms().toUpperCase()
                                : "NET30")
                .contractStatus(autoSign ? "SIGNED_ACTIVE" : "DRAFT")
                .effectiveFrom(now)
                .effectiveTo("MASTER_MSA".equals(type) ? now.plus(365, ChronoUnit.DAYS) : now.plus(30, ChronoUnit.DAYS))
                .signedAt(autoSign ? now : null)
                .notes(request.getNotes())
                .build();

        B2bContract saved = contractRepository.save(entity);
        recordSlaEvent(
                saved.getContractNumber(),
                saved.getShipmentCode(),
                autoSign ? "SIGNED" : "CREATED",
                "INFO",
                0L,
                signer,
                (autoSign ? "Khởi tạo & ký số hợp đồng " : "Khởi tạo dự thảo hợp đồng ") + saved.getContractNumber());
        return contractMapper.toResponse(saved);
    }

    @Transactional
    public B2bContractResponse signContract(String contractNumber, SignContractRequest request) {
        throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.GONE,
                "Luồng ký cũ đã ngừng. Gửi PDF có chữ ký tại hồ sơ thẩm định hợp đồng.");
    }

    @Transactional
    public B2bContractResponse recordSlaEvent(String contractNumber, RecordSlaEventRequest request) {
        B2bContract contract = findOrThrow(contractNumber);
        financialValidator.requireContractMutableForSla(contract);

        String eventType = request.getEventType().trim().toUpperCase();
        boolean isBreach = eventType.contains("BREACH")
                || eventType.contains("DEVIATION")
                || "BREACH".equalsIgnoreCase(request.getSeverity());

        long penalty = 0L;
        if (isBreach) {
            if (request.getPenaltyAmountVnd() != null && request.getPenaltyAmountVnd() > 0) {
                penalty = request.getPenaltyAmountVnd();
            } else {
                long baseValue = contract.getContractValueVnd() != null ? contract.getContractValueVnd() : 0L;
                double pct = contract.getSlaPenaltyPctPerBreach() != null ? contract.getSlaPenaltyPctPerBreach() : 5.0;
                penalty = Math.round(baseValue * (pct / 100.0));
            }
        }

        long currentDeduction =
                contract.getSlaPenaltyDeductionVnd() != null ? contract.getSlaPenaltyDeductionVnd() : 0L;
        long nextDeduction = Math.min(contract.getContractValueVnd(), currentDeduction + penalty);
        contract.setSlaPenaltyDeductionVnd(nextDeduction);
        contract.setFinalSettlementVnd(Math.max(0L, contract.getContractValueVnd() - nextDeduction));

        B2bContract saved = contractRepository.save(contract);
        recordSlaEvent(
                saved.getContractNumber(),
                saved.getShipmentCode(),
                eventType,
                isBreach
                        ? "BREACH"
                        : (request.getSeverity() != null ? request.getSeverity().toUpperCase() : "INFO"),
                penalty,
                request.getRecordedBy() != null ? request.getRecordedBy() : "TELEMETRY_MONITOR",
                request.getDescription() != null
                        ? request.getDescription()
                        : (isBreach
                                ? "Vi phạm cam kết SLA — tự động giảm trừ " + penalty + " VND"
                                : "Đạt chuẩn SLA hành trình"));
        return contractMapper.toResponse(saved);
    }

    @Transactional
    public B2bContractResponse settleContractWithEpod(String contractNumber, SettleContractRequest request) {
        B2bContract contract = findOrThrow(contractNumber);
        if (!"SIGNED_ACTIVE".equals(contract.getContractStatus())) {
            throw new AppException(ErrorCode.CONTRACT_INVALID_STATE);
        }

        String signer = (request != null
                        && request.getEpodSignerName() != null
                        && !request.getEpodSignerName().isBlank())
                ? request.getEpodSignerName().trim()
                : contract.getCustomerName();

        long deduction = contract.getSlaPenaltyDeductionVnd() != null ? contract.getSlaPenaltyDeductionVnd() : 0L;
        long contractVal = contract.getContractValueVnd() != null ? contract.getContractValueVnd() : 0L;
        long settledValue = Math.max(0L, contractVal - deduction);

        contract.setFinalSettlementVnd(settledValue);
        contract.setContractStatus("SETTLED");
        contract.setSettledAt(Instant.now());
        if (request != null && request.getNotes() != null && !request.getNotes().isBlank()) {
            contract.setNotes(request.getNotes().trim());
        }

        B2bContract saved = contractRepository.save(contract);
        recordSlaEvent(
                saved.getContractNumber(),
                saved.getShipmentCode(),
                "SETTLED",
                "INFO",
                0L,
                signer,
                "Nghiệm thu ePOD & chốt đối soát hợp đồng: giá trị quyết toán " + settledValue + " VNĐ (giảm trừ SLA: "
                        + deduction + " VNĐ)");

        // Đồng bộ giảm trừ SLA sang PaymentTransaction đang mở (nếu có)
        if (saved.getShipmentCode() != null && !saved.getShipmentCode().isBlank()) {
            paymentTransactionRepository
                    .findLatestCodeByShipmentCodeAndCustomerId(saved.getShipmentCode(), saved.getCustomerId())
                    .flatMap(paymentTransactionRepository::findByTransactionCode)
                    .ifPresent(tx -> {
                        if (Set.of("PENDING", "NET30_CREDIT").contains(tx.getPaymentStatus())) {
                            long netBase = settledValue;
                            long esgDiscount = Math.min(tx.getGreenEsgDiscountVnd(), netBase);
                            long taxable = Math.max(0L, netBase - esgDiscount);
                            long vat = PaymentAmounts.portion(taxable, paymentProperties.getVatRate());
                            if (taxable + vat != tx.getTotalAmountVnd()
                                    && paymentTransactionRepository.hasPayosOrder(tx.getTransactionCode())) {
                                throw new AppException(
                                        ErrorCode.CONTRACT_INVALID_STATE,
                                        "Đã phát hành lệnh PayOS. Cần đối soát và xử lý điều chỉnh riêng trước khi đổi khoản phải thu.");
                            }
                            if ("NET30_CREDIT".equals(tx.getPaymentStatus())
                                    && taxable + vat != tx.getTotalAmountVnd()) {
                                if (tx.getCreditContractId() == null)
                                    throw new AppException(
                                            ErrorCode.CONTRACT_INVALID_STATE, "Thiếu MSA gốc để điều chỉnh công nợ");
                                var msa = contractRepository
                                        .findForCredit(tx.getCreditContractId())
                                        .orElseThrow(() -> new AppException(ErrorCode.CONTRACT_INVALID_STATE));
                                long used = msa.getUsedCreditVnd() == null ? 0L : msa.getUsedCreditVnd();
                                if (!tx.getCustomerId().equals(msa.getCustomerId()) || used < tx.getTotalAmountVnd())
                                    throw new AppException(ErrorCode.CONTRACT_INVALID_STATE, "Công nợ MSA không khớp");
                                msa.setUsedCreditVnd(Math.addExact(used - tx.getTotalAmountVnd(), taxable + vat));
                                contractRepository.save(msa);
                            }
                            tx.setBaseFreightVnd(netBase);
                            tx.setGreenEsgDiscountVnd(esgDiscount);
                            tx.setVatAmountVnd(vat);
                            tx.setTotalAmountVnd(taxable + vat);
                            tx.setNotes("Đã chốt ePOD & đối soát hợp đồng " + saved.getContractNumber()
                                    + (deduction > 0 ? " (giảm trừ SLA " + deduction + " ₫)" : ""));
                            paymentTransactionRepository.save(tx);

                            paymentAuditLogRepository.save(PaymentAuditLog.builder()
                                    .transactionCode(tx.getTransactionCode())
                                    .eventType("SLA_SETTLED")
                                    .previousStatus(tx.getPaymentStatus())
                                    .newStatus(tx.getPaymentStatus())
                                    .actor(signer)
                                    .detail("Đồng bộ nghiệm thu ePOD từ hợp đồng " + saved.getContractNumber()
                                            + " — tổng phải thu sau đối soát: " + tx.getTotalAmountVnd() + " VNĐ")
                                    .build());
                        }
                    });
        }

        return contractMapper.toResponse(saved);
    }

    private B2bContract findOrThrow(String contractNumber) {
        return contractRepository
                .findByContractNumber(contractNumber)
                .orElseThrow(() -> new AppException(ErrorCode.CONTRACT_NOT_FOUND));
    }

    private void recordSlaEvent(
            String contractNumber,
            String shipmentCode,
            String eventType,
            String severity,
            long penaltyAmountVnd,
            String recordedBy,
            String description) {
        slaEventRepository.save(ContractSlaEvent.builder()
                .contractNumber(contractNumber)
                .shipmentCode(shipmentCode)
                .eventType(eventType)
                .severity(severity)
                .penaltyAmountVnd(penaltyAmountVnd)
                .recordedBy(recordedBy)
                .description(description)
                .build());
    }
}
