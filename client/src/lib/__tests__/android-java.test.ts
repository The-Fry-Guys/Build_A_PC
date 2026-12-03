import { spawnSync } from 'node:child_process';

const { resolveAndroidJava } = require('../../../scripts/android-java');

function fakeJava(installations: Record<string, { home: string; version: number; jre?: boolean }>) {
  return jest.fn((command: string, args: string[]) => {
    const jdk = installations[command];
    if (jdk) return { status: 0, stderr: ` java.home = ${jdk.home}\n java.version = ${jdk.version}.0.1\n` };
    if (args[0] === '-version' && Object.values(installations).some(j => !j.jre && command === `${j.home}/bin/javac`)) {
      return { status: 0, stdout: 'javac' };
    }
    return { status: null, error: new Error('not found') };
  }) as unknown as typeof spawnSync;
}

const options = { platform: 'linux', home: '/home/test', list: () => [] };

test('explicit JAVA_HOME wins, supports spaces, and does not mutate the parent environment', () => {
  const env = { JAVA_HOME: '/custom java', PATH: '/usr/bin' };
  const result = resolveAndroidJava(env, { ...options, run: fakeJava({ '/custom java/bin/java': { home: '/custom java', version: 21 } }) });
  expect(result).toMatchObject({ JAVA_HOME: '/custom java', PATH: '/custom java/bin:/usr/bin' });
  expect(env.PATH).toBe('/usr/bin');
});

test('resolves a JDK on PATH to its actual Java home', () => {
  const result = resolveAndroidJava({ PATH: '/usr/bin' }, { ...options, run: fakeJava({ java: { home: '/jdk', version: 25 } }) });
  expect(result.JAVA_HOME).toBe('/jdk');
});

test('finds Android Studio Java when Java is missing from PATH', () => {
  const result = resolveAndroidJava({}, { ...options, run: fakeJava({ '/opt/android-studio/jbr/bin/java': { home: '/opt/android-studio/jbr', version: 21 } }) });
  expect(result.JAVA_HOME).toBe('/opt/android-studio/jbr');
});

test('finds a system JDK after rejecting an old PATH Java', () => {
  const result = resolveAndroidJava({}, {
    ...options, list: () => ['java-21-openjdk'],
    run: fakeJava({ java: { home: '/old', version: 11 }, '/usr/lib/jvm/java-21-openjdk/bin/java': { home: '/jdk21', version: 21 } }),
  });
  expect(result.JAVA_HOME).toBe('/jdk21');
});

test.each([11, 27])('rejects explicitly configured Java %s without silently switching JDKs', version => {
  expect(() => resolveAndroidJava({ JAVA_HOME: '/wrong' }, {
    ...options, run: fakeJava({ '/wrong/bin/java': { home: '/wrong', version } }),
  })).toThrow('JAVA_HOME does not point');
});

test('rejects a JRE without a compiler and provides local setup instructions', () => {
  expect(() => resolveAndroidJava({}, {
    ...options, run: fakeJava({ java: { home: '/jre', version: 21, jre: true } }),
  })).toThrow('client/.env.local');
});

test('missing Java produces installation guidance', () => {
  expect(() => resolveAndroidJava({}, { ...options, run: fakeJava({}) })).toThrow('Install JDK 21');
});
