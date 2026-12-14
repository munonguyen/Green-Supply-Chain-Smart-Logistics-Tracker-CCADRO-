import React from 'react';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api } from '../services/api';
import QualityReviewsTab from '../systems/review/QualityReviewsTab';
import { getAccessibleWorkspaces, getDefaultPortalPath } from '../context/AuthContext';
import { identityProfile } from '../hooks/useLiveIdentity';

const row = {
  id: 'review-1',
  driverCode: 'D-01',
  driverName: 'Tài xế kiểm thử',
  authorName: 'Khách kiểm thử',
  rating: 2,
  comment: 'Giao hàng chậm',
  handlingStatus: 'OPEN',
  version: 0,
  createdAt: '2026-12-14T08:00:00Z'
};
const response = (value) => ({
  code: 1000,
  result: [value],
  pagination: { content: [value], hasNext: false }
});

describe('Reviewer workspace', () => {
  beforeEach(() => {
    vi.spyOn(api, 'getListPage').mockResolvedValue(response(row));
    vi.spyOn(api, 'handleQualityReview');
  });
  afterEach(() => vi.restoreAllMocks());

  it('recognizes REVIEWER from live IAM and routes it only to the review workspace', () => {
    const user = identityProfile({
      id: 'r1',
      username: 'reviewer',
      status: 'ACTIVE',
      roles: [{ name: 'REVIEWER' }]
    });
    expect(user.role).toBe('REVIEWER');
    expect(getDefaultPortalPath(user)).toBe('/review');
    expect(getAccessibleWorkspaces(user).map((w) => w.path)).toEqual(['/review']);
  });

  it('accepts feedback, records measures, then requires an outcome before closure', async () => {
    const progress = {
      ...row,
      handlingStatus: 'IN_PROGRESS',
      correctiveAction: 'Đối chiếu chuyến',
      version: 1,
      handledBy: 'reviewer'
    };
    api.handleQualityReview.mockResolvedValueOnce({ code: 1000, result: progress });
    render(
      <MemoryRouter>
        <QualityReviewsTab />
      </MemoryRouter>
    );
    fireEvent.click(await screen.findByRole('button', { name: /2\/5/ }));
    expect(
      within(screen.getByLabelText('Trạng thái xử lý')).queryByRole('option', {
        name: 'Đã giải quyết'
      })
    ).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Biện pháp xử lý *'), {
      target: { value: 'Đối chiếu chuyến' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu xử lý' }));
    await waitFor(() =>
      expect(api.handleQualityReview).toHaveBeenCalledWith('review-1', {
        status: 'IN_PROGRESS',
        correctiveAction: 'Đối chiếu chuyến',
        resolution: '',
        version: 0
      })
    );
    await screen.findByText('Đã lưu biện pháp và trạng thái xử lý.');
    fireEvent.change(screen.getByLabelText('Trạng thái xử lý'), { target: { value: 'RESOLVED' } });
    expect(screen.getByLabelText('Kết quả phản hồi cho khách hàng *')).toBeRequired();
    api.handleQualityReview.mockResolvedValueOnce({
      code: 1000,
      result: {
        ...progress,
        handlingStatus: 'RESOLVED',
        resolution: 'Đã thống nhất với khách',
        version: 2
      }
    });
    fireEvent.change(screen.getByLabelText('Kết quả phản hồi cho khách hàng *'), {
      target: { value: 'Đã thống nhất với khách' }
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu xử lý' }));
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Lưu xử lý' })).not.toBeInTheDocument()
    );
    expect(api.handleQualityReview).toHaveBeenLastCalledWith(
      'review-1',
      expect.objectContaining({ version: 1, status: 'RESOLVED' })
    );
  });

  it('does not claim success on API failure and blocks stale writes until reselected', async () => {
    api.handleQualityReview.mockRejectedValue(
      Object.assign(new Error('Đã được người khác cập nhật'), { status: 409 })
    );
    render(
      <MemoryRouter>
        <QualityReviewsTab />
      </MemoryRouter>
    );
    fireEvent.click(await screen.findByRole('button', { name: /2\/5/ }));
    fireEvent.change(screen.getByLabelText('Biện pháp xử lý *'), { target: { value: 'Xác minh' } });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu xử lý' }));
    await screen.findByText('Đã được người khác cập nhật');
    expect(screen.queryByText('Đã lưu biện pháp và trạng thái xử lý.')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Lưu xử lý' })).toBeDisabled();
  });

  it('keeps labels stable when reopening a saved action and response', async () => {
    api.getListPage.mockResolvedValue(
      response({
        ...row,
        handlingStatus: 'IN_PROGRESS',
        correctiveAction: 'Đã liên hệ khách',
        resolution: 'Đang đối chiếu lịch giao',
        version: 1
      })
    );
    render(
      <MemoryRouter>
        <QualityReviewsTab />
      </MemoryRouter>
    );
    fireEvent.click(await screen.findByRole('button', { name: /2\/5/ }));
    expect(screen.getByRole('textbox', { name: 'Biện pháp xử lý *' })).toHaveValue(
      'Đã liên hệ khách'
    );
    expect(screen.getByRole('textbox', { name: 'Kết quả phản hồi cho khách hàng' })).toHaveValue(
      'Đang đối chiếu lịch giao'
    );
    expect(screen.getByRole('combobox', { name: 'Trạng thái xử lý' })).toHaveValue('IN_PROGRESS');
  });
});
