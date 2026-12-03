CREATE VIEW `driver_dispatch_qualification` AS
SELECT
  d.id AS driver_id,
  d.driver_code,
  d.full_name,
  d.status AS driver_status,
  d.hos_continuous_min,
  d.hos_daily_min,
  s.employee_code,
  s.verification_status,
  s.license_class,
  s.license_issue_date,
  s.license_expiry_date,
  s.health_check_passed,
  s.safety_training_certified,
  CASE
    WHEN (
      CHAR_LENGTH(TRIM(CAST((
        s.license_number
      ) AS CHAR))) >= 4
    )
    THEN (
      CONCAT(CAST('•••• ' AS CHAR), RIGHT(TRIM(CAST((
        s.license_number
      ) AS CHAR)), 4))
    )
    ELSE CAST(NULL AS CHAR)
  END AS masked_license,
  CASE
    WHEN (
      u.id IS NULL
    )
    THEN CAST('Chưa liên kết tài khoản DRIVER đang hoạt động' AS CHAR)
    WHEN (
      s.id IS NULL
    )
    THEN CAST('Thiếu hoặc trùng hồ sơ nhân sự DRIVER đang hoạt động' AS CHAR)
    WHEN (
      (
        NOT CAST((
          s.verification_status
        ) AS CHAR) <=> CAST('APPROVED' AS CHAR)
      )
      OR (
        s.verified_at IS NULL
      )
    )
    THEN CAST('Hồ sơ chưa được duyệt' AS CHAR)
    WHEN (
      (
        NOT s.background_check_passed IS TRUE
      )
      OR (
        NOT s.health_check_passed IS TRUE
      )
      OR (
        NOT s.safety_training_certified IS TRUE
      )
    )
    THEN CAST('Thiếu xác nhận danh tính, sức khỏe hoặc tập huấn' AS CHAR)
    WHEN (
      NULLIF(TRIM(CAST((
        s.license_number
      ) AS CHAR)), CAST('' AS CHAR)) IS NULL
    )
    THEN CAST('Thiếu số GPLX' AS CHAR)
    WHEN (
      (
        s.license_issue_date IS NULL
      )
      OR (
        s.license_issue_date > vietnam.today
      )
      OR (
        s.license_expiry_date IS NULL
      )
      OR (
        s.license_expiry_date < vietnam.today
      )
      OR (
        s.license_issue_date >= s.license_expiry_date
      )
    )
    THEN CAST('Ngày cấp hoặc hạn GPLX thiếu, sai hoặc đã hết hạn' AS CHAR)
    WHEN (
      (
        s.date_of_birth IS NULL
      ) OR (
        s.date_of_birth >= s.license_issue_date
      )
    )
    THEN CAST('Ngày sinh thiếu hoặc không hợp lệ' AS CHAR)
    WHEN (
      NOT (
        (
          (
            CAST((
              COALESCE(s.license_class, CAST('' AS CHAR))
            ) AS CHAR) = CAST('CE' AS CHAR)
          )
          AND (
            (
              s.date_of_birth + INTERVAL 24 YEAR
            ) <= s.license_issue_date
          )
        )
        OR (
          (
            CAST((
              COALESCE(s.license_class, CAST('' AS CHAR))
            ) AS CHAR) = CAST('FC' AS CHAR)
          )
          AND (
            s.license_issue_date < CAST('2025-01-01' AS DATE)
          )
        )
      )
    )
    THEN CAST('GPLX chưa đạt điều kiện hạng CE hoặc FC chuyển tiếp' AS CHAR)
    WHEN (
      d.hos_continuous_min >= 240
    )
    THEN CAST('Đã ghi nhận 4 giờ lái liên tục' AS CHAR)
    ELSE CAST(NULL AS CHAR)
  END AS qualification_issue
FROM (
  (
    (
      driver AS d
        CROSS JOIN (
          SELECT
            CAST((
              (
                CURRENT_TIMESTAMP() + INTERVAL '7' HOUR
              )
            ) AS DATE) AS today
        ) AS vietnam
    )
    LEFT JOIN users AS u
      ON (
        (
          (
            LOWER(CAST((
              u.username
            ) AS CHAR)) = LOWER(CAST((
              d.account_username
            ) AS CHAR))
          )
          AND (
            CAST((
              u.status
            ) AS CHAR) = CAST('ACTIVE' AS CHAR)
          )
          AND (
            NOT u.is_deleted
          )
          AND (
            EXISTS(
              SELECT
                1
              FROM user_roles AS ur
              WHERE
                (
                  (
                    ur.user_id = u.id
                  )
                  AND (
                    CAST((
                      ur.role_name
                    ) AS CHAR) = CAST('DRIVER' AS CHAR)
                  )
                )
            )
          )
        )
      )
  )
  LEFT JOIN staff_profiles AS s
    ON (
      (
        (
          LOWER(CAST((
            s.username
          ) AS CHAR)) = LOWER(CAST((
            u.username
          ) AS CHAR))
        )
        AND (
          CAST((
            s.role_code
          ) AS CHAR) = CAST('DRIVER' AS CHAR)
        )
        AND (
          NOT s.is_deleted
        )
        AND (
          CAST((
            s.status
          ) AS CHAR) = CAST('ACTIVE' AS CHAR)
        )
        AND (
          1 = (
            SELECT
              COUNT(*) AS count
            FROM staff_profiles AS other
            WHERE
              (
                (
                  LOWER(CAST((
                    other.username
                  ) AS CHAR)) = LOWER(CAST((
                    u.username
                  ) AS CHAR))
                )
                AND (
                  CAST((
                    other.role_code
                  ) AS CHAR) = CAST('DRIVER' AS CHAR)
                )
                AND (
                  NOT other.is_deleted
                )
                AND (
                  CAST((
                    other.status
                  ) AS CHAR) = CAST('ACTIVE' AS CHAR)
                )
              )
          )
        )
      )
    )
)
WHERE
  (
    NOT d.is_deleted
  );

