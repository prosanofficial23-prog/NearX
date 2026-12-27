import React, { useEffect, useMemo, useState } from 'react';
import { Check, Copy, Download, FileCode, Search } from 'lucide-react';
import { getAndroidProjectFiles, ProjectFileEntry } from '../utils/androidProjectFiles';

const CATEGORIES = [
  'All',
  'Gradle & CI',
  'Manifest & Res',
  'Core & Crypto',
  'Bluetooth & Media',
  'Data & DI',
  'UI & Compose',
  'Tests & Docs',
] as const;

export function SourceExplorer() {
  const files = useMemo(() => getAndroidProjectFiles(), []);
  const [category, setCategory] = useState<(typeof CATEGORIES)[number]>('All');
  const [query, setQuery] = useState('');
  const [selected, setSelected] = useState<ProjectFileEntry | null>(() => files[0] ?? null);
  const [content, setContent] = useState<string>('');
  const [loading, setLoading] = useState(false);
  const [copied, setCopied] = useState(false);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return files.filter((f) => {
      const catOk = category === 'All' || f.category === category;
      const qOk = !q || f.path.toLowerCase().includes(q) || f.name.toLowerCase().includes(q);
      return catOk && qOk;
    });
  }, [files, category, query]);

  useEffect(() => {
    if (!selected) return;
    let cancelled = false;
    setLoading(true);
    selected
      .load()
      .then((text) => {
        if (!cancelled) setContent(text);
      })
      .catch(() => {
        if (!cancelled) setContent('// Unable to read file content');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [selected]);

  function handleCopy() {
    navigator.clipboard?.writeText(content);
    setCopied(true);
    setTimeout(() => setCopied(false), 1600);
  }

  function handleDownloadFile() {
    if (!selected) return;
    const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = selected.name;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-bold font-display tracking-tight">Android Studio Source Explorer</h2>
          <p className="text-xs text-neutral-500 mt-0.5 tabular-nums">
            {files.length} real Kotlin, Gradle, Compose, XML, test &amp; CI files ready for Android Studio
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-1 p-1 rounded-xl bg-neutral-200/70 dark:bg-[#0E1014]">
          {CATEGORIES.map((cat) => (
            <button
              key={cat}
              onClick={() => setCategory(cat)}
              className={`px-2.5 py-1 text-xs font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                category === cat
                  ? 'bg-white dark:bg-[#1E222B] text-neutral-900 dark:text-white shadow-sm'
                  : 'text-neutral-600 dark:text-neutral-400 hover:text-neutral-900 dark:hover:text-white'
              }`}
            >
              {cat}
            </button>
          ))}
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-4 items-stretch min-h-[620px]">
        {/* File Tree */}
        <div className="lg:col-span-4 rounded-2xl border border-neutral-200 dark:border-neutral-800 bg-white dark:bg-[#0B0D11] flex flex-col overflow-hidden">
          <div className="p-3 border-b border-neutral-200 dark:border-neutral-800">
            <div className="relative">
              <Search className="w-3.5 h-3.5 absolute left-3 top-1/2 -translate-y-1/2 text-neutral-400" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Filter files (e.g. Crypto, Rfcomm)"
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-neutral-100 dark:bg-[#14171E] text-xs outline-none"
              />
            </div>
          </div>
          <div className="flex-1 overflow-y-auto nx-scroll max-h-[560px] divide-y divide-neutral-100 dark:divide-neutral-900">
            {filtered.map((f) => {
              const active = selected?.path === f.path;
              return (
                <button
                  key={f.path}
                  onClick={() => setSelected(f)}
                  className={`w-full text-left px-3.5 py-2.5 flex items-start gap-2.5 transition-colors cursor-pointer ${
                    active ? 'nx-accent-soft' : 'hover:bg-neutral-50 dark:hover:bg-[#12151C]'
                  }`}
                >
                  <FileCode className="w-4 h-4 mt-0.5 shrink-0 opacity-75" />
                  <div className="min-w-0">
                    <div className="text-xs font-semibold truncate">{f.name}</div>
                    <div className="text-[11px] opacity-65 font-mono truncate">{f.path}</div>
                  </div>
                </button>
              );
            })}
          </div>
        </div>

        {/* Code Viewer */}
        <div className="lg:col-span-8 rounded-2xl border border-neutral-200 dark:border-neutral-800 bg-white dark:bg-[#0B0D11] flex flex-col overflow-hidden">
          <div className="px-4 py-3 border-b border-neutral-200 dark:border-neutral-800 flex items-center justify-between gap-3">
            <div className="min-w-0">
              <div className="text-xs font-mono font-semibold truncate">{selected?.path ?? 'Select a file'}</div>
              <div className="text-[11px] text-neutral-500 mt-0.5">{selected?.category}</div>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <button
                onClick={handleCopy}
                className="px-3 py-1.5 rounded-lg text-xs font-medium border border-neutral-200 dark:border-neutral-800 hover:bg-neutral-100 dark:hover:bg-neutral-900 flex items-center gap-1.5 cursor-pointer"
              >
                {copied ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                {copied ? 'Copied' : 'Copy'}
              </button>
              <button
                onClick={handleDownloadFile}
                className="px-3 py-1.5 rounded-lg text-xs font-medium nx-accent-bg flex items-center gap-1.5 cursor-pointer"
              >
                <Download className="w-3.5 h-3.5" />
                Save
              </button>
            </div>
          </div>
          <pre className="flex-1 p-4 overflow-auto nx-scroll max-h-[560px] text-[12px] leading-relaxed font-mono text-neutral-800 dark:text-neutral-200 bg-neutral-50 dark:bg-[#07080B]">
            {loading ? 'Loading source file...' : content}
          </pre>
        </div>
      </div>
    </div>
  );
}
