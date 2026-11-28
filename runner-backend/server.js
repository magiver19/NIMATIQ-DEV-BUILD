const express = require('express');
const { spawn, execSync, execFileSync } = require('child_process');
const path = require('path');
const fs = require('fs');
const os = require('os');

const app = express();
app.use(express.json({ limit: '20mb' }));

function resolveWorkspaceRoot() {
  if (process.env.WORKSPACE_ROOT) {
    const custom = path.resolve(process.env.WORKSPACE_ROOT);
    fs.mkdirSync(custom, { recursive: true });
    return custom;
  }
  const preferred = '/workspaces';
  try {
    if (fs.existsSync(preferred)) {
      fs.accessSync(preferred, fs.constants.W_OK);
      return preferred;
    }
  } catch {}
  const homeWs = path.join(os.homedir(), 'nimatiq-workspaces');
  fs.mkdirSync(homeWs, { recursive: true });
  return homeWs;
}

function resolveShell() {
  const candidates = [
    '/bin/bash',
    process.env.PREFIX ? path.join(process.env.PREFIX, 'bin', 'bash') : '',
    process.env.SHELL || '',
    '/bin/sh',
    'sh'
  ].filter(Boolean);
  for (const c of candidates) {
    if (c === 'sh' || fs.existsSync(c)) return c;
  }
  return 'sh';
}

function detectAndroidHome() {
  const candidates = [
    process.env.ANDROID_HOME,
    process.env.ANDROID_SDK_ROOT,
    path.join(os.homedir(), 'Android', 'Sdk'),
    '/opt/android-sdk',
    '/usr/local/lib/android/sdk'
  ].filter(Boolean);
  return candidates.find((p) => fs.existsSync(p)) || '';
}

const WORKSPACE_ROOT = resolveWorkspaceRoot();
const RUNNER_TOKEN = process.env.NIMATIQ_RUNNER_TOKEN || '';
const SHELL_BIN = resolveShell();

function authMiddleware(req, res, next) {
  if (!RUNNER_TOKEN) {
    return res.status(503).json({ error: 'Set NIMATIQ_RUNNER_TOKEN before exposing the runner' });
  }
  const hdr = req.headers.authorization || '';
  if (hdr !== `Bearer ${RUNNER_TOKEN}`) {
    return res.status(401).json({ error: 'Unauthorized runner token' });
  }
  next();
}

function safeCwd(requested) {
  const root = path.resolve(WORKSPACE_ROOT);
  if (!requested) return root;
  const resolved = path.resolve(root, requested.replace(/^\/+/, ''));
  if (resolved !== root && !resolved.startsWith(root + path.sep)) return root;
  fs.mkdirSync(resolved, { recursive: true });
  return resolved;
}

function probeTool(cmd) {
  try {
    return execSync(`command -v ${cmd}`, { stdio: ['ignore', 'pipe', 'ignore'] }).toString().trim();
  } catch { return ''; }
}

app.get('/api/v1/env', authMiddleware, (req, res) => {
  const readVer = (cmd) => {
    try { return execSync(cmd, { stdio: ['ignore', 'pipe', 'pipe'], shell: SHELL_BIN }).toString().split('\n')[0].trim(); }
    catch { return ''; }
  };
  const tools = {};
  ['sh','bash','git','java','javac','gradle','adb','sdkmanager','apksigner','aapt2','keytool','cmake','ninja','python3','node','npm','curl','zip','unzip','tar'].forEach((t) => {
    const p = probeTool(t);
    if (p) tools[t] = p;
  });
  res.json({
    hostname: `${os.hostname()} (${os.arch()})`,
    arch: os.arch(),
    workspaceRoot: WORKSPACE_ROOT,
    jdkVersion: readVer('java -version 2>&1'),
    gradleVersion: readVer('gradle --version | grep Gradle'),
    androidSdk: detectAndroidHome(),
    ndkVersion: process.env.ANDROID_NDK_HOME || '',
    buildTools: '36.0.0',
    cmakeVersion: readVer('cmake --version'),
    ninjaVersion: readVer('ninja --version'),
    freeSpaceBytes: 0,
    tools
  });
});

function safeWorkspaceId(value) {
  return typeof value === 'string' && /^[A-Za-z0-9_-]{1,100}$/.test(value) ? value : '';
}

app.put('/api/v1/workspaces/:workspaceId', authMiddleware, express.raw({ type: 'application/zip', limit: '250mb' }), (req, res) => {
  const id = safeWorkspaceId(req.params.workspaceId);
  if (!id) return res.status(400).json({ error: 'Invalid workspace id' });
  if (!Buffer.isBuffer(req.body) || req.body.length === 0) return res.status(400).json({ error: 'Expected application/zip body' });
  const zipPath = path.join(WORKSPACE_ROOT, `.upload-${id}-${Date.now()}.zip`);
  const tempDir = path.join(WORKSPACE_ROOT, `.extract-${id}-${Date.now()}`);
  const finalDir = path.join(WORKSPACE_ROOT, id);
  try {
    fs.writeFileSync(zipPath, req.body, { mode: 0o600 });
    const entries = execFileSync('unzip', ['-Z1', zipPath], { encoding: 'utf8', maxBuffer: 20 * 1024 * 1024 }).split(/\r?\n/).filter(Boolean);
    if (!entries.length || entries.length > 100000 || entries.some((name) => name.startsWith('/') || name.includes('\\') || path.resolve(tempDir, name) !== tempDir && !path.resolve(tempDir, name).startsWith(tempDir + path.sep))) {
      throw new Error('Unsafe ZIP entry path');
    }
    fs.mkdirSync(tempDir, { recursive: true, mode: 0o700 });
    execFileSync('unzip', ['-q', zipPath, '-d', tempDir], { maxBuffer: 20 * 1024 * 1024 });
    const previousDebugKey = path.join(finalDir, 'debug.keystore');
    const stagedDebugKey = path.join(tempDir, 'debug.keystore');
    if (!fs.existsSync(stagedDebugKey) && fs.existsSync(previousDebugKey) && fs.lstatSync(previousDebugKey).isFile()) {
      fs.copyFileSync(previousDebugKey, stagedDebugKey);
      fs.chmodSync(stagedDebugKey, 0o600);
    }
    fs.rmSync(finalDir, { recursive: true, force: true });
    fs.renameSync(tempDir, finalDir);
    res.json({ ok: true, workspaceId: id, path: finalDir, entries: entries.length });
  } catch (error) {
    fs.rmSync(tempDir, { recursive: true, force: true });
    res.status(400).json({ error: `Workspace upload failed: ${error.message}` });
  } finally {
    fs.rmSync(zipPath, { force: true });
  }
});

