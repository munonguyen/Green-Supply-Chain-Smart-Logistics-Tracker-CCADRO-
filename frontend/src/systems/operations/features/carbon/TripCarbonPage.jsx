import React, { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { api } from '../../../../services/api';
import CarbonAuditHub from './CarbonAuditHub';
import TripLedgerPanel from './TripLedgerPanel';
export default function TripCarbonPage() {
  const { tripId } = useParams();
  const [history, setHistory] = useState([]);
  const [error, setError] = useState('');
  const [ledgerRevision, setLedgerRevision] = useState(0);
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
  }, [tripId, ledgerRevision]);
  return (
    <>
      <CarbonAuditHub tripId={tripId} />
      <TripLedgerPanel
        key={tripId}
        tripId={tripId}
        onChange={() => setLedgerRevision((v) => v + 1)}
      />
      <section className="page-body energy-page">
        <div className="energy-panel">
          <h2>Trạng thái quyết toán và lịch sử ước tính</h2>
          <p>
            Phép tính cự ly × tải trọng × hệ số là ước tính. Không thay thế phép đo tiêu thụ và
            không tự xác nhận kiểm toán.
          </p>
          {error && <p role="alert">{error}</p>}
          <div className="energy-table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Phiên bản</th>
                  <th>Phương pháp</th>
                  <th>CO₂e tổng trong phạm vi</th>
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
                      {c.totalCo2eKg == null
                        ? 'Chưa đủ dữ liệu'
                        : `${Number(c.totalCo2eKg).toLocaleString('vi-VN')} kg`}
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
