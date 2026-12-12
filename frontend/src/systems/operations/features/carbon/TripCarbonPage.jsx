import React, { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { api } from '../../../../services/api';
import DriverTripWorkflow from '../../../../shared/components/DriverTripWorkflow';
export default function TripCarbonPage() {
  const { tripId } = useParams();
  const [history, setHistory] = useState([]);
  const [error, setError] = useState('');
  useEffect(() => {
    let active = true;
    api
      .getTripCarbon(tripId)
      .then((r) => {
        if (active) setHistory(Array.isArray(r.result) ? r.result : []);
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [tripId]);
  return (
    <>
      <DriverTripWorkflow key={tripId} tripId={tripId} allowStart={false} />
      <Link to="/reports/carbon">Báo cáo CO₂ theo tháng</Link>
      <section className="page-body energy-page">
        <div className="energy-panel">
          <h2>Lịch sử ước tính phát thải</h2>
          <p>
            Sau chuyến dùng lít tiêu thụ khai báo × hệ số CO₂ TTW. Planning theo cự ly/tải trọng là
            mô hình riêng. Các kết quả đều có phạm vi rõ, chưa tự xác nhận đo kiểm thực địa.
          </p>
          {error && <p role="alert">{error}</p>}
          <div className="energy-table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Phiên bản</th>
                  <th>Phương pháp</th>
                  <th>Kết quả ước tính</th>
                  <th>Phạm vi</th>
                  <th>Trạng thái</th>
                </tr>
              </thead>
              <tbody>
                {history.map((c) => (
                  <tr key={c.id}>
                    <td>{c.versionNumber}</td>
                    <td>{c.calculationMethod}</td>
                    <td>
                      {(c.ttwCo2Kg ?? c.totalCo2eKg) == null
                        ? 'Chưa đủ dữ liệu'
                        : `${Number(c.ttwCo2Kg ?? c.totalCo2eKg).toLocaleString('vi-VN')} kg`}
                    </td>
                    <td>
                      {c.accountingBoundary === 'UNSPECIFIED'
                        ? 'Chưa xác minh phạm vi hệ số'
                        : c.accountingBoundary || 'Chưa xác minh'}
                    </td>
                    <td>{c.calculationStatus}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {!history.length && <p className="energy-empty">Chưa có lịch sử tính toán.</p>}
          <Link to={`/trips/${tripId}/tracking`}>Xem dữ liệu hành trình</Link>
        </div>
      </section>
    </>
  );
}
