import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ClipboardCheck, Leaf, MessageSquare, LogOut } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import AdminApplicationsTab from '../admin/features/recruitment/AdminApplicationsTab';
import QualityReviewsTab from './QualityReviewsTab';
import './review-workspace.css';

export default function ReviewWorkspacePage() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [tab, setTab] = useState('applications');
  return (
    <div className="review-workspace">
      <header className="review-header">
        <Link to="/" className="review-brand">
          <Leaf size={26} /> Verdant
        </Link>
        <div>
          <span>{user?.fullName || user?.username} · Kiểm duyệt & chất lượng</span>
          {user?.role === 'ADMIN' && <Link to="/portal">Điều hành</Link>}
          <button
            type="button"
            onClick={async () => {
              await logout();
              navigate('/login');
            }}
          >
            <LogOut size={16} /> Đăng xuất
          </button>
        </div>
      </header>
      <main className="review-main">
        <p className="review-eyebrow">KHÔNG GIAN LÀM VIỆC</p>
        <h1>Kiểm duyệt & chất lượng</h1>
        <p className="review-description">
          Thẩm định hồ sơ ứng tuyển, tiếp nhận phản hồi và theo dõi kết quả xử lý.
        </p>
        <nav className="review-tabs" aria-label="Nghiệp vụ kiểm duyệt">
          <button
            type="button"
            aria-current={tab === 'applications' ? 'page' : undefined}
            onClick={() => setTab('applications')}
          >
            <ClipboardCheck size={18} /> Hồ sơ ứng tuyển
          </button>
          <button
            type="button"
            aria-current={tab === 'quality' ? 'page' : undefined}
            onClick={() => setTab('quality')}
          >
            <MessageSquare size={18} /> Đánh giá chất lượng
          </button>
        </nav>
        {tab === 'applications' ? (
          <AdminApplicationsTab canApprove actorUsername={user?.username} />
        ) : (
          <QualityReviewsTab />
        )}
      </main>
    </div>
  );
}
