import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Briefcase, Lock, UserPlus } from 'lucide-react';
import BrandLogo from '../../../../shared/components/ui/CcadroLogo';

export default function AuthPageHeader({ registration = false }) {
  return (
    <header className="auth-page-header">
      <Link to="/" aria-label="Về trang chủ">
        <BrandLogo showText subtitle="Green Supply Chain" />
      </Link>
      <nav aria-label="Điều hướng tài khoản">
        <Link to="/"><ArrowLeft size={16} /> Trang chủ</Link>
        {!registration && <Link to="/careers"><Briefcase size={16} /> Tuyển dụng</Link>}
        {registration
          ? <Link className="auth-entry" to="/login"><Lock size={16} /> Đăng nhập</Link>
          : <Link className="auth-entry" to="/register"><UserPlus size={16} /> Đăng ký</Link>}
      </nav>
    </header>
  );
}
