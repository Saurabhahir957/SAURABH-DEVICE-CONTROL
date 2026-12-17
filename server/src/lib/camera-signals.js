import { z } from 'zod';

const sdp = z.string().min(1).max(12_000);
const candidate = z.object({
  candidate: z.string().min(1).max(2_048),
  sdpMid: z.string().max(256).nullable().optional(),
  sdpMLineIndex: z.number().int().min(0).max(255).nullable().optional()
}).strict();

export const cameraSignalSchema = z.discriminatedUnion('type', [
  z.object({ type: z.literal('offer'), payload: z.object({ sdp }).strict() }).strict(),
  z.object({ type: z.literal('answer'), payload: z.object({ sdp }).strict() }).strict(),
  z.object({ type: z.literal('candidate'), payload: candidate }).strict()
]);

export const isSessionParticipant = (session, userId) =>
  Boolean(userId && (session.user_id === userId || session.admin_id === userId));
