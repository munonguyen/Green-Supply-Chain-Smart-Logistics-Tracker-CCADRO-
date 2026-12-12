import React from "react";
import { fuelStatuses, number } from "../labels";
export default function CarbonSummary({ carbon }) {
  return (
    <div className="carbon-summary">
      <span className="eyebrow">CO₂ TỪ NHIÊN LIỆU</span>
      <strong>
        {carbon?.status === "APPROVED"
          ? number(carbon.co2Kg, " kg CO₂")
          : "Chưa có kết quả được duyệt"}
      </strong>
      <p>
        {fuelStatuses[carbon?.status] || "Chưa có dữ liệu"} · Phạm vi TTW tham
        khảo
      </p>
      {carbon?.factorSource && (
        <a href={carbon.factorSource} target="_blank" rel="noreferrer">
          Nguồn hệ số: {carbon.factorVersion}
        </a>
      )}
      <p className="muted">
        Không bao gồm phát thải sản xuất nhiên liệu. Chưa phải kết quả WTW CO₂e
        hoặc đo khí thải trực tiếp.
      </p>
    </div>
  );
}
