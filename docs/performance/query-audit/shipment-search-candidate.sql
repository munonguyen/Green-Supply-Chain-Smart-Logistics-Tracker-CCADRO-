-- Proposal only. Not applied to application code or schema.
-- One token; repeat this JOIN with a distinct alias for each AND token.
-- :term is a bound, escaped literal contains pattern, e.g. %needlealpha%.
SELECT s.*
FROM shipment s
JOIN (
    SELECT id FROM shipment WHERE search_document LIKE :term ESCAPE '!'
    UNION
    SELECT assigned_shipment_id AS id FROM container
    WHERE NOT is_deleted AND search_document LIKE :term ESCAPE '!'
    UNION
    SELECT linked.id FROM shipment linked
    JOIN container c ON c.assigned_shipment_code=linked.shipment_code
    WHERE c.assigned_shipment_id IS NULL AND NOT c.is_deleted
      AND c.search_document LIKE :term ESCAPE '!'
) matched ON matched.id=s.id
WHERE NOT s.is_deleted AND s.customer_id=:owner
ORDER BY s.created_at DESC,s.id DESC
LIMIT :size OFFSET :offset;
