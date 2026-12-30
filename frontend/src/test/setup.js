import '@testing-library/jest-dom';
import { configure } from '@testing-library/dom';

// UI workflow suites include animations and lazy-loaded maps on shared CI workers.
configure({ asyncUtilTimeout: 5000 });

// Polyfill IntersectionObserver for jsdom (used by motion/react whileInView)
if (typeof window !== 'undefined' && !window.IntersectionObserver) {
  class IntersectionObserverMock {
    constructor(cb) {
      this._cb = cb;
    }
    observe() {}
    unobserve() {}
    disconnect() {}
  }
  window.IntersectionObserver = IntersectionObserverMock;
  global.IntersectionObserver = IntersectionObserverMock;
}
