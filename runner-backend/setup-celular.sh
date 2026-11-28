#!/usr/bin/env bash
# Setup assistido para a VM Debian/AVF do celular; inicia o runner local na porta 8080.
set -euo pipefail
mkdir -p "$HOME/.config/nimatiq-runner"

if command -v pkg >/dev/null 2>&1; then
  pkg update -y && pkg install -y nodejs-lts openjdk-21 aapt2 unzip curl
  ANDROID_SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
  if [ -d "$ANDROID_SDK" ]; then printf '%s' "$ANDROID_SDK" > "$HOME/.config/nimatiq-runner/android-sdk"; fi
  if command -v aapt2 >/dev/null 2>&1; then
    mkdir -p "$HOME/.gradle"
    GRADLE_PROPERTIES="$HOME/.gradle/gradle.properties"
    touch "$GRADLE_PROPERTIES"
    sed -i '/^android.aapt2FromMavenOverride=/d' "$GRADLE_PROPERTIES"
    printf 'android.aapt2FromMavenOverride=%s\n' "$(command -v aapt2)" >> "$GRADLE_PROPERTIES"
  fi
elif command -v apt-get >/dev/null 2>&1; then
  if [ "$(uname -m)" != "aarch64" ] && [ "$(uname -m)" != "arm64" ]; then
    echo "Este instalador de Build Tools é apenas para Linux ARM64." >&2
    exit 2
  fi
  if command -v sudo >/dev/null 2>&1; then
    sudo apt-get update && sudo apt-get install -y nodejs npm openjdk-17-jdk unzip curl ca-certificates
  else
    apt-get update && apt-get install -y nodejs npm openjdk-17-jdk unzip curl ca-certificates
  fi
  ANDROID_SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
  if [ ! -d "$ANDROID_SDK" ] && [ -d "$HOME/Android/Sdk" ]; then ANDROID_SDK="$HOME/Android/Sdk"; fi
  SDKMANAGER="$(command -v sdkmanager || true)"
  if [ -z "$SDKMANAGER" ] && [ -x "$ANDROID_SDK/cmdline-tools/latest/bin/sdkmanager" ]; then SDKMANAGER="$ANDROID_SDK/cmdline-tools/latest/bin/sdkmanager"; fi
  if [ -z "$SDKMANAGER" ] || [ ! -d "$ANDROID_SDK" ]; then
    echo "SDK Android/sdmanager não encontrado. Configure ANDROID_HOME e instale cmdline-tools antes de continuar." >&2
    exit 2
  fi
  export ANDROID_HOME="$ANDROID_SDK" ANDROID_SDK_ROOT="$ANDROID_SDK"
  yes | "$SDKMANAGER" --sdk_root="$ANDROID_SDK" --licenses >/dev/null 2>&1 || true
  "$SDKMANAGER" --sdk_root="$ANDROID_SDK" "platforms;android-36.1" "build-tools;36.0.0"
  BUILD_TOOLS="$ANDROID_SDK/build-tools/36.0.0"
  printf '%s' "$ANDROID_SDK" > "$HOME/.config/nimatiq-runner/android-sdk"
  RELEASE_BASE="https://github.com/Commit451/android-arm-build-tools/releases/download/platform-tools-36.0.0"
  curl -fsSL "$RELEASE_BASE/aapt2" -o "$BUILD_TOOLS/aapt2.nimatiq-tmp"
  printf '%s  %s\n' '7512ff7e381bea6fd310b6f6e347422c8fda21e07c6e3f0162742e95eb9d7f98' "$BUILD_TOOLS/aapt2.nimatiq-tmp" | sha256sum -c -
  chmod 755 "$BUILD_TOOLS/aapt2.nimatiq-tmp" && mv "$BUILD_TOOLS/aapt2.nimatiq-tmp" "$BUILD_TOOLS/aapt2"
  curl -fsSL "$RELEASE_BASE/aidl" -o "$BUILD_TOOLS/aidl.nimatiq-tmp"
  printf '%s  %s\n' '8c97356b8bba8f7aad44cfd408e3ee24c66a1258244b5d08af1c9249f50dd659' "$BUILD_TOOLS/aidl.nimatiq-tmp" | sha256sum -c -
  chmod 755 "$BUILD_TOOLS/aidl.nimatiq-tmp" && mv "$BUILD_TOOLS/aidl.nimatiq-tmp" "$BUILD_TOOLS/aidl"
  curl -fsSL "$RELEASE_BASE/zipalign" -o "$BUILD_TOOLS/zipalign.nimatiq-tmp"
  printf '%s  %s\n' 'e8856fb24b10095eb6e940c577ce96d89ddbfc45aa0f7eeaef1597ef68f11a12' "$BUILD_TOOLS/zipalign.nimatiq-tmp" | sha256sum -c -
  chmod 755 "$BUILD_TOOLS/zipalign.nimatiq-tmp" && mv "$BUILD_TOOLS/zipalign.nimatiq-tmp" "$BUILD_TOOLS/zipalign"
  curl -fsSL "$RELEASE_BASE/split-select" -o "$BUILD_TOOLS/split-select.nimatiq-tmp"
  printf '%s  %s\n' 'fb7f0c3c87dbd4243d7e1277ba64ded2399389244058b6a4c969cc615360766c' "$BUILD_TOOLS/split-select.nimatiq-tmp" | sha256sum -c -
  chmod 755 "$BUILD_TOOLS/split-select.nimatiq-tmp" && mv "$BUILD_TOOLS/split-select.nimatiq-tmp" "$BUILD_TOOLS/split-select"
  mkdir -p "$HOME/.gradle"
  GRADLE_PROPERTIES="$HOME/.gradle/gradle.properties"
  touch "$GRADLE_PROPERTIES"
  sed -i '/^android.aapt2FromMavenOverride=/d' "$GRADLE_PROPERTIES"
  printf 'android.aapt2FromMavenOverride=%s\n' "$BUILD_TOOLS/aapt2" >> "$GRADLE_PROPERTIES"
  echo "Build Tools 36.0.0 ARM64 instalados e AAPT2 configurado para AGP 9.x."
