import { Input, DataTable } from '@/shared/components/ui/Controls';
import React, { useEffect, useState } from 'react';
import { api } from '../../../../services/api';
export default function MonthlyCarbonReport({ own = false }) {
  const [month, setMonth] = useState(new Date().toISOString().slice(0, 7));
  const [data, setData] = useState(null),
    [error, setError] = useState('');
  useEffect(() => {
    let active = true;
    setData(null);
    setError('');
    if (!month) {
      setError('Chọn tháng để xem báo cáo');
      return () => {
        active = false;
      };
    }
    (own ? api.getOwnCarbonSummary(month) : api.getCarbonSummary(month))
      .then((r) => {
        if (active) {
          if (!r.result) throw new Error('Chưa nhận được báo cáo');
          setData(r.result);
        }
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [month, own]);
  return (
    <section className="page-body energy-page">
      <h1>Báo cáo CO₂ theo tháng</h1>
      <p>
        Ước tính CO₂ từ nhiên liệu khai báo · TTW · tháng kết thúc chuyến theo UTC. Mỗi chuyến chỉ
        lấy phiên bản hiện hành; chưa phải CO₂e WTW hoặc chứng nhận ISO/GLEC.
      </p>
      <label>
        Tháng{' '}
        <Input type="month" required value={month} onChange={(e) => setMonth(e.target.value)} />
      </label>
      {error && <p role="alert">{error}</p>}
      {data && (
        <>
          <p>
            {data.tripCount
              ? `${data.tripCount} chuyến · ${Number(data.totalCo2Kg).toLocaleString('vi-VN')} kg CO₂ TTW`
              : 'Chưa có kết quả nhiên liệu hợp lệ trong tháng'}
          </p>
          <DataTable>
            <thead>
              <tr>
                <th>Chuyến</th>
                <th>Phiên bản</th>
                <th>Lít tiêu thụ khai báo</th>
                <th>kg CO₂ TTW</th>
                <th>Hệ số</th>
              </tr>
            </thead>
            <tbody>
              {data.rows.map((row) => (
                <tr key={row.tripId}>
                  <td>{row.tripId}</td>
                  <td>{row.version}</td>
                  <td>{row.liters}</td>
                  <td>{row.ttwCo2Kg}</td>
                  <td>
                    <a href={row.factorSource} target="_blank" rel="noreferrer">
                      {row.factorVersion}
                    </a>
                  </td>
                </tr>
              ))}
            </tbody>
          </DataTable>
        </>
      )}
    </section>
  );
}
