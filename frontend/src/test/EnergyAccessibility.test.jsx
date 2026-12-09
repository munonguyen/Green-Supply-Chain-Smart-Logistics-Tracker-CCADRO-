import React, { useState } from 'react';
import { render, screen, fireEvent } from '@testing-library/react';
import { describe, it, expect, vi } from 'vitest';
import EnergyNavigation from '../systems/operations/features/carbon/components/EnergyNavigation';
import EnergyReviewDialog from '../systems/operations/features/carbon/components/EnergyReviewDialog';
function Tabs() {
  const [value, setValue] = useState('overview');
  return <EnergyNavigation id="qa-energy" value={value} onChange={setValue} />;
}
function Review({ record, onSave }) {
  const [open, setOpen] = useState(false);
  const [reference, setReference] = useState('');
  return (
    <>
      <button onClick={() => setOpen(true)}>Mở hồ sơ QA</button>
      <EnergyReviewDialog
        review={open ? record : null}
        setReview={(value) => setOpen(Boolean(value))}
        reviewReference={reference}
        setReviewReference={setReference}
        busy={false}
        reviewSave={onSave}
      />
    </>
  );
}
const valid = {
  id: 'qa-1',
  submitted_by: 'driver',
  status: 'SUBMITTED',
  actual_main_liters: 12,
  measurement_json: '{"counterOrTankStart":100,"counterOrTankEnd":112}',
  conditions_json: '[]'
};
describe('Energy keyboard navigation and independent review', () => {
  it('moves between tabs with arrows, Home and End while exposing the selected tab', () => {
    render(<Tabs />);
    const tabs = screen.getAllByRole('tab');
    tabs[0].focus();
    fireEvent.keyDown(tabs[0], { key: 'ArrowRight' });
    expect(tabs[1]).toHaveFocus();
    expect(tabs[1]).toHaveAttribute('aria-selected', 'true');
    fireEvent.keyDown(tabs[1], { key: 'End' });
    expect(tabs[3]).toHaveFocus();
    fireEvent.keyDown(tabs[3], { key: 'Home' });
    expect(tabs[0]).toHaveFocus();
  });
  it('keeps focus inside review and restores it on Escape without recording a decision', () => {
    const save = vi.fn();
    render(<Review record={valid} onSave={save} />);
    const trigger = screen.getByRole('button', { name: 'Mở hồ sơ QA' });
    trigger.focus();
    fireEvent.click(trigger);
    const close = screen.getByRole('button', { name: 'Đóng thẩm định' });
    expect(close).toHaveFocus();
    fireEvent.keyDown(close, { key: 'Tab', shiftKey: true });
    expect(screen.getByRole('textbox', { name: 'Căn cứ quyết định' })).toHaveFocus();
    fireEvent.keyDown(document.activeElement, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();
    expect(save).not.toHaveBeenCalled();
  });
  it('blocks review when the source evidence cannot be parsed', () => {
    render(<Review record={{ ...valid, measurement_json: 'not valid json' }} onSave={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: 'Mở hồ sơ QA' }));
    fireEvent.change(screen.getByRole('textbox', { name: 'Căn cứ quyết định' }), {
      target: { value: 'QA independent evidence reference' }
    });
    expect(screen.getByRole('alert')).toHaveTextContent('Không đọc được bằng chứng gốc');
    expect(screen.getByRole('button', { name: 'Phê duyệt sau đối chiếu' })).toBeDisabled();
  });
});