else
  echo "Não encontrei pkg nem apt-get neste Linux." >&2
  exit 2
fi

mkdir -p "$HOME/nimatiq-runner" "$HOME/nimatiq-workspaces" "$HOME/.config/nimatiq-runner"
cd "$HOME/nimatiq-runner"
cat > package.json <<'NIMATIQ_PACKAGE_EOF'
{
  "name": "nimatiq-build-runner",
  "version": "1.0.0",
  "private": true,
  "dependencies": { "express": "^4.21.2" }
}
NIMATIQ_PACKAGE_EOF
cat > server.js <<'NIMATIQ_SERVER_EOF'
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
NIMATIQ_SERVER_EOF
cat > start-runner.sh <<'NIMATIQ_START_EOF'
#!/usr/bin/env bash
set -euo pipefail
if [ -s "$HOME/.config/nimatiq-runner/android-sdk" ]; then
  export ANDROID_HOME="$(cat "$HOME/.config/nimatiq-runner/android-sdk")"
  export ANDROID_SDK_ROOT="$ANDROID_HOME"
fi
export WORKSPACE_ROOT="$HOME/nimatiq-workspaces"
export PORT="${PORT:-8080}"
export NIMATIQ_RUNNER_TOKEN="$(cat "$HOME/.config/nimatiq-runner/token")"
exec node "$HOME/nimatiq-runner/server.js"
NIMATIQ_START_EOF
chmod 700 start-runner.sh
npm install --omit=dev

TOKEN_FILE="$HOME/.config/nimatiq-runner/token"
if [ ! -s "$TOKEN_FILE" ]; then
  read -r -s -p "Cole o mesmo Bearer Token salvo no Nimatiq e pressione Enter: " NIMATIQ_RUNNER_TOKEN </dev/tty
  printf '\n' > /dev/tty
  if [ -z "$NIMATIQ_RUNNER_TOKEN" ]; then echo "Token vazio; setup cancelado." >&2; exit 2; fi
  printf '%s' "$NIMATIQ_RUNNER_TOKEN" > "$TOKEN_FILE"
  chmod 600 "$TOKEN_FILE"
fi
echo "Runner Nimatiq iniciado em http://127.0.0.1:8080. Para reiniciar depois: ~/nimatiq-runner/start-runner.sh"
exec ./start-runner.sh