app.get('/api/v1/workspaces/:workspaceId/artifact', authMiddleware, (req, res) => {
  const id = safeWorkspaceId(req.params.workspaceId);
  if (!id) return res.status(400).json({ error: 'Invalid workspace id' });
  const root = path.join(WORKSPACE_ROOT, id);
  const wantedExt = req.query.kind === 'aab' ? '.aab' : '.apk';
  const matches = [];
  const walk = (dir) => {
    if (!fs.existsSync(dir)) return;
    for (const item of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, item.name);
      if (item.isDirectory()) walk(full);
      else if (item.isFile() && path.extname(item.name).toLowerCase() === wantedExt && full.includes(`${path.sep}build${path.sep}outputs${path.sep}`)) matches.push(full);
    }
  };
  walk(root);
  matches.sort((a, b) => fs.statSync(b).mtimeMs - fs.statSync(a).mtimeMs);
  if (!matches.length) return res.status(404).json({ error: `No ${wantedExt} artifact found` });
  const artifact = matches[0];
  res.setHeader('X-Nimatiq-Artifact-Name', encodeURIComponent(path.basename(artifact)));
  res.setHeader('Content-Type', 'application/octet-stream');
  res.sendFile(artifact);
});

app.post('/api/v1/exec', authMiddleware, (req, res) => {
  const { command, cwd, env = {}, timeoutSeconds = 600 } = req.body || {};
  if (!command || typeof command !== 'string') {
    return res.status(400).json({ error: 'Missing command' });
  }
  const safeEnv = env && typeof env === 'object' && !Array.isArray(env) ? { ...env } : {};
  const workDir = safeCwd(cwd);
  res.setHeader('Content-Type', 'application/x-ndjson');
  res.setHeader('Transfer-Encoding', 'chunked');

  const detectedSdk = detectAndroidHome();
  const baseEnv = { ...process.env };
  if (detectedSdk && !baseEnv.ANDROID_HOME) baseEnv.ANDROID_HOME = detectedSdk;
  if (detectedSdk && !baseEnv.ANDROID_SDK_ROOT) baseEnv.ANDROID_SDK_ROOT = detectedSdk;

  let temporaryKeystore = '';
  const keystoreBase64 = safeEnv.NIMATIQ_KEYSTORE_BASE64;
  delete safeEnv.NIMATIQ_KEYSTORE_BASE64;
  if (typeof keystoreBase64 === 'string' && keystoreBase64.length > 0) {
    if (keystoreBase64.length > 10 * 1024 * 1024 || !/^[A-Za-z0-9+/=]+$/.test(keystoreBase64)) {
      return res.status(400).json({ error: 'Invalid or oversized keystore payload' });
    }
    temporaryKeystore = path.join(workDir, `.nimatiq-release-${process.pid}-${Date.now()}.jks`);
    try {
      fs.writeFileSync(temporaryKeystore, Buffer.from(keystoreBase64, 'base64'), { mode: 0o600, flag: 'wx' });
      safeEnv.KEYSTORE_PATH = temporaryKeystore;
    } catch (error) {
      return res.status(500).json({ error: `Could not stage release keystore: ${error.message}` });
    }
  }

  const child = spawn(SHELL_BIN, ['-c', command], {
    cwd: workDir,
    env: { ...baseEnv, ...safeEnv }
  });

  const timer = setTimeout(() => {
    child.kill('SIGKILL');
    res.write(JSON.stringify({ type: 'stderr', data: 'Process killed by timeout' }) + '\n');
  }, Math.min(timeoutSeconds, 3600) * 1000);

  const sendLines = (type, buf) => {
    buf.toString('utf8').split(/\r?\n/).forEach((line) => {
      if (line.length > 0) res.write(JSON.stringify({ type, data: line }) + '\n');
    });
  };

  child.stdout.on('data', (d) => sendLines('stdout', d));
  child.stderr.on('data', (d) => sendLines('stderr', d));
  child.on('close', (code) => {
    clearTimeout(timer);
    if (temporaryKeystore) fs.rmSync(temporaryKeystore, { force: true });
    res.write(JSON.stringify({ type: 'exit', code: code ?? 1 }) + '\n');
    res.end();
  });
});

const port = process.env.PORT || 8080;
app.listen(port, () => console.log(`Nimatiq Runner listening on ${port}`));
