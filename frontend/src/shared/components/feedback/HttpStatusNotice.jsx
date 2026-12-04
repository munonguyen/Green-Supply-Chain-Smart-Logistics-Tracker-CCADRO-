import React from 'react';
import { Link } from 'react-router-dom';
import { CircleAlert } from 'lucide-react';
import { getHttpStatus } from '@/config/httpStatus';
import './httpStatus.css';

export default function HttpStatusNotice({ error, guidance }) {
  const status = getHttpStatus(error?.status);
  const time = error?.retryAt && new Date(error.retryAt);
  const hasHttpCode = Number.isInteger(error?.status) && error.status >= 400 && error.status < 600;
  return (
    <div className="http-notice" role="alert">
      <CircleAlert size={22} aria-hidden="true" />
      <div>
        {hasHttpCode && <small>HTTP {error.status}</small>}
        <strong>{status?.title || 'Chưa xác nhận được kết quả'}</strong>
        <p>{guidance || status?.guidance || 'Kiểm tra kết nối và trạng thái bản ghi trước khi gửi lại.'}</p>
        {time && <p>Máy chủ đề nghị thử lại từ <time dateTime={time.toISOString()}>{time.toLocaleString('vi-VN')}</time>.</p>}
        {status && <Link to={`/error/${error.status}`} target="_blank" rel="noopener noreferrer">Xem hướng dẫn trong thẻ mới</Link>}
      </div>
    </div>
  );
}
