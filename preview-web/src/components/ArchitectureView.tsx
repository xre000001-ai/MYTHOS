import { Check, Copy, GitBranch, ShieldCheck } from 'lucide-react';
import { useState } from 'react';

const MATRIX = [
  ['Architecture', 'KMP / Compose Multiplatform', 'React Native / Expo TVOS', 'Native Android Kotlin 2.1 + Compose + Media3 (10 modules)'],
  ['License', 'GPL v3.0', 'Vega NCSA 1.0 (incompatible)', 'Clean-room MIT License (zero copied code)'],
  ['Design System', 'Dynamic tint + Glass UI', 'Dark cards + bottom sheets', 'Zero-box #060608 OLED + RenderEffect glass dock'],
  ['Smart Streams', 'RAM / HW codec / HDR ranker', 'Provider aggregator', 'SmartStreamRanker + ScoreFactor explanations'],
  ['Audio DSP', 'Volume boost + Night Mode', 'Cast remuxer track switch', 'LoudnessEnhancer (200%) + DynamicsProcessing (+15 dB)'],
  ['Live TV', 'M3U / Xtream / Stalker / EPG', 'Network playback', 'M3uParser + XtreamClient + streaming XmltvParser'],
  ['Plugin Safety', 'Addon catalogs', 'Sandboxed user JS runtime', 'HTTPS JSON-only declarative manifest (no code eval)'],
  ['APK CI/CD', 'Flavor builds', 'Action draft builds', 'ci.yml + signed release.yml + SHA256SUMS'],
];

const LAUNCH_CMD = `cd MYTHOS
git remote add origin https://github.com/<your-username>/MYTHOS.git
git push -u origin main
git tag v1.0.0 && git push origin v1.0.0`;

export function ArchitectureView() {
  const [copied, setCopied] = useState(false);

  const copyCmd = () => {
    navigator.clipboard?.writeText(LAUNCH_CMD);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div className="min-h-screen max-w-5xl px-6 pb-32 pt-24 sm:px-12 lg:px-16">
      <div className="flex items-center gap-2 text-[11px] font-bold tracking-[0.22em] uppercase" style={{ color: 'var(--mythos-accent)' }}>
        <ShieldCheck className="h-4 w-4" />
        Clean-Room Synthesis Blueprint
      </div>
      <h1 className="mt-2 text-3xl font-black tracking-[-0.03em] text-white sm:text-4xl">
        Architecture & GitHub Launch
      </h1>
      <p className="mt-2 max-w-2xl text-sm text-zinc-400">
        MYTHOS synthesizes architectural patterns from <strong className="text-zinc-200">NuvioMobile-Enhanced</strong> and{' '}
        <strong className="text-zinc-200">vega-org/vega-app</strong> into a 100% original, MIT-licensed 10-module Android repository.
      </p>

      {/* Borderless comparison table */}
      <div className="mt-10 overflow-x-auto">
        <table className="w-full min-w-[680px] text-left text-xs">
          <thead>
            <tr className="border-b border-white/10 text-[10px] font-bold tracking-[0.18em] text-zinc-500 uppercase">
              <th className="py-3 pr-4">Layer</th>
              <th className="py-3 pr-4">Nuvio Enhanced</th>
              <th className="py-3 pr-4">Vega App</th>
              <th className="py-3" style={{ color: 'var(--mythos-accent)' }}>MYTHOS</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-white/[0.05]">
            {MATRIX.map(([layer, nuvio, vega, mythos]) => (
              <tr key={layer} className="align-top">
                <td className="py-3.5 pr-4 font-semibold text-white">{layer}</td>
                <td className="py-3.5 pr-4 text-zinc-400">{nuvio}</td>
                <td className="py-3.5 pr-4 text-zinc-400">{vega}</td>
                <td className="py-3.5 font-medium text-zinc-100">{mythos}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* GitHub Launch Snippet */}
      <div className="mt-12">
        <div className="mb-3 flex items-center justify-between">
          <span className="flex items-center gap-2 text-sm font-bold text-white">
            <GitBranch className="h-4 w-4" style={{ color: 'var(--mythos-accent)' }} />
            Push & Trigger Automated APK Release
          </span>
          <button
            onClick={copyCmd}
            className="mythos-glass flex items-center gap-1.5 rounded-full px-3.5 py-1 text-[11px] font-semibold text-white"
          >
            {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
            {copied ? 'Copied' : 'Copy'}
          </button>
        </div>
        <pre className="overflow-x-auto rounded-2xl bg-white/[0.04] p-5 font-mono text-xs leading-relaxed text-zinc-200">
          {LAUNCH_CMD}
        </pre>
      </div>
    </div>
  );
}
