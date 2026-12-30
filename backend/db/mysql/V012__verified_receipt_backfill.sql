-- Preserve reference replay protection for PayOS payments verified before V009.
-- Conflicting historic provider references intentionally stop migration for reconciliation.
INSERT INTO payment_gateway_receipts(provider,provider_reference,transaction_code,amount_vnd)
SELECT 'PAYOS',p.gateway_reference,p.transaction_code,p.total_amount_vnd
FROM payment_transactions p
WHERE p.confirmation_source='VERIFIED_PAYOS_WEBHOOK'
  AND UPPER(p.gateway_provider)='PAYOS'
  AND p.gateway_reference IS NOT NULL AND TRIM(p.gateway_reference)<>''
  AND NOT EXISTS(SELECT 1 FROM payment_gateway_receipts r WHERE r.transaction_code=p.transaction_code);