CREATE VIEW `transport_history` AS
WITH trip_history AS (
  SELECT
    t.id AS trip_id,
    t.trip_code,
    t.shipment_id,
    t.driver_id,
    t.vehicle_id,
    COALESCE(o.container_id, dep.container_id, s.container_id) AS container_id,
    t.status,
    COALESCE(t.start_time, dep.departed_at) AS departed_at,
    COALESCE(t.end_time, dep.epod_at) AS arrived_at,
    COALESCE(t.start_time, dep.departed_at, t.created_at) AS occurred_at,
    dep.cargo
  FROM (
    (
      (
        trip AS t
          JOIN shipment AS s
            ON (
              (
                s.id = t.shipment_id
              )
            )
      )
      LEFT JOIN LATERAL (
        SELECT
          d.container_id
        FROM dispatch_order AS d
        WHERE
          (
            (
              d.trip_id = t.id
            ) AND (
              d.container_id IS NOT NULL
            )
          )
        ORDER BY
          CASE WHEN d.created_at IS NULL THEN 1 ELSE 0 END DESC, d.created_at DESC,
          CASE WHEN d.id IS NULL THEN 1 ELSE 0 END, d.id
        LIMIT 1
      ) AS o
        ON (
          TRUE
        )
    )
    LEFT JOIN LATERAL (
      SELECT
        d.container_id,
        d.departed_at,
        d.cargo,
        r.epod_at
      FROM (
        container_transport_departure AS d
          JOIN container_control_round AS r
            ON (
              (
                r.id = d.round_id
              )
            )
      )
      WHERE
        (
          (
            d.shipment_id = t.shipment_id
          )
          AND (
            d.driver_id = t.driver_id
          )
          AND (
            d.vehicle_id = t.vehicle_id
          )
          AND (
            (
              COALESCE(o.container_id, s.container_id) IS NULL
            )
            OR (
              d.container_id = COALESCE(o.container_id, s.container_id)
            )
          )
        )
      ORDER BY
        CASE WHEN d.departed_at IS NULL THEN 1 ELSE 0 END DESC, d.departed_at DESC,
        CASE WHEN d.round_id IS NULL THEN 1 ELSE 0 END, d.round_id
      LIMIT 1
    ) AS dep
      ON (
        TRUE
      )
  )
  WHERE
    (
      (
        NOT t.is_deleted
      )
      OR (
        t.start_time IS NOT NULL
      )
      OR (
        t.end_time IS NOT NULL
      )
    )
), linked_history AS (
  SELECT
    trip_history.trip_id AS record_id,
    trip_history.trip_id,
    trip_history.trip_code,
    trip_history.shipment_id,
    trip_history.driver_id,
    trip_history.vehicle_id,
    trip_history.container_id,
    trip_history.status,
    trip_history.departed_at,
    trip_history.arrived_at,
    trip_history.occurred_at,
    trip_history.cargo,
    FALSE AS manifest_only
  FROM trip_history
  UNION ALL
  SELECT
    d.round_id,
    CAST(NULL AS CHAR) AS uuid,
    CAST(NULL AS CHAR) AS `varchar`,
    d.shipment_id,
    d.driver_id,
    d.vehicle_id,
    d.container_id,
    CASE
      WHEN (
        r.epod_at IS NULL
      )
      THEN CAST('DEPARTED' AS CHAR)
      ELSE CAST('DELIVERED' AS CHAR)
    END AS `case`,
    d.departed_at,
    r.epod_at,
    d.departed_at,
    d.cargo,
    FALSE
  FROM (
    container_transport_departure AS d
      JOIN container_control_round AS r
        ON (
          (
            r.id = d.round_id
          )
        )
  )
  WHERE
    (
      NOT (
        EXISTS(
          SELECT
            1
          FROM trip_history AS t
          WHERE
            (
              (
                t.shipment_id = d.shipment_id
              )
              AND (
                t.driver_id = d.driver_id
              )
              AND (
                t.vehicle_id = d.vehicle_id
              )
              AND (
                t.container_id = d.container_id
              )
            )
        )
      )
    )
), manifest_history AS (
  SELECT
    MIN(m.id) AS record_id,
    c.id AS container_id,
    m.shipment_code,
    MAX(m.created_at) AS occurred_at
  FROM (
    container_cargo_manifest_item AS m
      JOIN container AS c
        ON (
          (
            CAST((
              c.container_code
            ) AS CHAR) = CAST((
              m.container_code
            ) AS CHAR)
          )
        )
  )
  WHERE
    (
      NOT m.is_deleted
    )
  GROUP BY
    c.id,
    m.shipment_code
)
SELECT
  h.record_id,
  h.trip_id,
  h.trip_code,
  h.container_id,
  h.driver_id,
  h.vehicle_id,
  h.status,
  h.departed_at,
  h.arrived_at,
  h.occurred_at,
  h.cargo,
  h.manifest_only,
  s.shipment_code,
  s.origin_name,
  s.destination_name,
  s.cargo_weight_tons
