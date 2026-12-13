import React, { useId, useLayoutEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';

const dialogs = [];
const backgrounds = new Map();
let bodyOverflow = '';
function restore(element, original) {
  element.inert = original.inert;
  if (original.hidden == null) element.removeAttribute('aria-hidden');
  else element.setAttribute('aria-hidden', original.hidden);
}
function updateBackground() {
  const top = dialogs.at(-1)?.host;
  if (!top) {
    backgrounds.forEach((original, element) => restore(element, original));
    backgrounds.clear();
    document.body.style.overflow = bodyOverflow;
    return;
  }
  for (const element of document.body.children) {
    if (!backgrounds.has(element))
      backgrounds.set(element, {
        inert: element.inert,
        hidden: element.getAttribute('aria-hidden')
      });
    if (element === top) restore(element, backgrounds.get(element));
    else {
      element.inert = true;
      element.setAttribute('aria-hidden', 'true');
    }
  }
  document.body.style.overflow = 'hidden';
}
const focusable =
  'button:not(:disabled),input:not(:disabled),select:not(:disabled),textarea:not(:disabled),a[href],[tabindex]:not([tabindex="-1"])';
const controls = (root) =>
  [...root.querySelectorAll(focusable)].filter(
    (el) =>
      !el.closest('[hidden],[inert],[aria-hidden="true"]') &&
      getComputedStyle(el).display !== 'none' &&
      getComputedStyle(el).visibility !== 'hidden'
  );

export default function ModalDialog({
  isOpen = true,
  onClose,
  title,
  subtitle,
  maxWidth = 540,
  children
}) {
  const titleId = useId();
  const descriptionId = useId();
  const dialog = useRef(null);
  const anchor = useRef(null);
  const close = useRef(onClose);
  const [host] = useState(() => document.createElement('div'));
  useLayoutEffect(() => {
    close.current = onClose;
  }, [onClose]);
  useLayoutEffect(() => {
    if (!isOpen) return undefined;
    const opener = document.activeElement;
    const shell = anchor.current?.closest('.lv-console,.lv-driver,.lv-hub,.lv-customer');
    host.className = `ds-modal-root ${
      shell?.className
        .split(' ')
        .filter((c) => c.startsWith('lv-'))
        .join(' ') || ''
    }`;
    document.body.appendChild(host);
    if (!dialogs.length) bodyOverflow = document.body.style.overflow;
    // React runs child layout effects first when both dialogs mount together.
    const childIndex = dialogs.findIndex((entry) => host.contains(entry.anchor));
    const entry = { ref: dialog, host, anchor: anchor.current };
    if (childIndex < 0) dialogs.push(entry);
    else dialogs.splice(childIndex, 0, entry);
    updateBackground();
    if (dialogs.at(-1)?.ref === dialog) (controls(dialog.current)[0] || dialog.current).focus();
    const keydown = (event) => {
      if (dialogs.at(-1)?.ref !== dialog) return;
      if (event.key === 'Escape' && close.current) {
        event.preventDefault();
        event.stopPropagation();
        close.current();
      } else if (event.key === 'Tab') {
        const items = controls(dialog.current);
        const first = items[0] || dialog.current;
        const last = items.at(-1) || dialog.current;
        if (
          !dialog.current.contains(document.activeElement) ||
          (event.shiftKey && document.activeElement === first) ||
          (!event.shiftKey && document.activeElement === last) ||
          !items.length
        ) {
          event.preventDefault();
          (event.shiftKey ? last : first).focus();
        }
      }
    };
    document.addEventListener('keydown', keydown, true);
    return () => {
      document.removeEventListener('keydown', keydown, true);
      const index = dialogs.findIndex((entry) => entry.ref === dialog);
      if (index >= 0) dialogs.splice(index, 1);
      host.remove();
      backgrounds.delete(host);
      updateBackground();
      if (opener?.isConnected && !opener.closest('[inert],[aria-hidden="true"]')) opener.focus();
    };
  }, [isOpen, host]);
  return (
    <>
      <span hidden ref={anchor} />
      {isOpen &&
        createPortal(
          <div
            className="ds-modal-backdrop"
            onClick={(event) => {
              if (dialogs.at(-1)?.ref === dialog && event.target === event.currentTarget)
                close.current?.();
            }}
          >
            <div
              ref={dialog}
              className="card ds-modal"
              role="dialog"
              aria-modal="true"
              aria-labelledby={title ? titleId : undefined}
              aria-label={title ? undefined : 'Hộp thoại'}
              aria-describedby={subtitle ? descriptionId : undefined}
              tabIndex={-1}
              style={{ maxWidth }}
            >
              {(title || subtitle) && (
                <div className="ds-modal-heading">
                  {title && <h4 id={titleId}>{title}</h4>}
                  {subtitle && <p id={descriptionId}>{subtitle}</p>}
                </div>
              )}
              {children}
            </div>
          </div>,
          host
        )}
    </>
  );
}
