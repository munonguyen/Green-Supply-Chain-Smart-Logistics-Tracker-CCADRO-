import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { Leaf, RefreshCw, ArrowRight } from 'lucide-react';
import { useRemoteList, useListPage } from '../../../../hooks/usePagedList';
import Pagination from '../../../../shared/components/pagination/Pagination';
import SearchField from '../../../../shared/components/search/SearchField';
import './energy-audit.css';

const number = (value) =>
  value == null ? '—' : Number(value).toLocaleString('vi-VN', { maximumFractionDigits: 6 });
export default function BenchmarkPage() {
  const [search, setSearch] = useState('');
  const remote = useRemoteList('carbonBenchmarks', { q: search });
  const list = useListPage(remote.items, remote, [search]);
  return (
    <main className="energy-page">
      <header className="energy-heading">
        <div>
          <span className="energy-eyebrow">
            <Leaf size={16} /> DỮ LIỆU THAM CHIẾU
          </span>
          <h1>Đối chuẩn phát thải</h1>
          <p>
            Danh mục cường độ tham chiếu theo hành lang. Số liệu này không phải kết quả đo nhiên
            liệu của đội xe.
          </p>
        </div>
        <Link className="btn btn-primary" to="/operations/carbon">
          Kiểm chứng tiêu thụ <ArrowRight size={16} />
        </Link>
      </header>
      <section className="energy-source">
        <strong>Chưa xác lập chứng nhận hoặc lượng phát thải đã tránh được</strong>
        <p>
          Chênh lệch giữa hai mức tham chiếu không chứng minh mức giảm thực tế. Cần cùng ranh giới
          phát thải, tải trọng, kỳ đo, phương pháp và nguồn bằng chứng trước khi đối chiếu với
          chuyến xe.
        </p>
      </section>
      <section className="energy-panel">
        <header>
          <div>
            <h2>Danh mục từ hệ thống</h2>
            <p>
              Đơn vị: kg CO₂e / tấn·km. Phạm vi TTW/WTW và nguồn chứng nhận chưa được xác minh trong
              danh mục hiện có.
            </p>
          </div>
          <button className="btn btn-secondary" onClick={remote.reload}>
            <RefreshCw size={16} />
            Tải lại
          </button>
        </header>
        <SearchField
          label="Tìm hành lang"
          value={search}
          onValueChange={setSearch}
          placeholder="Tên, khu vực hoặc kỳ tham chiếu"
        />
          {remote.loading && <p role="status">Đang tải dữ liệu…</p>}
        <div className="energy-table-scroll">
          <table>
            <thead>
              <tr>
                <th>Hành lang</th>
                <th>Điểm đi → đến</th>
                <th>Kỳ</th>
                <th>Trung bình tham chiếu</th>
                <th>Mức tốt nhất trong danh mục</th>
                <th>Bằng chứng so sánh</th>
              </tr>
            </thead>
            <tbody>
              {list.items.map((row) => (
                <tr key={row.id}>
                  <td>{row.benchmarkName}</td>
                  <td>
                    {row.originZone} → {row.destinationZone}
                  </td>
                  <td>{row.periodMonth}</td>
                  <td>{number(row.averageCo2ePerTonneKm)}</td>
                  <td>{number(row.bestInClassCo2ePerTonneKm)}</td>
                  <td>Chưa đủ căn cứ xác nhận tính tương đồng</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {!remote.loading && !remote.error && !list.items.length && (
          <p className="energy-empty">Chưa có dữ liệu đối chuẩn phù hợp.</p>
        )}
        <Pagination {...list} label="hành lang tham chiếu" />
      </section>
    </main>
  );
}
