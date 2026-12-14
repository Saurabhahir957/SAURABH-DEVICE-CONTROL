import { createServer } from 'node:http';
import { app } from './app.js';
import { config } from './config.js';
import { attachSignal } from './signal.js';

const server = createServer(app);
attachSignal(server);
server.listen(config.port, () => console.log(`SDC API listening on :${config.port}`));
