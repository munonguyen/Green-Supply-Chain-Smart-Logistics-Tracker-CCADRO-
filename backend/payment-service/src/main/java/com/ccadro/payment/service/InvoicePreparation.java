package com.ccadro.payment.service;

import com.ccadro.payment.dto.request.CreatePaymentRequest;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Prepare financial inputs from locked business records; browser fields are never evidence. */
@Component
public class InvoicePreparation {
  private final JdbcTemplate jdbc;
  private final ContractReviewService reviews;

  public InvoicePreparation(JdbcTemplate jdbc, ContractReviewService reviews) {
    this.jdbc = jdbc;
    this.reviews = reviews;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public java.util.Optional<String> existingInvoice(CreatePaymentRequest request) {
    return jdbc
        .queryForList(
            """
            SELECT transaction_code FROM payment_transactions
            WHERE shipment_code=? AND customer_id=? AND NOT is_deleted
              AND payment_status IN('PENDING','PAID','NET30_CREDIT')
            ORDER BY created_at DESC,transaction_code DESC LIMIT 1
            """,
            String.class,
            request.getShipmentCode(),
            request.getCustomerId())
        .stream()
        .findFirst();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void prepare(CreatePaymentRequest request) {
    String shipment = request.getShipmentCode().trim(), customer = request.getCustomerId().trim();
    var shipments =
        jdbc.queryForList(
            """
            SELECT s.origin_name,s.destination_name,v.fuel_type,co.company_name,co.company_email
            FROM shipment s JOIN companies co ON co.company_code=s.customer_id
            LEFT JOIN vehicle v ON v.id=s.assigned_vehicle_id AND NOT v.is_deleted
            WHERE s.shipment_code=? AND s.customer_id=? AND NOT s.is_deleted
              AND co.kyc_status='VERIFIED' AND NOT co.is_deleted FOR UPDATE
            """,
            shipment,
            customer);
    if (shipments.size() != 1)
      throw new ResponseStatusException(
          HttpStatus.NOT_FOUND, "Không tìm thấy vận đơn thuộc doanh nghiệp đã xác minh");
    reviews.requireApproved(shipment, customer);
    var contracts =
        jdbc.queryForList(
            """
SELECT c.contract_value_vnd,c.container_code,c.vehicle_type
FROM b2b_contracts c JOIN contract_review r ON r.contract_number=c.contract_number
WHERE c.shipment_code=? AND c.customer_id=? AND NOT c.is_deleted
  AND c.contract_status IN('SIGNED_ACTIVE','SETTLED') AND r.status='APPROVED'
  AND CAST(JSON_UNQUOTE(JSON_EXTRACT(CAST(r.document_snapshot AS JSON),'$.contractValueVnd')) AS SIGNED)=c.contract_value_vnd
ORDER BY c.created_at DESC,c.id DESC LIMIT 1 FOR UPDATE
""",
            shipment,
            customer);
    if (contracts.isEmpty())
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Thiếu giá cước hợp đồng đã duyệt");
    var contract = contracts.get(0);
    long agreed = ((Number) contract.get("contract_value_vnd")).longValue();
    if (agreed <= 0 || request.getBaseFreightVnd() == null || request.getBaseFreightVnd() != agreed)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Cước đã thay đổi hoặc không khớp hợp đồng; vui lòng tải lại");
    var facts = shipments.get(0);
    String email = Objects.toString(facts.get("company_email"), "");
    if (email.isBlank())
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Thiếu email doanh nghiệp đã xác minh");
    request.setShipmentCode(shipment);
    request.setCustomerId(customer);
    request.setBaseFreightVnd(agreed);
    request.setCustomerName(Objects.toString(facts.get("company_name"), ""));
    request.setReceiptEmail(email);
    request.setOriginName(Objects.toString(facts.get("origin_name"), ""));
    request.setDestinationName(Objects.toString(facts.get("destination_name"), ""));
    request.setContainerCode(Objects.toString(contract.get("container_code"), null));
    request.setVehicleType(Objects.toString(contract.get("vehicle_type"), null));
    // No assignment means no automatic fleet discount. Negotiated pricing belongs in the contract.
    request.setPowertrainType(Objects.toString(facts.get("fuel_type"), "UNASSIGNED"));
    request.setCo2SavedKg(
        null); // A browser claim before a measured trip cannot become an ESG saving.
  }
}
