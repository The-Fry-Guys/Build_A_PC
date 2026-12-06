const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const setupHelp = 'Install JDK 21 (recommended) or Android Studio, then retry. '
  + 'For a custom installation, set JAVA_HOME to its JDK directory in client/.env.local. '
  + 'Do not include /bin. This build supports Java 17–26 with Gradle 9.4.1.';

/** Selects Java for child processes only; never changes the user's shell or files. */
function resolveAndroidJava(env, { run = spawnSync, platform = process.platform, home = os.homedir(), list = fs.readdirSync } = {}) {
  const paths = platform === 'win32' ? path.win32 : path;
  const executable = platform === 'win32' ? 'java.exe' : 'java';
  const compiler = platform === 'win32' ? 'javac.exe' : 'javac';
  function probe(command) {
    const result = run(command, ['-XshowSettings:properties', '-version'], {
      env, encoding: 'utf8', timeout: 10000, windowsHide: true,
    });
    if (result.error || result.status !== 0) return null;
    const output = `${result.stdout || ''}\n${result.stderr || ''}`;
    const javaHome = output.match(/^\s*java.home\s*=\s*(.+)$/m)?.[1].trim();
    const version = Number(output.match(/^\s*java.version\s*=\s*(\d+)/m)?.[1]);
    if (!javaHome || version < 17 || version > 26 || !Number.isInteger(version)) return null;
    const javac = run(paths.join(javaHome, 'bin', compiler), ['-version'], {
      env, encoding: 'utf8', timeout: 10000, windowsHide: true,
    });
    return !javac.error && javac.status === 0 ? { home: javaHome, version } : null;
  }

  let selected;
  if (env.JAVA_HOME?.trim()) {
    selected = probe(paths.join(env.JAVA_HOME.trim(), 'bin', executable));
    if (!selected) throw new Error(`JAVA_HOME does not point to a usable supported JDK. ${setupHelp}`);
  } else {
    const candidates = [executable];
    const studios = platform === 'win32'
      ? [paths.join(env.ProgramFiles || 'C:\\Program Files', 'Android', 'Android Studio', 'jbr')]
      : platform === 'darwin'
        ? ['/Applications/Android Studio.app/Contents/jbr/Contents/Home', paths.join(home, 'Applications/Android Studio.app/Contents/jbr/Contents/Home')]
        : ['/opt/android-studio/jbr', '/usr/local/android-studio/jbr', paths.join(home, 'android-studio/jbr')];
    candidates.push(...studios.map(root => paths.join(root, 'bin', executable)));
    const roots = platform === 'win32'
      ? [paths.join(env.ProgramFiles || 'C:\\Program Files', 'Java'), paths.join(env.ProgramFiles || 'C:\\Program Files', 'Eclipse Adoptium')]
      : platform === 'darwin' ? ['/Library/Java/JavaVirtualMachines'] : ['/usr/lib/jvm'];
    for (const root of roots) {
      let entries;
      try { entries = list(root).sort(); } catch { continue; }
      for (const entry of entries) {
        const jdk = platform === 'darwin' ? paths.join(root, entry, 'Contents/Home') : paths.join(root, entry);
        candidates.push(paths.join(jdk, 'bin', executable));
      }
    }
    for (const candidate of new Set(candidates)) {
      selected = probe(candidate);
      if (selected) break;
    }
    if (!selected) throw new Error(`No supported Java Development Kit found. ${setupHelp}`);
  }
  const pathKey = Object.keys(env).find(key => key.toUpperCase() === 'PATH') || 'PATH';
  return {
    ...env,
    JAVA_HOME: selected.home,
    [pathKey]: `${paths.join(selected.home, 'bin')}${platform === 'win32' ? ';' : ':'}${env[pathKey] || ''}`,
  };
}

module.exports = { resolveAndroidJava };
