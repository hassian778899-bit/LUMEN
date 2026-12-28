import 'dotenv/config';
import express from 'express';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { GoogleGenAI } from '@google/genai';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT || 3000);
const ANDROID_ROOT = path.resolve(__dirname, 'android');

const ai = new GoogleGenAI({
  apiKey: process.env.GEMINI_API_KEY,
  httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
});

interface AndroidFileEntry {
  path: string;
  name: string;
  language: string;
  category: string;
  sizeBytes: number;
  content: string;
}

function detectLanguage(filePath: string): string {
  if (filePath.endsWith('.kt')) return 'kotlin';
  if (filePath.endsWith('.kts')) return 'kotlin';
  if (filePath.endsWith('.xml')) return 'xml';
  if (filePath.endsWith('.md')) return 'markdown';
  if (filePath.endsWith('.properties')) return 'properties';
  if (filePath.endsWith('.pro')) return 'text';
  return 'text';
}

function categorizeAndroidFile(relPath: string): string {
  if (relPath.includes('/res/')) return 'Resources & Icons';
  if (relPath.includes('/app/app/')) return 'App Entry & DI';
  if (relPath.includes('/core/')) return 'Core & Safety Policy';
  if (relPath.includes('/camera/')) return 'Camera Lab';
  if (relPath.includes('/display/')) return 'Display Lab';
  if (relPath.includes('/experiments/')) return 'Experiments & Diagnostics';
  if (relPath.includes('/hardware/')) return 'Hardware Services';
  if (relPath.includes('/connectivity/')) return 'Connectivity (Wi-Fi / USB / BT)';
  if (relPath.includes('/data/')) return 'Room Persistence';
  if (relPath.includes('/navigation/')) return 'Navigation';
  if (relPath.includes('/ui/')) return 'UI Shell, Logo & Theme';
  if (relPath.includes('/src/test/')) return 'Unit Tests';
  if (relPath.endsWith('AndroidManifest.xml') || relPath.endsWith('.gradle.kts') || relPath.endsWith('.properties') || relPath.endsWith('.pro')) {
    return 'Build & Manifest';
  }
  return 'Project & Docs';
}

function walkAndroidDir(dir: string, root: string, results: AndroidFileEntry[]): void {
  if (!fs.existsSync(dir)) return;
  const entries = fs.readdirSync(dir, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name));
  for (const entry of entries) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walkAndroidDir(fullPath, root, results);
    } else if (entry.isFile()) {
      const relPath = path.relative(root, fullPath).replace(/\\/g, '/');
      const content = fs.readFileSync(fullPath, 'utf-8');
      results.push({
        path: relPath,
        name: entry.name,
        language: detectLanguage(relPath),
        category: categorizeAndroidFile(relPath),
        sizeBytes: Buffer.byteLength(content, 'utf-8'),
        content,
      });
    }
  }
}

function isNonEmptyString(value: unknown, maxLen: number): value is string {
  return typeof value === 'string' && value.trim().length > 0 && value.length <= maxLen;
}

const RESEARCH_SYSTEM_INSTRUCTION = `You are a senior hardware optical physicist, Android Camera2/Display systems engineer, and research analyst for LUMEN.

STRICT SCIENTIFIC & HONESTY CONSTRAINTS:
1. Never claim that software alone can turn a smartphone rear LED flashlight into a focused video/image projector. An LED flashlight has no Spatial Light Modulator (SLM / DMD / LCoS / LCD aperture in front of the emitter) and no imaging projection lens. It emits spatially incoherent diffuse light only.
2. Never fabricate empirical lux readings, lumen measurements, FPS benchmarks, latency figures, or hardware test outcomes. Always label theoretical estimates explicitly as "Theoretical Estimate" and distinguish them from "Measured Data" provided by the user.
3. Evaluate zero-additional-hardware approaches honestly using real optical physics:
   - Inverse-square illuminance law: E = I / d^2
   - Étendue conservation and angular divergence of smartphone IPS/OLED displays (Lambertian emitters produce a blurred wash without imaging optics/pinhole aperture, and pinhole severely cuts photon throughput).
   - Vivo Y85 constraints: Android 8.1 (API 27), no API 33 torch strength control, Micro-USB 2.0 (no DisplayPort Alt Mode), IPS LCD (~400–500 nits typical class, no pixel-level emissive contrast like OLED).
4. Respond in clean, well-structured Markdown with concise engineering sections:
   - Physical Feasibility Assessment
   - Analysis of Provided Data (citing only measurements explicitly supplied)
   - Key Hardware Constraints
   - Realistic Zero-Hardware vs Minimal-Optics Experiments
   - Recommended Next Physical Test Protocol
Keep tone calm, empirical, direct, and concise.`;

