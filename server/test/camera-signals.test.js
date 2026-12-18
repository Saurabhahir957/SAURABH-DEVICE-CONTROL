import test from 'node:test';
import assert from 'node:assert/strict';
import { cameraSignalSchema, isSessionParticipant } from '../src/lib/camera-signals.js';

test('accepts a bounded WebRTC offer or ICE candidate', () => {
  assert.equal(cameraSignalSchema.safeParse({ type: 'offer', payload: { sdp: 'v=0\\r\\n' } }).success, true);
  assert.equal(cameraSignalSchema.safeParse({ type: 'candidate', payload: {
    candidate: 'candidate:1 1 UDP 1 192.0.2.1 1234 typ host', sdpMid: '0', sdpMLineIndex: 0
  } }).success, true);
});
test('rejects unsupported signal types and oversized payloads', () => {
  assert.equal(cameraSignalSchema.safeParse({ type: 'file', payload: { path: '/private' } }).success, false);
  assert.equal(cameraSignalSchema.safeParse({ type: 'offer', payload: { sdp: 'x'.repeat(16001) } }).success, false);
});
test('only the two session participants may exchange signals', () => {
  const session = { user_id: 'child-user', admin_id: 'parent-user' };
  assert.equal(isSessionParticipant(session, 'child-user'), true);
  assert.equal(isSessionParticipant(session, 'parent-user'), true);
  assert.equal(isSessionParticipant(session, 'stranger'), false);
});
