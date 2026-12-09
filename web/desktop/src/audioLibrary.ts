import { BrowserWindow, dialog } from 'electron';
import { createHash } from 'node:crypto';
import { open, readFile, readdir, realpath, writeFile, rename } from 'node:fs/promises';
import { basename, extname, join } from 'node:path';
import { Readable } from 'node:stream';
import { ensureAppFolders } from './appPaths';

const audioTypes: Record<string, string> = {
  '.flac': 'audio/flac', '.mp3': 'audio/mpeg', '.m4a': 'audio/mp4',
  '.aac': 'audio/aac', '.opus': 'audio/ogg', '.ogg': 'audio/ogg',
  '.wav': 'audio/wav', '.webm': 'audio/webm', '.mp4': 'audio/mp4',
};

const idFor = (path: string) => createHash('sha256').update(path).digest('hex') + extname(path).toLowerCase();
const mimeType = (path: string) => audioTypes[extname(path).toLowerCase()];
const indexPath = () => join(ensureAppFolders(), 'config', 'local-files.json');

async function savedFiles(): Promise<string[]> {
  try {
    const data: unknown = JSON.parse(await readFile(indexPath(), 'utf8'));
    return Array.isArray(data) ? data.filter((p): p is string => typeof p === 'string' && !!mimeType(p)) : [];
  } catch (error) {
    if ((error as NodeJS.ErrnoException).code === 'ENOENT') return [];
    throw error;
  }
}

async function downloads(): Promise<string[]> {
  const dir = join(ensureAppFolders(), 'downloads');
  return (await readdir(dir, { withFileTypes: true }))
    .filter((item) => item.isFile() && mimeType(item.name))
    .map((item) => join(dir, item.name));
}

export async function listAudio(section: 'downloads' | 'files') {
  const paths = await (section === 'downloads' ? downloads() : savedFiles());
  return paths.map((path) => ({
    id: idFor(path),
    title: basename(path, extname(path)),
  })).sort((a, b) => a.title.localeCompare(b.title, undefined, { numeric: true }));
}

let picking = false;
export async function pickAudio(parent: BrowserWindow) {
  if (picking) return;
  picking = true;
  try {
    const selected = await dialog.showOpenDialog(parent, {
      title: 'Add local audio to AllCue',
      properties: ['openFile', 'multiSelections'],
      filters: [{ name: 'Audio', extensions: Object.keys(audioTypes).map((ext) => ext.slice(1)) }],
    });
    if (selected.canceled) return;
    const paths = new Set(await savedFiles());
    for (const file of selected.filePaths) {
      const path = await realpath(file);
      if (mimeType(path)) paths.add(path);
    }
    const index = indexPath();
    await writeFile(index + '.tmp', JSON.stringify([...paths]), 'utf8');
    await rename(index + '.tmp', index);
  } finally {
    picking = false;
  }
}

/** Bounds for a single HTTP byte range. Invalid and unsatisfiable ranges both return null. */
export function audioRange(header: string, size: number): { start: number; end: number } | null {
  const match = /^bytes=(\d*)-(\d*)$/.exec(header);
  if (!match || size < 1 || (!match[1] && !match[2])) return null;
  if (!Number.isSafeInteger(Number(match[1])) || !Number.isSafeInteger(Number(match[2]))) return null;
  const start = match[1] ? Number(match[1]) : Math.max(0, size - Number(match[2]));
  const end = match[1] && match[2] ? Math.min(size - 1, Number(match[2])) : size - 1;
  return Number.isSafeInteger(start) && Number.isSafeInteger(end) && start <= end ? { start, end } : null;
}

/** Only files explicitly added in the picker or saved into AllCue Downloads can be served. */
export async function serveAudio(request: Request, id: string): Promise<Response> {
  if (request.method !== 'GET' && request.method !== 'HEAD') return new Response(null, { status: 405 });
  if (!/^[a-f0-9]{64}\.[a-z0-9]+$/.test(id)) return new Response(null, { status: 404 });
  const paths = await Promise.all([downloads(), savedFiles()]);
  const path = paths.flat().find((file) => idFor(file) === id);
  if (!path) return new Response(null, { status: 404 });
  let file;
  try {
    // Refuse replacements that point outside the originally selected location.
    if (await realpath(path) !== path) return new Response(null, { status: 404 });
    file = await open(path, 'r');
  } catch {
    return new Response(null, { status: 404 });
  }
  try {
    const stat = await file.stat();
    if (!stat.isFile()) {
      await file.close();
      return new Response(null, { status: 404 });
    }
    const headers = new Headers({
      'Content-Type': mimeType(path) ?? 'application/octet-stream',
      'Accept-Ranges': 'bytes',
      'Cache-Control': 'no-store',
    });
    const requested = request.headers.get('range');
    const range = requested ? audioRange(requested, stat.size) : null;
    if (requested && !range) {
      headers.set('Content-Range', `bytes */${stat.size}`);
      await file.close();
      return new Response(null, { status: 416, headers });
    }
    if (range) headers.set('Content-Range', `bytes ${range.start}-${range.end}/${stat.size}`);
    headers.set('Content-Length', String(range ? range.end - range.start + 1 : stat.size));
    const status = range ? 206 : 200;
    if (request.method === 'HEAD' || stat.size === 0) {
      await file.close();
      return new Response(null, { status, headers });
    }
    const stream = file.createReadStream(range ?? {});
    return new Response(Readable.toWeb(stream) as ReadableStream<Uint8Array>, { status, headers });
  } catch (error) {
    await file.close();
    throw error;
  }
}
