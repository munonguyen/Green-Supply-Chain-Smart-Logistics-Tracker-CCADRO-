import React from 'react';
import { render,screen,fireEvent } from '@testing-library/react';
import { describe,it,expect,vi } from 'vitest';
import PhotoPodModal from '../systems/hub/shared/PhotoPodModal';
const item={itemCode:'PKG-TEST',consigneeName:'Receiver',parcelCount:1,recipientOtpCode:'6824',deliveryLat:21,deliveryLng:105,codAmountVnd:100000};
describe('POD evidence for live accounts',()=>{
  it('does not create a sample image, receiver signature or reveal the OTP',()=>{
    const confirm=vi.fn();render(<PhotoPodModal item={item} policy={{requirePhotoPod:true}} onClose={vi.fn()} onConfirmPod={confirm} />);
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(screen.queryByText(/Geotag Timestamp Valid/)).not.toBeInTheDocument();
    expect(screen.queryByPlaceholderText(/6824/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByTestId('btn-confirm-photo-pod'));
    expect(confirm).not.toHaveBeenCalled();expect(screen.getByText(/Bắt buộc chụp ảnh thực tế/)).toBeInTheDocument();
  });
});
