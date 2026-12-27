import JSZip from 'jszip';

export interface ProjectFileEntry {
  path: string;
  name: string;
  folder: string;
  category: 'Gradle & CI' | 'Manifest & Res' | 'Core & Crypto' | 'Bluetooth & Media' | 'Data & DI' | 'UI & Compose' | 'Tests & Docs';
  load: () => Promise<string>;
}

const rawModules = import.meta.glob(
  [
    '/app/**/*',
    '/gradle/**/*',
    '/settings.gradle.kts',
    '/build.gradle.kts',
    '/gradle.properties',
    '/README.md',
    '/.github/workflows/*.yml',
  ],
  { query: '?raw', import: 'default' }
) as Record<string, () => Promise<string>>;

function categorize(path: string): ProjectFileEntry['category'] {
  if (path.includes('/test/') || path.includes('/androidTest/') || path.endsWith('README.md')) return 'Tests & Docs';
  if (path.includes('/ui/') || path.endsWith('MainActivity.kt')) return 'UI & Compose';
  if (path.includes('/data/') || path.includes('/di/') || path.includes('/domain/')) return 'Data & DI';
  if (path.includes('/bluetooth/') || path.includes('/media/') || path.includes('/pairing/') || path.includes('/service/')) {
    return 'Bluetooth & Media';
  }
  if (path.includes('/core/') || path.endsWith('NearXApplication.kt')) return 'Core & Crypto';
  if (path.includes('/res/') || path.endsWith('AndroidManifest.xml')) return 'Manifest & Res';
  return 'Gradle & CI';
}

export function getAndroidProjectFiles(): ProjectFileEntry[] {
  return Object.entries(rawModules)
    .map(([fullPath, loader]) => {
      const cleanPath = fullPath.replace(/^\/+/, '');
      const segments = cleanPath.split('/');
      const name = segments[segments.length - 1];
      const folder = segments.slice(0, -1).join('/') || 'root';
      return {
        path: cleanPath,
        name,
        folder,
        category: categorize(cleanPath),
        load: loader,
      };
    })
    .sort((a, b) => a.path.localeCompare(b.path));
}

export async function downloadAndroidProjectZip(): Promise<number> {
  const files = getAndroidProjectFiles();
  const zip = new JSZip();
  for (const file of files) {
    const content = await file.load();
    zip.file(file.path, content);
  }
  const blob = await zip.generateAsync({ type: 'blob' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'NearX-Android-Project.zip';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
  return files.length;
}
