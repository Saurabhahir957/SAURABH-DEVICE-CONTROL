import { createServer } from 'node:http';
import { app } from './app.js';
import { config } from './config.js';
import { attachSignal } from './signal.js';
import { cleanupExpiredConsents } from './cleanup.js';

const server = createServer(app);
attachSignal(server);
server.listen(config.port, () => console.log(`SDC API listening on :${config.port}`));
cleanupExpiredConsents().catch(err => console.error('SDC cleanup failed', err.message));
const cleanupTimer = setInterval(() => cleanupExpiredConsents().catch(err => console.error('SDC cleanup failed', err.message)), 5 * 60_000);
cleanupTimer.unref?.();
