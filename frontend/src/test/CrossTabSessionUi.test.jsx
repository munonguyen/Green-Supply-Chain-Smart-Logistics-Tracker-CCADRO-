import React from 'react';
import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from '../context/AuthContext';
import { api } from '../services/api';

const descriptor = Object.getOwnPropertyDescriptor(window, 'localStorage');
let values;
beforeEach(() => {
  values = new Map([
    ['ccadro_user', JSON.stringify({username:'old-ops',role:'OPERATOR'})],
    ['ccadro_token','opaque-a']
  ]);
  Object.defineProperty(window,'localStorage',{configurable:true,value:{
    getItem:key=>values.get(key)??null,setItem:(key,value)=>values.set(key,value),removeItem:key=>values.delete(key)
  }});
});
afterEach(() => {vi.restoreAllMocks();Object.defineProperty(window,'localStorage',descriptor);});
function Status() {
  const {user,sessionChecking}=useAuth();
  return <><span data-testid="actor">{user?.username}</span><span data-testid="checking">{String(sessionChecking)}</span></>;
}
function change(token) {
  if(token)values.set('ccadro_token',token);else values.delete('ccadro_token');
  window.dispatchEvent(new StorageEvent('storage',{key:'ccadro_token',newValue:token}));
}
it('hides the old account while verifying an account signed in by another tab',async()=>{
  let resolve;
  vi.spyOn(api,'getOwnProfile').mockImplementation(()=>new Promise(done=>{resolve=done;}));
  render(<AuthProvider><Status/></AuthProvider>);
  expect(screen.getByTestId('actor')).toHaveTextContent('old-ops');
  act(()=>change('opaque-b'));
  expect(screen.getByTestId('actor')).toBeEmptyDOMElement();
  expect(screen.getByTestId('checking')).toHaveTextContent('true');
  await act(async()=>resolve({result:{username:'new-reviewer',status:'ACTIVE',roles:[{name:'REVIEWER'}]}}));
  expect(screen.getByTestId('actor')).toHaveTextContent('new-reviewer');
  expect(JSON.parse(values.get('ccadro_user')).role).toBe('REVIEWER');
});
it('cannot resurrect a profile when another tab logs out while profile lookup is pending',async()=>{
  let resolve;
  vi.spyOn(api,'getOwnProfile').mockImplementation(()=>new Promise(done=>{resolve=done;}));
  render(<AuthProvider><Status/></AuthProvider>);
  act(()=>change('opaque-b'));
  act(()=>change(null));
  await act(async()=>resolve({result:{username:'stale-result',roles:[{name:'REVIEWER'}]}}));
  expect(screen.getByTestId('actor')).toBeEmptyDOMElement();
  expect(screen.getByTestId('checking')).toHaveTextContent('false');
  expect(values.get('ccadro_token')).toBeUndefined();
});

const jwt = (sub, exp) => 'eyJtest.'+btoa(JSON.stringify({sub,sid:'reload-session',exp}))+'.signature';
it('restores an expired access session on reload through the cookie-only API and a verified profile',async()=>{
  values.set('ccadro_token',jwt('old-ops',1));
  const next=jwt('old-ops',Math.floor(Date.now()/1000)+900);
  vi.spyOn(api,'refreshToken').mockResolvedValue({token:next});
  vi.spyOn(api,'getOwnProfile').mockResolvedValue({result:{username:'old-ops',status:'ACTIVE',roles:[{name:'OPERATOR'}]}});
  await act(async()=>render(<AuthProvider><Status/></AuthProvider>));
  expect(api.refreshToken).toHaveBeenCalledWith();
  expect(screen.getByTestId('actor')).toHaveTextContent('old-ops');
  expect(screen.getByTestId('checking')).toHaveTextContent('false');
  expect(values.get('ccadro_token')).toBe(next);
  expect(values.get('ccadro_refresh_token')).toBeUndefined();
});

it('replaces a mismatched saved account with the server profile on a valid JWT reload',async()=>{
  values.set('ccadro_token',jwt('new-reviewer',Math.floor(Date.now()/1000)+900));
  vi.spyOn(api,'introspect').mockResolvedValue({result:{valid:true}});
  vi.spyOn(api,'getOwnProfile').mockResolvedValue({result:{username:'new-reviewer',status:'ACTIVE',roles:[{name:'REVIEWER'}]}});
  await act(async()=>render(<AuthProvider><Status/></AuthProvider>));
  expect(screen.getByTestId('actor')).toHaveTextContent('new-reviewer');
  expect(JSON.parse(values.get('ccadro_user')).role).toBe('REVIEWER');
});
