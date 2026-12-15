import React, { useState } from 'react';
import { ClipboardCheck, MessageSquare } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import AdminApplicationsTab from '../admin/features/recruitment/AdminApplicationsTab';
import QualityReviewsTab from './QualityReviewsTab';
import './review-workspace.css';

export default function ReviewWorkspacePage() {
  const { user } = useAuth();
  const [tab, setTab] = useState('applications');
  return (
    <div className="page-body review-workspace">
      <div className="card review-page-header">
        <h2>Kiểm duyệt & chất lượng</h2>
        <p className="review-description">
          Thẩm định hồ sơ ứng tuyển, tiếp nhận phản hồi và theo dõi kết quả xử lý.
        </p>
      </div>
      <section className="card review-content" aria-label="Nghiệp vụ kiểm duyệt">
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
      </section>
    </div>
  );
}
