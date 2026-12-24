#!/usr/bin/env node
'use strict';

/**
 * tick.sh Windows Desktop Launcher
 * Serves the bundled static web app strictly on 127.0.0.1 (http://localhost:45781)
 * and opens a frameless native desktop app window via Edge/Chrome with persistent login.
 */

const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const { spawn } = require('child_process');

const PREFERRED_PORT = 45781;
const HOST = '127.0.0.1';

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon',
  '.txt': 'text/plain; charset=utf-8',
};

function resolveWebRoot() {
  const bundled = path.join(__dirname, 'web');
  if (fs.existsSync(path.join(bundled, 'index.html'))) {
    return bundled;
  }
  if (!process.pkg) {
    const devFallback = path.resolve(__dirname, '..', 'web');
    if (fs.existsSync(path.join(devFallback, 'index.html'))) {
      return devFallback;
    }
  }
  throw new Error('Could not locate bundled tick.sh web assets.');
}

function findWindowsBrowser() {
  if (process.platform !== 'win32') return null;
  const programFiles = process.env['ProgramFiles'] || 'C:\\Program Files';
  const programFilesX86 = process.env['ProgramFiles(x86)'] || 'C:\\Program Files (x86)';
  const localAppData = process.env['LOCALAPPDATA'] || path.join(os.homedir(), 'AppData', 'Local');

  const paths = [
    path.join(programFilesX86, 'Microsoft', 'Edge', 'Application', 'msedge.exe'),
    path.join(programFiles, 'Microsoft', 'Edge', 'Application', 'msedge.exe'),
    path.join(programFiles, 'Google', 'Chrome', 'Application', 'chrome.exe'),
    path.join(programFilesX86, 'Google', 'Chrome', 'Application', 'chrome.exe'),
    path.join(localAppData, 'Google', 'Chrome', 'Application', 'chrome.exe'),
    path.join(localAppData, 'BraveSoftware', 'Brave-Browser', 'Application', 'brave.exe'),
  ];

  for (const exePath of paths) {
    try {
      if (fs.existsSync(exePath)) return exePath;
    } catch (_e) {}
  }
  return null;
}

function getProfileDataDir() {
  const base =
    process.env['LOCALAPPDATA'] ||
    path.join(os.homedir(), process.platform === 'win32' ? 'AppData\\Local' : '.local/share');
  const dir = path.join(base, 'tick.sh', 'desktop-profile');
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

function createStaticServer(webRoot, onPing) {
  return http.createServer((req, res) => {
    const rawUrl = req.url || '/';
    const cleanPath = rawUrl.split('?')[0];

    if (cleanPath === '/__ping') {
      if (onPing) onPing();
      res.writeHead(204, { 'Cache-Control': 'no-store' });
      res.end();
      return;
    }

    let relPath = cleanPath === '/' ? 'index.html' : cleanPath.replace(/^\/+/, '');
    try {
      relPath = decodeURIComponent(relPath);
    } catch (_e) {
      res.writeHead(400);
      res.end('Bad Request');
      return;
    }

    // Prevent path traversal outside webRoot
    const normalized = path.normalize(relPath).replace(/^(\.\.(\/|\\|$))+/, '');
    let filePath = path.join(webRoot, normalized);

    if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
      filePath = path.join(webRoot, 'index.html');
    }

    const ext = path.extname(filePath).toLowerCase();
    const contentType = MIME_TYPES[ext] || 'application/octet-stream';

    fs.readFile(filePath, (err, data) => {
      if (err) {
        res.writeHead(500, { 'Content-Type': 'text/plain; charset=utf-8' });
        res.end('Internal Server Error');
        return;
      }
      res.writeHead(200, {
        'Content-Type': contentType,
        'X-Content-Type-Options': 'nosniff',
        'Cache-Control': ext === '.html' ? 'no-cache' : 'public, max-age=300',
      });
      res.end(data);
    });
  });
}

function listenWithFallback(server, port) {
  return new Promise((resolve, reject) => {
    const onError = (err) => {
      if (err.code === 'EADDRINUSE' && port !== 0) {
        server.removeListener('error', onError);
        server.listen(0, HOST, () => resolve(server.address().port));
      } else {
        reject(err);
      }
    };
    server.once('error', onError);
    server.listen(port, HOST, () => {
      server.removeListener('error', onError);
      resolve(server.address().port);
    });
  });
}

async function main() {
  const webRoot = resolveWebRoot();
  const headlessTest = process.argv.includes('--headless-test');

  let hasReceivedPing = false;
  let lastPingMs = Date.now();
  const server = createStaticServer(webRoot, () => {
    hasReceivedPing = true;
    lastPingMs = Date.now();
  });

  const port = await listenWithFallback(server, headlessTest ? 0 : PREFERRED_PORT);
  const appUrl = `http://localhost:${port}`;
  console.log(`tick.sh desktop running at ${appUrl}`);

  if (headlessTest) {
    // Emit ready URL for automated verification and stay alive briefly
    return;
  }

  let browserExited = false;

  if (process.platform === 'win32') {
    const browserExe = findWindowsBrowser();
    if (browserExe) {
      const profileDir = getProfileDataDir();
      const child = spawn(
        browserExe,
        [
          `--app=${appUrl}`,
          `--user-data-dir=${profileDir}`,
          '--window-size=1140,780',
          '--no-first-run',
          '--no-default-browser-check',
        ],
        { stdio: 'ignore', detached: false },
      );
      child.on('exit', () => {
        browserExited = true;
        // Wait 2.5s in case another app window instance took over, otherwise exit cleanly
        setTimeout(() => {
          if (!hasReceivedPing || Date.now() - lastPingMs > 5000) {
            server.close(() => process.exit(0));
            process.exit(0);
          }
        }, 2500);
      });
    } else {
      spawn('cmd', ['/c', 'start', '', appUrl], { stdio: 'ignore', detached: true }).unref();
      browserExited = true;
    }
  } else {
    console.log(`Open ${appUrl} in your browser.`);
  }

  // Heartbeat watchdog: once the desktop window has connected, exit cleanly 18s after it closes
  const watchdog = setInterval(() => {
    if (hasReceivedPing && Date.now() - lastPingMs > 18000) {
      clearInterval(watchdog);
      server.close(() => process.exit(0));
      process.exit(0);
    }
    if (browserExited && !hasReceivedPing && Date.now() - lastPingMs > 30000) {
      clearInterval(watchdog);
      server.close(() => process.exit(0));
      process.exit(0);
    }
  }, 5000);
  watchdog.unref();
}

main().catch((err) => {
  console.error('Failed to launch tick.sh:', err);
  process.exit(1);
});