async function startServer() {
  const app = express();
  app.use(express.json({ limit: '1mb' }));

  app.get('/api/health', (_req, res) => {
    res.json({
      status: 'ok',
      geminiConfigured: Boolean(process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY !== 'MY_GEMINI_API_KEY'),
      androidProjectReady: fs.existsSync(ANDROID_ROOT),
    });
  });

  app.get('/api/android-files', (_req, res) => {
    try {
      const files: AndroidFileEntry[] = [];
      walkAndroidDir(ANDROID_ROOT, ANDROID_ROOT, files);
      res.json({
        projectName: 'LUMEN',
        minSdk: 27,
        targetSdk: 35,
        fileCount: files.length,
        files,
      });
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Failed to read Android project directory.';
      res.status(500).json({ error: message });
    }
  });

  app.post('/api/research/analyze', async (req, res) => {
    if (!process.env.GEMINI_API_KEY || process.env.GEMINI_API_KEY === 'MY_GEMINI_API_KEY') {
      res.status(503).json({
        error: 'GEMINI_API_KEY is not configured in the server environment. Configure it in Settings > Secrets to run live AI Research Laboratory analysis.',
      });
      return;
    }

    const body = req.body ?? {};
    const prompt = body.prompt;
    const deviceName = isNonEmptyString(body.deviceName, 120) ? body.deviceName.trim() : 'Vivo Y85';
    const mode = isNonEmptyString(body.mode, 60) ? body.mode.trim() : 'feasibility';
    const experiments = Array.isArray(body.experiments) ? body.experiments.slice(0, 25) : [];

    if (!isNonEmptyString(prompt, 4000)) {
      res.status(400).json({ error: 'Please provide a research question or analysis prompt (max 4000 characters).' });
      return;
    }

    const serializedExperiments = JSON.stringify(
      experiments.map((exp: Record<string, unknown>) => ({
        title: typeof exp?.title === 'string' ? exp.title.slice(0, 120) : 'Untitled',
        module: typeof exp?.module === 'string' ? exp.module.slice(0, 40) : 'unknown',
        deviceModel: typeof exp?.deviceModel === 'string' ? exp.deviceModel.slice(0, 80) : deviceName,
        dataSource: typeof exp?.dataSource === 'string' ? exp.dataSource.slice(0, 40) : 'unknown',
        summary: typeof exp?.summary === 'string' ? exp.summary.slice(0, 300) : '',
        metrics: typeof exp?.metrics === 'object' && exp?.metrics !== null ? exp.metrics : {},
      })),
      null,
      2
    );

    const userInput = [
      `Target Device: ${deviceName}`,
      `Analysis Mode: ${mode}`,
      `Experiment History Provided (do not invent additional measurements beyond this):`,
      serializedExperiments,
      '',
      `Research Request: ${prompt.trim()}`,
    ].join('\n');

    try {
      const interaction = await ai.interactions.create({
        model: 'gemini-helium',
        input: userInput,
        system_instruction: RESEARCH_SYSTEM_INSTRUCTION,
        generation_config: {
          thinking_level: 'medium',
        },
        store: false,
      });

      const report = interaction.output_text?.trim();
      if (!report) {
        res.status(502).json({ error: 'The model returned an empty analysis report. Please retry.' });
        return;
      }

      res.json({
        model: 'gemini-helium',
        generatedAt: new Date().toISOString(),
        deviceName,
        mode,
        report,
      });
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Upstream AI analysis error.';
      const status = message.includes('403') || message.includes('PERMISSION_DENIED') || message.includes('API_KEY_INVALID')
        ? 403
        : message.includes('429') || message.includes('RESOURCE_EXHAUSTED')
          ? 429
          : 502;
      res.status(status).json({ error: message });
    }
  });

  if (process.env.NODE_ENV !== 'production') {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.use((req, res) => {
      if (req.path.startsWith('/api/')) {
        res.status(404).json({ error: 'API route not found' });
        return;
      }
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Projector Lab server listening on http://localhost:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start Projector Lab server:', err);
  process.exit(1);
});