FROM (
  linked_history AS h
    JOIN shipment AS s
      ON (
        (
          s.id = h.shipment_id
        )
      )
)
UNION ALL
SELECT
  r.id AS record_id,
  CAST(NULL AS CHAR) AS trip_id,
  CAST(NULL AS CHAR) AS trip_code,
  c.id AS container_id,
  CAST(NULL AS CHAR) AS driver_id,
  CAST(NULL AS CHAR) AS vehicle_id,
  CAST('DELIVERED' AS CHAR) AS status,
  departure.completed_at AS departed_at,
  r.epod_at AS arrived_at,
  COALESCE(departure.completed_at, r.epod_at) AS occurred_at,
  CAST(NULL AS JSON) AS cargo,
  FALSE AS manifest_only,
  r.shipment_code,
  s.origin_name,
  s.destination_name,
  s.cargo_weight_tons
FROM (
  (
    (
      container_control_round AS r
        JOIN container AS c
          ON (
            (
              CAST((
                c.container_code
              ) AS CHAR) = CAST((
                r.container_code
              ) AS CHAR)
            )
          )
    )
    LEFT JOIN shipment AS s
      ON (
        (
          CAST((
            s.shipment_code
          ) AS CHAR) = CAST((
            r.shipment_code
          ) AS CHAR)
        )
      )
  )
  LEFT JOIN container_control_stage AS departure
    ON (
      (
        (
          departure.round_id = r.id
        )
        AND (
          CAST((
            departure.stage
          ) AS CHAR) = CAST('DEPARTURE' AS CHAR)
        )
      )
    )
)
WHERE
  (
    (
      r.epod_at IS NOT NULL
    )
    AND (
      r.shipment_code IS NOT NULL
    )
    AND (
      NOT (
        EXISTS(
          SELECT
            1
          FROM container_transport_departure AS d
          WHERE
            (
              d.round_id = r.id
            )
        )
      )
    )
    AND (
      NOT (
        EXISTS(
          SELECT
            1
          FROM linked_history AS h
          WHERE
            (
              (
                h.container_id = c.id
              ) AND (
                h.shipment_id = s.id
              )
            )
        )
      )
    )
  )
UNION ALL
SELECT
  m.record_id,
  CAST(NULL AS CHAR) AS trip_id,
  CAST(NULL AS CHAR) AS trip_code,
  m.container_id,
  CAST(NULL AS CHAR) AS driver_id,
  CAST(NULL AS CHAR) AS vehicle_id,
  CAST('MANIFEST_ONLY' AS CHAR) AS status,
  TIMESTAMP(NULL) AS departed_at,
  TIMESTAMP(NULL) AS arrived_at,
  m.occurred_at,
  CAST(NULL AS JSON) AS cargo,
  TRUE AS manifest_only,
  m.shipment_code,
  CAST(NULL AS CHAR) AS origin_name,
  CAST(NULL AS CHAR) AS destination_name,
  CAST(NULL AS DECIMAL) AS cargo_weight_tons
FROM manifest_history AS m
WHERE
  (
    (
      NOT (
        EXISTS(
          SELECT
            1
          FROM (
            linked_history AS h
              JOIN shipment AS s
                ON (
                  (
                    s.id = h.shipment_id
                  )
                )
          )
          WHERE
            (
              (
                h.container_id = m.container_id
              )
              AND (
                CAST((
                  s.shipment_code
                ) AS CHAR) = CAST((
                  m.shipment_code
                ) AS CHAR)
              )
            )
        )
      )
    )
    AND (
      NOT (
        EXISTS(
          SELECT
            1
          FROM (
            container_control_round AS r
              JOIN container AS c
                ON (
                  (
                    CAST((
                      c.container_code
                    ) AS CHAR) = CAST((
                      r.container_code
                    ) AS CHAR)
                  )
                )
          )
          WHERE
            (
              (
                c.id = m.container_id
              )
              AND (
                CAST((
                  r.shipment_code
                ) AS CHAR) = CAST((
                  m.shipment_code
                ) AS CHAR)
              )
              AND (
                r.epod_at IS NOT NULL
              )
            )
        )
      )
    )
  );
