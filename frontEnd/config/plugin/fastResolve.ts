import fs from 'fs';
import path from 'path';

interface FastResolveOptions {
  skip?: string[];
  preferPaths?: Record<string, string>;
}

const SKIP_EXT = /\.(css|less|scss|sass|svg|png|jpg|jpeg|gif|webp|woff2?|ttf|eot|wasm)(\?.*)?$/;
const EXTENSIONS = ['', '.js', '.mjs', '.cjs', '.json'];
const pkgJsonCache = new Map<string, any>();
const pkgDirCache = new Map<string, string | null>();

function readPkg(file: string) {
  let pkg = pkgJsonCache.get(file);
  if (!pkg) {
    pkg = JSON.parse(fs.readFileSync(file, 'utf8'));
    pkgJsonCache.set(file, pkg);
  }
  return pkg;
}

function findPkgDir(startDir: string, pkg: string): string | null {
  const key = `${startDir}|${pkg}`;
  if (pkgDirCache.has(key)) {
    return pkgDirCache.get(key) || null;
  }
  let dir = startDir;
  for (let i = 0; i < 15; i++) {
    const candidate = path.join(dir, 'node_modules', pkg);
    if (fs.existsSync(path.join(candidate, 'package.json'))) {
      pkgDirCache.set(key, candidate);
      return candidate;
    }
    const parent = path.dirname(dir);
    if (parent === dir) break;
    dir = parent;
  }
  pkgDirCache.set(key, null);
  return null;
}

function resolveFile(base: string): string | null {
  for (const ext of EXTENSIONS) {
    const file = base + ext;
    try {
      if (fs.statSync(file).isFile()) return file;
    } catch {}
  }
  for (const idx of ['index.js', 'index.mjs', 'index.cjs', 'index.json']) {
    const file = path.join(base, idx);
    try {
      if (fs.statSync(file).isFile()) return file;
    } catch {}
  }
  return null;
}

function pickCondition(target: any): string | null {
  if (typeof target === 'string') return target;
  if (Array.isArray(target)) {
    for (const item of target) {
      const result = pickCondition(item);
      if (result) return result;
    }
    return null;
  }
  if (target && typeof target === 'object') {
    for (const cond of ['browser', 'module', 'import', 'development', 'default', 'require']) {
      if (cond in target) {
        const result = pickCondition(target[cond]);
        if (result) return result;
      }
    }
    for (const key of Object.keys(target)) {
      if (key === 'types' || key === 'node' || key === 'module-sync') continue;
      const result = pickCondition(target[key]);
      if (result) return result;
    }
  }
  return null;
}

function resolveExports(pkg: any, subpath: string): string | null {
  const exportsField = pkg.exports;
  if (!exportsField) return null;
  const key = subpath ? './' + subpath : '.';
  const map =
    typeof exportsField === 'string' || Array.isArray(exportsField)
      ? { '.': exportsField }
      : exportsField;
  if (key in map) {
    return pickCondition(map[key]);
  }
  let matchedKey = '';
  let matchedTarget: string | null = null;
  for (const k of Object.keys(map)) {
    if (!k.includes('*')) continue;
    const [prefix, suffix] = k.split('*');
    if (!key.startsWith(prefix) || !key.endsWith(suffix)) continue;
    if (k.length <= matchedKey.length) continue;
    const target = pickCondition(map[k]);
    if (!target) continue;
    const matched = key.slice(prefix.length, key.length - suffix.length);
    matchedKey = k;
    matchedTarget = target.replace(/\*/g, matched);
  }
  return matchedTarget;
}

function resolvePackage(id: string, importer: string): string | null {
  const parts = id.split('/');
  const pkg = id.startsWith('@') ? parts.slice(0, 2).join('/') : parts[0];
  const subpath = id.slice(pkg.length + (id.length > pkg.length ? 1 : 0));
  const startDir = importer ? path.dirname(importer) : process.cwd();
  const pkgDir = findPkgDir(startDir, pkg);
  if (!pkgDir) return null;
  let pkgJson;
  try {
    pkgJson = readPkg(path.join(pkgDir, 'package.json'));
  } catch {
    return null;
  }
  let target: string | null = null;
  if (pkgJson.exports) {
    target = resolveExports(pkgJson, subpath);
  }
  if (!target) {
    if (subpath) {
      target = './' + subpath;
    } else if (typeof pkgJson.browser === 'string') {
      target = pkgJson.browser;
    } else {
      target = pkgJson.module || pkgJson.main || './index.js';
    }
  }
  if (!target) return null;
  return resolveFile(path.resolve(pkgDir, target));
}

export default function fastNodeResolvePlugin(options: FastResolveOptions = {}) {
  const { skip = [], preferPaths = {} } = options;
  return {
    name: 'fast-node-resolve',
    setup(build: any) {
      build.onResolve({ filter: /^[\w@][^:]/ }, (args: any) => {
        const id: string = args.path;
        const importer: string = args.importer || '';
        // 扫描阶段由 Vite 自身把裸包记作外部依赖，只接管依赖包内部的裸导入解析
        if (!/[\\/]node_modules[\\/]/.test(importer)) {
          return null;
        }
        if (
          SKIP_EXT.test(id) ||
          id.startsWith('node:') ||
          id.includes('?') ||
          id.includes('\0') ||
          id.startsWith('@/') ||
          id.startsWith('assets/')
        ) {
          return null;
        }
        if (skip.some((dep) => id === dep || id.startsWith(dep + '/'))) {
          return null;
        }
        if (preferPaths[id]) {
          return { path: preferPaths[id] };
        }
        try {
          const file = resolvePackage(id, args.importer);
          if (file) return { path: file };
        } catch {}
        return null;
      });
    },
  };
}
