import React, { useState } from 'react';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import ModalDialog from '../shared/components/ui/ModalDialog';
import { Button, Input } from '../shared/components/ui/Controls';

it('names the dialog, focuses content, traps Tab and restores focus after Escape', () => {
  function Harness() {
    const [open, setOpen] = useState(false);
    return (
      <>
        <button onClick={() => setOpen(true)}>Mở</button>
        <ModalDialog
          isOpen={open}
          title="Thông tin chuyến"
          subtitle="Dữ liệu máy chủ"
          onClose={() => setOpen(false)}
        >
          <Input aria-label="Mã chuyến" />
          <Button>Lưu</Button>
        </ModalDialog>
      </>
    );
  }
  render(<Harness />);
  const opener = screen.getByRole('button', { name: 'Mở' });
  opener.focus();
  fireEvent.click(opener);
  const dialog = screen.getByRole('dialog', { name: 'Thông tin chuyến' });
  expect(dialog).toHaveAccessibleDescription('Dữ liệu máy chủ');
  const input = screen.getByRole('textbox', { name: 'Mã chuyến' });
  expect(input).toHaveFocus();
  fireEvent.keyDown(document, { key: 'Tab', shiftKey: true });
  expect(screen.getByRole('button', { name: 'Lưu' })).toHaveFocus();
  fireEvent.keyDown(document, { key: 'Tab' });
  expect(input).toHaveFocus();
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(opener).toHaveFocus();
  expect(document.body.style.overflow).toBe('');
});

it('keeps a nested modal open until its own Escape and restores the lower dialog', () => {
  function Harness() {
    const [inner, setInner] = useState(false);
    return (
      <ModalDialog title="Ngoài" onClose={vi.fn()}>
        <button onClick={() => setInner(true)}>Mở trong</button>
        <ModalDialog isOpen={inner} title="Trong" onClose={() => setInner(false)}>
          <Input aria-label="Nội dung" />
        </ModalDialog>
      </ModalDialog>
    );
  }
  render(<Harness />);
  const opener = screen.getByRole('button', { name: 'Mở trong' });
  opener.focus();
  fireEvent.click(opener);
  expect(screen.getByRole('dialog', { name: 'Trong' })).toBeInTheDocument();
  fireEvent.keyDown(document, { key: 'Escape' });
  expect(screen.getByRole('dialog', { name: 'Ngoài' })).toBeInTheDocument();
  expect(opener).toHaveFocus();
});

it('prevents duplicate actions while busy and connects validation messages', () => {
  const action = vi.fn();
  const { rerender } = render(
    <>
      <Button busy onClick={action}>
        Lưu
      </Button>
      <Input aria-label="Nhiên liệu" invalid errorId="fuel-error" />
      <p id="fuel-error">Nhập số dương</p>
    </>
  );
  fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
  expect(action).not.toHaveBeenCalled();
  expect(screen.getByRole('textbox')).toHaveAccessibleDescription('Nhập số dương');
  expect(screen.getByRole('textbox')).toHaveAttribute('aria-invalid', 'true');
  act(() => rerender(<Button onClick={action}>Lưu</Button>));
  fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
  expect(action).toHaveBeenCalledOnce();
});

it('restores background and scrolling when an entire nested modal tree unmounts', () => {
  const background = document.createElement('main');
  background.setAttribute('aria-hidden', 'false');
  document.body.appendChild(background);
  document.body.style.overflow = 'auto';
  const { unmount } = render(
    <ModalDialog title="Parent">
      <ModalDialog title="Child">
        <Input aria-label="Value" />
      </ModalDialog>
    </ModalDialog>
  );
  expect(screen.getByRole('dialog', { name: 'Child' })).toBeInTheDocument();
  expect(screen.getByRole('textbox', { name: 'Value' })).toHaveFocus();
  expect(document.body.style.overflow).toBe('hidden');
  expect(background).toHaveAttribute('aria-hidden', 'true');
  unmount();
  expect(background).toHaveAttribute('aria-hidden', 'false');
  expect(background.inert).not.toBe(true);
  expect(document.body.style.overflow).toBe('auto');
  background.remove();
  document.body.style.overflow = '';
});
