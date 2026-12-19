import summaryJson from './data/benchmark_summary.json';
import type { BenchmarkSummary } from './types/benchmark';
import { Navbar } from './components/Navbar';
import { TelemetryHero } from './components/TelemetryHero';
import { BenchmarkCharts } from './components/BenchmarkCharts';
import { DeepSeekHarnessSection } from './components/DeepSeekHarnessSection';
import { LivePlayground } from './components/LivePlayground';
import { AndroidShowcase } from './components/AndroidShowcase';
import { Footer } from './components/Footer';

const summary = summaryJson as unknown as BenchmarkSummary;

export function App() {
  return (
    <div className="min-h-screen bg-[#07090F] text-slate-100">
      <Navbar
        dataStatus={summary.data_status}
        hasTunnel={Boolean(summary.live_tunnel_url)}
      />
      <main>
        <TelemetryHero data={summary} />
        <BenchmarkCharts data={summary} />
        <DeepSeekHarnessSection
          report={summary.deepseek_harness}
          liveTunnelUrl={summary.live_tunnel_url}
        />
        <LivePlayground defaultTunnelUrl={summary.live_tunnel_url} />
        <AndroidShowcase />
      </main>
      <Footer
        generatedAt={summary.generated_at}
        schemaVersion={summary.schema_version}
      />
    </div>
  );
}

export default App;
