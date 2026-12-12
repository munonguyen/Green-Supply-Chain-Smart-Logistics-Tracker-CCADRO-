import React, { useCallback, useEffect, useState } from "react";
import { api } from "../api";
import { number } from "../labels";
import { reportCsv } from "../csv";
export default function ReportsPage({ onError }) {
  const [rows, setRows] = useState(null);
  const load = useCallback(() => api.report().then(setRows), []);
  useEffect(() => {
    load().catch(onError);
  }, [load, onError]);
  function download() {
    const url = URL.createObjectURL(
      new Blob([reportCsv(rows)], { type: "text/csv;charset=utf-8" }),
    );
    const link = document.createElement("a");
    link.href = url;
    link.download = "verdant-co2-ttw.csv";
    link.click();
    URL.revokeObjectURL(url);
  }
  const total = rows?.reduce((sum, row) => sum + Number(row.co2Kg), 0);
  return (
    <>
      <div className="page-heading">
        <div>
          <p className="eyebrow">NHIÊN LIỆU VÀ PHÁT THẢI</p>
          <h1>CO₂ TTW tham khảo</h1>
          <p>Chỉ tính bản khai mới nhất đã được điều phối duyệt.</p>
        </div>
        <div className="actions">
          <button onClick={() => load().catch(onError)}>Tải lại</button>
          <button
            className="primary"
            disabled={!rows?.length}
            onClick={download}
          >
            Tải CSV
          </button>
        </div>
      </div>
      <section className="panel scope-note">
        <h2>
          {rows?.length
            ? number(total, " kg CO₂")
            : "Chưa có kết quả được duyệt"}
        </h2>
        <p>
          Nhiên liệu đã đối chiếu × hệ số diesel tham khảo EPA 2025. Nhiên liệu
          toàn chu kỳ đã gồm chạy rỗng nên không cộng thêm phát thải theo km.
        </p>
        <p className="muted">
          Chưa bao gồm sản xuất/cung cấp nhiên liệu, chưa kiểm chứng độ phù hợp
          của hệ số cho từng lô nhiên liệu Việt Nam. Không phải WTW CO₂e hay
          chứng nhận ISO/GLEC.
        </p>
      </section>
      <section className="panel">
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th>Đơn / khách hàng</th>
                <th>Hành trình</th>
                <th>Nhiên liệu</th>
                <th>CO₂ TTW tham khảo</th>
                <th>Nguồn hệ số</th>
              </tr>
            </thead>
            <tbody>
              {rows?.map((row) => (
                <tr key={row.shipmentId}>
                  <td>
                    <strong>#{row.shipmentId}</strong>
                    <span className="cell-sub">{row.customerName}</span>
                  </td>
                  <td>
                    {row.origin}
                    <span className="cell-sub">→ {row.destination}</span>
                  </td>
                  <td>{number(row.consumedLiters, " L")}</td>
                  <td>
                    {number(row.co2Kg, " kg")}
                    <span className="cell-sub">Bản khai {row.revision}</span>
                  </td>
                  <td>
                    <a href={row.factorSource} target="_blank" rel="noreferrer">
                      {row.factorVersion}
                    </a>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {rows && !rows.length && (
          <p className="empty">Không coi thiếu dữ liệu là phát thải bằng 0.</p>
        )}
      </section>
    </>
  );
}
