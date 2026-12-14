import React from 'react';
import { MotionConfig } from 'motion/react';
import ReactDOM from 'react-dom/client';
import App from './app/App';
import './index.css';
import './shared/effects/halvi-effects.css';
import './styles/verdant.css';
import './styles/console-workspace.css';

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <MotionConfig reducedMotion="user">
      <App />
    </MotionConfig>
  </React.StrictMode>
);
