-- Stop deployment on ambiguous legacy data. Reconcile duplicates; never delete evidence automatically.
ALTER TABLE trip ADD CONSTRAINT uq_trip_shipment UNIQUE(shipment_id);
ALTER TABLE proof_of_delivery ADD CONSTRAINT uq_pod_trip UNIQUE(trip_id);
