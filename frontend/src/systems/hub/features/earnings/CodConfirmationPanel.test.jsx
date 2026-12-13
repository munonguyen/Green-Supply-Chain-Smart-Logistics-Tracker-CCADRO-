import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe,it,expect,vi } from 'vitest';
import CodConfirmationPanel from './CodConfirmationPanel';
import { api } from '../../../../services/api';
vi.mock('../../../../services/api',()=>({api:{confirmHubShipperCod:vi.fn(),confirmHubQrCod:vi.fn()}}));
describe('COD evidence confirmation',()=>{
  it('keeps a pending receipt visible after a rejected independent review',async()=>{
    api.confirmHubShipperCod.mockRejectedValue(new Error('Người gửi không được tự xác nhận'));
    const refresh=vi.fn();render(<CodConfirmationPanel refresh={refresh} remittances={[{receiptCode:'R1',confirmationStatus:'PENDING_CONFIRMATION',remittedAmountVnd:100000}]} />);
    fireEvent.change(screen.getByLabelText('Chứng từ R1'),{target:{value:'PROOF-TEST-0001'}});
    fireEvent.click(screen.getByRole('button',{name:'Xác nhận đã đối soát'}));
    await waitFor(()=>expect(screen.getByRole('status')).toHaveTextContent('không được tự xác nhận'));
    expect(refresh).not.toHaveBeenCalled();expect(screen.getByLabelText('Chứng từ R1')).toBeVisible();
  });
  it('never offers confirmed or unverified legacy receipts for approval',()=>{
    render(<CodConfirmationPanel remittances={[{receiptCode:'OLD',confirmationStatus:'LEGACY_UNVERIFIED'},{receiptCode:'DONE',confirmationStatus:'CONFIRMED'}]} refresh={vi.fn()} />);
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });
});
