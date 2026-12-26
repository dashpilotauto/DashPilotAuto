#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_VER_NAME="1.0.3"
export TARGET_VER_CODE="103"
export TARGET_TAG="v1.0.3"
export TARGET_NOTES="DashPilotAuto v1.0.3 (Build 103): Incrusta el simulador HTML/Tailwind exacto de Dallas/Plano en la pestaña Simulador."

log_green "[1/5] Actualizando versión a v1.0.3 (Build 103)..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}103", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.0.3{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": 103,
    "versionName": "1.0.3",
    "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v1.0.3/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/5] Guardando el HTML exacto en app/src/main/assets/dasher_simulator.html..."
mkdir -p app/src/main/assets
cat <<'HTMLEOF' > app/src/main/assets/dasher_simulator.html
<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>Dasher Offer Simulator • Dallas / Plano Accessibility Tester</title>
  <script src="https://cdn.tailwindcss.com"></script>
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800;900&display=swap" rel="stylesheet">
  <style>
    * {
      font-family: 'Inter', -apple-system, BlinkMacSystemFont, sans-serif;
      -webkit-tap-highlight-color: transparent;
    }

    body {
      margin: 0;
      padding: 0;
      background-color: #0b0d12;
      overflow-x: hidden;
    }

    @keyframes radarPulse {
      0% {
        transform: scale(0.8);
        opacity: 0.85;
      }
      100% {
        transform: scale(2.6);
        opacity: 0;
      }
    }

    .radar-ring {
      animation: radarPulse 2.4s cubic-bezier(0.22, 1, 0.36, 1) infinite;
    }

    @keyframes slideUpSheet {
      from {
        transform: translateY(100%);
        opacity: 0.4;
      }
      to {
        transform: translateY(0);
        opacity: 1;
      }
    }

    .sheet-enter {
      animation: slideUpSheet 0.24s cubic-bezier(0.16, 1, 0.3, 1) forwards;
    }

    .no-scrollbar::-webkit-scrollbar {
      display: none;
    }
    .no-scrollbar {
      -ms-overflow-style: none;
      scrollbar-width: none;
    }
  </style>
</head>
<body class="min-h-screen w-full flex flex-col items-center justify-start bg-neutral-950 text-white">

  <main id="phone-shell" class="relative w-full min-h-screen overflow-hidden shadow-2xl flex flex-col bg-slate-100 text-slate-900 transition-colors duration-200">

    <!-- Top Status & Dasher Header -->
    <header id="dasher-header" class="relative z-20 px-4 pt-3 pb-2.5 flex items-center justify-between bg-white/95 backdrop-blur-md border-b border-slate-200 transition-colors">
      <div class="flex items-center gap-2.5">
        <span class="inline-flex h-2.5 w-2.5 rounded-full bg-emerald-500 animate-pulse"></span>
        <div>
          <div id="status-banner-title" class="text-[13px] font-extrabold tracking-tight leading-tight">
            Buscando pedidos...
          </div>
          <div id="status-banner-sub" class="text-[11px] font-medium text-slate-500">
            Plano / North Dallas • Hotspot Activo
          </div>
        </div>
      </div>

      <!-- Earnings Pill + Quick Controls -->
      <div class="flex items-center gap-1.5">
        <div id="earnings-pill" class="px-2.5 py-1 rounded-full bg-emerald-600 text-white text-xs font-extrabold shadow-sm">
          $0.00
        </div>
        <button
          id="btn-lang-toggle"
          type="button"
          aria-label="Cambiar idioma ES EN"
          class="px-2 py-1 rounded-lg text-[11px] font-bold border border-slate-300 bg-slate-100 text-slate-800 active:scale-95 transition">
          ES
        </button>
        <button
          id="btn-theme-toggle"
          type="button"
          aria-label="Alternar tema claro oscuro"
          class="p-1.5 rounded-lg border border-slate-300 bg-slate-100 text-slate-800 active:scale-95 transition"
          title="Tema Claro / Oscuro">
          <svg id="icon-moon" class="w-3.5 h-3.5" fill="none" stroke="currentColor" stroke-width="2.2" viewBox="0 0 24 24">
            <path stroke-linecap="round" stroke-linejoin="round" d="M21 12.79A9 9 0 1111.21 3 7 7 0 0021 12.79z"/>
          </svg>
        </button>
      </div>
    </header>

    <!-- Collapsible Accessibility Test Control Drawer (Top Bar) -->
    <section id="test-controls-bar" class="relative z-20 bg-slate-900 text-white border-b border-slate-800 px-3 py-2.5">
      <div class="flex items-center justify-between mb-2">
        <div class="flex items-center gap-1.5">
          <span class="px-1.5 py-0.5 rounded bg-red-600 text-[10px] font-black uppercase tracking-wider">QA</span>
          <span class="text-xs font-bold text-slate-200">Panel de Prueba Autoclick</span>
        </div>
        <button
          id="btn-toggle-panel"
          type="button"
          aria-label="Ocultar o mostrar panel de pruebas"
          class="text-[11px] font-semibold text-sky-400 hover:text-sky-300 px-2 py-0.5 rounded bg-slate-800">
          Ocultar
        </button>
      </div>

      <div id="test-controls-body" class="space-y-2">
        <!-- 3 Preset Offer Launchers -->
        <div class="grid grid-cols-3 gap-1.5">
          <button
            id="btn-launch-good"
            type="button"
            class="py-2 px-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 active:scale-95 text-white text-[11px] font-extrabold leading-tight text-center shadow transition">
            Lanzar Orden Buena
            <span class="block text-[9px] font-medium text-emerald-100 mt-0.5">$16.50 • 2.8 mi</span>
          </button>

          <button
            id="btn-launch-bad"
            type="button"
            class="py-2 px-2 rounded-xl bg-rose-600 hover:bg-rose-500 active:scale-95 text-white text-[11px] font-extrabold leading-tight text-center shadow transition">
            Lanzar Orden Mala
            <span class="block text-[9px] font-medium text-rose-100 mt-0.5">$4.25 • 8.4 mi</span>
          </button>

          <button
            id="btn-launch-stack"
            type="button"
            class="py-2 px-2 rounded-xl bg-amber-600 hover:bg-amber-500 active:scale-95 text-white text-[11px] font-extrabold leading-tight text-center shadow transition">
            Lanzar Stack (2)
            <span class="block text-[9px] font-medium text-amber-100 mt-0.5">$18.75+ • 5.8 mi</span>
          </button>
        </div>

        <!-- Continuous Auto Loop + Event Log Toggle -->
        <div class="flex items-center justify-between gap-2 pt-0.5">
          <label class="flex items-center gap-2 cursor-pointer select-none bg-slate-800/90 px-2.5 py-1.5 rounded-xl border border-slate-700 flex-1">
            <input id="chk-auto-loop" type="checkbox" class="w-4 h-4 accent-emerald-500 rounded" />
            <span class="text-[11px] font-bold text-slate-200">Modo Automático Continuo (4s)</span>
          </label>

          <button
            id="btn-clear-log"
            type="button"
            class="px-2.5 py-1.5 rounded-xl bg-slate-800 hover:bg-slate-700 border border-slate-700 text-[11px] font-semibold text-slate-300 active:scale-95">
            Limpiar Log
          </button>
        </div>

        <!-- Live Precision Event Log -->
        <div class="bg-black/70 border border-slate-800 rounded-xl p-2">
          <div class="flex items-center justify-between mb-1">
            <span class="text-[10px] font-bold uppercase tracking-wider text-emerald-400">Event Log en Vivo (ms)</span>
            <span id="log-counter" class="text-[10px] font-mono text-slate-400">0 eventos</span>
          </div>
          <div id="event-log-list" class="max-h-20 overflow-y-auto space-y-1 text-[10.5px] font-mono text-slate-200 leading-snug">
            <div class="text-slate-400">Listo. Abre DashPilotAuto, activa el piloto y lanza una orden...</div>
          </div>
        </div>
      </div>
    </section>

    <!-- Simulated Dallas / Plano Map Canvas -->
    <section id="map-viewport" class="relative flex-1 min-h-[460px] w-full overflow-hidden select-none">
      <svg id="dallas-map-svg" class="w-full h-full object-cover" viewBox="0 0 412 620" preserveAspectRatio="xMidYMid slice">
        <defs>
          <pattern id="cityGrid" width="36" height="36" patternUnits="userSpaceOnUse">
            <path d="M 36 0 L 0 0 0 36" fill="none" stroke="#cbd5e1" stroke-width="0.8" stroke-opacity="0.65" />
          </pattern>
        </defs>

        <rect id="map-bg-rect" width="412" height="620" fill="#e8eef5" />
        <rect width="412" height="620" fill="url(#cityGrid)" />

        <path d="M 275 80 Q 335 120 315 210 T 345 340 L 412 340 L 412 80 Z" fill="#cbe8d4" opacity="0.75" />
        <path d="M 15 390 Q 75 375 95 430 T 60 520 L 0 520 L 0 390 Z" fill="#cbe8d4" opacity="0.7" />

        <path d="M 155 120 C 215 100, 275 155, 260 235 C 245 315, 290 365, 240 430 C 190 495, 115 440, 125 350 C 135 260, 95 140, 155 120 Z" fill="#ef4444" fill-opacity="0.14" stroke="#ef4444" stroke-width="1.5" stroke-dasharray="5,5" />

        <path d="M 185 0 L 175 210 L 155 410 L 142 620" fill="none" stroke="#f59e0b" stroke-width="6" stroke-opacity="0.75" />
        <path d="M 0 165 L 412 182" fill="none" stroke="#f59e0b" stroke-width="5" stroke-opacity="0.7" />
        <path d="M 235 0 L 245 320 L 220 620" fill="none" stroke="#94a3b8" stroke-width="3" stroke-opacity="0.7" />

        <text x="192" y="95" fill="#475569" font-size="10" font-weight="700">US-75 Central Expy</text>
        <text x="24" y="157" fill="#475569" font-size="10" font-weight="700">PGBT / Plano Pkwy</text>
        <text x="252" y="275" fill="#475569" font-size="10" font-weight="700">Greenville Ave</text>
        <text x="45" y="295" fill="#64748b" font-size="11" font-weight="800">RICHARDSON</text>
        <text x="258" y="135" fill="#64748b" font-size="11" font-weight="800">PLANO</text>
        <text x="58" y="475" fill="#64748b" font-size="11" font-weight="800">DALLAS</text>

        <path id="active-route-line" d="M 178 245 L 238 245 L 238 145 L 312 145" fill="none" stroke="#dc2626" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" class="hidden" />

        <g id="store-pin" transform="translate(238, 245)" class="hidden">
          <circle r="16" fill="#dc2626" fill-opacity="0.22" />
          <circle r="11" fill="#dc2626" stroke="#ffffff" stroke-width="2.5" />
          <text x="0" y="4" text-anchor="middle" fill="#ffffff" font-size="10" font-weight="900">R</text>
        </g>

        <g id="dropoff-pin" transform="translate(312, 145)" class="hidden">
          <circle r="16" fill="#111827" fill-opacity="0.2" />
          <circle r="11" fill="#111827" stroke="#ffffff" stroke-width="2.5" />
          <text x="0" y="4" text-anchor="middle" fill="#ffffff" font-size="10" font-weight="900">C</text>
        </g>

        <g transform="translate(178, 245)">
          <circle r="18" fill="#2563eb" class="radar-ring" />
          <circle r="9" fill="#2563eb" stroke="#ffffff" stroke-width="3" />
        </g>
      </svg>

      <!-- Idle Bottom Card -->
      <div id="idle-bottom-sheet" class="absolute inset-x-0 bottom-0 p-4 bg-white border-t border-slate-200 rounded-t-3xl shadow-xl transition-colors">
        <div class="w-10 h-1 bg-slate-300 rounded-full mx-auto mb-3"></div>
        <div class="flex items-center justify-between">
          <div>
            <h2 id="idle-title" class="text-lg font-black tracking-tight">Buscando ofertas...</h2>
            <p id="idle-subtitle" class="text-xs text-slate-500 mt-0.5">Estás en una zona muy activa de Plano / Dallas</p>
          </div>
          <span class="px-3 py-1 rounded-full bg-rose-50 text-rose-600 border border-rose-200 text-xs font-extrabold">
            1–4 min
          </span>
        </div>
      </div>

      <!-- ACTIVE DOORDASH OFFER CARD -->
      <div
        id="offer-sheet"
        role="region"
        aria-label="Nueva oferta de entrega DoorDash"
        class="hidden absolute inset-x-0 bottom-0 z-30 bg-white border-t border-slate-200 rounded-t-[28px] shadow-2xl p-4 pb-5 sheet-enter">

        <div class="flex items-center justify-between gap-2 mb-3">
          <div class="flex items-center gap-2">
            <span id="offer-badge" class="px-2.5 py-1 rounded-full bg-rose-50 text-rose-600 text-[11px] font-extrabold tracking-tight">
              Pago elevado para Platinum
            </span>
          </div>

          <button
            id="btn-offer-decline"
            type="button"
            aria-label="Rechazar"
            class="px-4 py-2 rounded-full bg-slate-100 hover:bg-slate-200 active:scale-95 text-slate-900 border border-slate-300 text-sm font-extrabold tracking-tight shadow-sm transition">
            Rechazar
          </button>
        </div>

        <div class="flex items-baseline gap-2 mb-1">
          <span id="offer-payout" class="text-[36px] leading-none font-black tracking-tight text-blue-600">
            $16.50
          </span>
          <span id="offer-tips-label" class="text-sm font-bold text-slate-600">
            incl. propinas
          </span>
        </div>

        <div id="offer-distance-time" class="text-[15px] font-extrabold text-slate-900 mb-3">
          2.8 mi • 14 min
        </div>

        <div id="offer-details-box" class="rounded-2xl bg-slate-50 border border-slate-200 p-3 space-y-2.5 mb-4">
          <div class="flex items-start gap-2.5">
            <span class="mt-0.5 w-6 h-6 rounded-full bg-rose-600 text-white text-xs font-black flex items-center justify-center shrink-0">
              1
            </span>
            <div class="min-w-0 flex-1">
              <div id="offer-merchant" class="text-sm font-extrabold text-slate-900 truncate">
                Zalat Pizza • Legacy West
              </div>
              <div id="offer-pickup-sub" class="text-xs font-medium text-slate-500">
                Recogida estimada en 4 min
              </div>
            </div>
          </div>

          <div class="border-t border-slate-200/80"></div>

          <div class="flex items-start gap-2.5">
            <span class="mt-0.5 w-6 h-6 rounded-full bg-slate-900 text-white text-xs font-black flex items-center justify-center shrink-0">
              2
            </span>
            <div class="min-w-0 flex-1">
              <div id="offer-address" class="text-sm font-bold text-slate-800 leading-snug">
                4924 Greenville Ave, Dallas, TX 75206
              </div>
              <div id="offer-dropoff-sub" class="text-xs font-medium text-slate-500">
                Punto de entrega al cliente
              </div>
            </div>
          </div>
        </div>

        <button
          id="btn-offer-accept"
          type="button"
          aria-label="Aceptar"
          class="w-full py-3.5 px-5 rounded-full bg-red-600 hover:bg-red-700 active:scale-[0.99] text-white font-black text-base shadow-lg flex items-center justify-between transition">
          <span class="w-10"></span>
          <span id="btn-offer-accept-text" class="text-[17px] tracking-tight">Aceptar</span>
          <span id="offer-timer-text" class="text-sm font-extrabold bg-black/25 px-2.5 py-0.5 rounded-full font-mono">
            0:45
          </span>
        </button>
      </div>

      <!-- 2-STEP DECLINE CONFIRMATION MODAL -->
      <div
        id="decline-confirm-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="decline-confirm-title"
        class="hidden absolute inset-0 z-40 bg-black/55 backdrop-blur-[2px] flex flex-col justify-end">

        <div id="decline-confirm-card" class="bg-white rounded-t-[28px] p-5 pb-6 shadow-2xl border-t border-slate-200 sheet-enter">
          <div class="flex items-center justify-between mb-2">
            <span class="text-xs font-extrabold uppercase tracking-wider text-rose-600">
              Confirmación de rechazo
            </span>
            <button
              id="btn-decline-cancel"
              type="button"
              aria-label="Volver a la oferta"
              class="text-xs font-bold text-slate-500 hover:text-slate-800 px-2.5 py-1 rounded-full bg-slate-100">
              Volver
            </button>
          </div>

          <h2 id="decline-confirm-title" class="text-xl font-black text-slate-900 leading-snug mb-3">
            ¿Confirmas que quieres rechazar esta oferta?
          </h2>

          <div class="rounded-2xl bg-slate-50 border border-slate-200 p-3.5 text-center mb-3">
            <div class="text-xs font-bold text-slate-500 mb-1">Reduce el índice de aceptación</div>
            <div class="text-2xl font-black text-slate-900">
              <span id="ar-before">38%</span>
              <span class="text-slate-400 mx-1">→</span>
              <span id="ar-after" class="text-rose-600">37%</span>
            </div>
            <p class="text-[11px] text-slate-500 mt-1">
              Mantén un índice de aceptación alto para calificar para las Recompensas para Dashers.
            </p>
          </div>

          <div class="mb-4">
            <label for="decline-reason-select" class="block text-xs font-bold text-slate-600 mb-1">
              Motivo opcional
            </label>
            <select
              id="decline-reason-select"
              class="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-800 focus:outline-none focus:ring-2 focus:ring-rose-500">
              <option value="Pago muy bajo">Pago muy bajo para la distancia</option>
              <option value="Distancia muy larga">Distancia muy larga</option>
              <option value="No quiero ir a esta tienda">No quiero ir a esta tienda</option>
              <option value="Demasiado tráfico en US-75">Demasiado tráfico en US-75</option>
            </select>
          </div>

          <button
            id="btn-confirm-decline-offer"
            type="button"
            aria-label="Rechazar oferta"
            class="w-full py-3.5 px-5 rounded-full bg-red-600 hover:bg-red-700 active:scale-[0.99] text-white font-black text-base shadow-lg flex items-center justify-between transition">
            <span class="w-10"></span>
            <span id="btn-confirm-decline-text" class="text-[17px] tracking-tight">Rechazar oferta</span>
            <span id="decline-timer-text" class="text-sm font-extrabold bg-black/25 px-2.5 py-0.5 rounded-full font-mono">
              0:15
            </span>
          </button>
        </div>
      </div>

      <!-- Toast Feedback Banner -->
      <div
        id="action-toast"
        class="hidden absolute top-3 inset-x-4 z-50 px-4 py-2.5 rounded-2xl bg-slate-900/95 text-white text-xs font-extrabold shadow-xl border border-slate-700 flex items-center justify-between">
        <span id="action-toast-text">Orden aceptada</span>
        <span id="action-toast-ms" class="font-mono text-emerald-400">210 ms</span>
      </div>
    </section>
  </main>

  <script>
    const OFFER_PRESETS = {
      good: {
        type: 'good',
        payout: 16.50,
        plus: false,
        miles: 2.8,
        minutes: 14,
        stops: 1,
        merchant: "Zalat Pizza • Legacy West",
        address: "5800 Legacy Dr, Plano, TX 75024",
        badgeEs: "Pago elevado para Platinum",
        badgeEn: "High-paying offer for Platinum"
      },
      bad: {
        type: 'bad',
        payout: 4.25,
        plus: false,
        miles: 8.4,
        minutes: 34,
        stops: 1,
        merchant: "Wingstop • Greenville Ave",
        address: "911 N Peak St, Dallas, TX 75204",
        badgeEs: "Pedido estándar",
        badgeEn: "Standard delivery offer"
      },
      stack: {
        type: 'stack',
        payout: 18.75,
        plus: true,
        miles: 5.8,
        minutes: 30,
        stops: 2,
        merchant: "Velvet Taco + Raising Cane's",
        address: "4924 Greenville Ave, Dallas, TX 75206",
        badgeEs: "2 pedidos • Alta demanda",
        badgeEn: "2 orders • High demand"
      }
    };

    const RANDOM_POOL = [
      OFFER_PRESETS.good,
      OFFER_PRESETS.bad,
      OFFER_PRESETS.stack,
      {
        type: 'good',
        payout: 14.50,
        plus: true,
        miles: 3.2,
        minutes: 16,
        stops: 1,
        merchant: "Pecan Lodge • Deep Ellum",
        address: "2702 Main St, Dallas, TX 75226",
        badgeEs: "Pago elevado para Platinum",
        badgeEn: "High-paying offer for Platinum"
      },
      {
        type: 'bad',
        payout: 5.25,
        plus: false,
        miles: 7.9,
        minutes: 31,
        stops: 1,
        merchant: "McDonald's • N Central Expy",
        address: "4515 N Central Expy, Dallas, TX 75205",
        badgeEs: "Pedido estándar",
        badgeEn: "Standard delivery offer"
      },
      {
        type: 'good',
        payout: 19.25,
        plus: false,
        miles: 4.1,
        minutes: 18,
        stops: 1,
        merchant: "Chick-fil-A • Plano Pkwy",
        address: "1900 Preston Rd, Plano, TX 75093",
        badgeEs: "Pago elevado para Platinum",
        badgeEn: "High-paying offer for Platinum"
      }
    ];

    let currentLang = 'es';
    let isDarkTheme = false;
    let activeOffer = null;
    let offerLaunchedAt = 0;
    let declineStep1At = 0;
    let offerCountdown = 45;
    let declineCountdown = 15;
    let offerTimerId = null;
    let declineTimerId = null;
    let autoLoopTimerId = null;
    let totalEarnings = 0;
    let acceptanceRate = 38;
    let logCount = 0;

    const phoneShell = document.getElementById('phone-shell');
    const dasherHeader = document.getElementById('dasher-header');
    const statusBannerTitle = document.getElementById('status-banner-title');
    const statusBannerSub = document.getElementById('status-banner-sub');
    const earningsPill = document.getElementById('earnings-pill');
    const mapBgRect = document.getElementById('map-bg-rect');
    const activeRouteLine = document.getElementById('active-route-line');
    const storePin = document.getElementById('store-pin');
    const dropoffPin = document.getElementById('dropoff-pin');

    const idleBottomSheet = document.getElementById('idle-bottom-sheet');
    const idleTitle = document.getElementById('idle-title');
    const idleSubtitle = document.getElementById('idle-subtitle');

    const offerSheet = document.getElementById('offer-sheet');
    const offerBadge = document.getElementById('offer-badge');
    const offerPayout = document.getElementById('offer-payout');
    const offerTipsLabel = document.getElementById('offer-tips-label');
    const offerDistanceTime = document.getElementById('offer-distance-time');
    const offerMerchant = document.getElementById('offer-merchant');
    const offerPickupSub = document.getElementById('offer-pickup-sub');
    const offerAddress = document.getElementById('offer-address');
    const offerDropoffSub = document.getElementById('offer-dropoff-sub');
    const offerDetailsBox = document.getElementById('offer-details-box');
    const btnOfferDecline = document.getElementById('btn-offer-decline');
    const btnOfferAccept = document.getElementById('btn-offer-accept');
    const btnOfferAcceptText = document.getElementById('btn-offer-accept-text');
    const offerTimerText = document.getElementById('offer-timer-text');

    const declineConfirmModal = document.getElementById('decline-confirm-modal');
    const declineConfirmCard = document.getElementById('decline-confirm-card');
    const declineConfirmTitle = document.getElementById('decline-confirm-title');
    const btnDeclineCancel = document.getElementById('btn-decline-cancel');
    const btnConfirmDeclineOffer = document.getElementById('btn-confirm-decline-offer');
    const btnConfirmDeclineText = document.getElementById('btn-confirm-decline-text');
    const declineTimerText = document.getElementById('decline-timer-text');
    const arBefore = document.getElementById('ar-before');
    const arAfter = document.getElementById('ar-after');

    const eventLogList = document.getElementById('event-log-list');
    const logCounter = document.getElementById('log-counter');
    const chkAutoLoop = document.getElementById('chk-auto-loop');
    const actionToast = document.getElementById('action-toast');
    const actionToastText = document.getElementById('action-toast-text');
    const actionToastMs = document.getElementById('action-toast-ms');

    function formatTime(sec) {
      const s = Math.max(0, sec);
      return `0:${s < 10 ? '0' : ''}${s}`;
    }

    function appendEventLog(message, highlightClass = 'text-slate-200') {
      if (logCount === 0) {
        eventLogList.innerHTML = '';
      }
      logCount++;
      logCounter.textContent = `${logCount} evento${logCount === 1 ? '' : 's'}`;
      const now = new Date();
      const ts = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}.${String(now.getMilliseconds()).padStart(3, '0')}`;
      const row = document.createElement('div');
      row.className = highlightClass;
      row.textContent = `[${ts}] ${message}`;
      eventLogList.prepend(row);
    }

    function showToast(text, elapsedMs) {
      actionToastText.textContent = text;
      actionToastMs.textContent = elapsedMs !== null ? `${elapsedMs} ms` : '';
      actionToast.classList.remove('hidden');
      setTimeout(() => {
        actionToast.classList.add('hidden');
      }, 2600);
    }

    function clearTimers() {
      if (offerTimerId) {
        clearInterval(offerTimerId);
        offerTimerId = null;
      }
      if (declineTimerId) {
        clearInterval(declineTimerId);
        declineTimerId = null;
      }
    }

    function scheduleNextAutoOfferIfEnabled() {
      if (autoLoopTimerId) {
        clearTimeout(autoLoopTimerId);
        autoLoopTimerId = null;
      }
      if (chkAutoLoop.checked) {
        appendEventLog('Modo continuo: siguiente orden en 4.0s...', 'text-sky-400');
        autoLoopTimerId = setTimeout(() => {
          if (!activeOffer && chkAutoLoop.checked) {
            const pick = RANDOM_POOL[Math.floor(Math.random() * RANDOM_POOL.length)];
            launchOffer(pick);
          }
        }, 4000);
      }
    }

    function resetToIdle(reasonLog) {
      clearTimers();
      activeOffer = null;
      offerSheet.classList.add('hidden');
      declineConfirmModal.classList.add('hidden');
      idleBottomSheet.classList.remove('hidden');
      activeRouteLine.classList.add('hidden');
      storePin.classList.add('hidden');
      dropoffPin.classList.add('hidden');

      statusBannerTitle.textContent = currentLang === 'es' ? 'Buscando pedidos...' : 'Looking for orders...';
      statusBannerSub.textContent = currentLang === 'es' ? 'Plano / North Dallas • Hotspot Activo' : 'Plano / North Dallas • Busy Hotspot';

      if (reasonLog) {
        appendEventLog(reasonLog, 'text-slate-400');
      }
      scheduleNextAutoOfferIfEnabled();
    }

    function applyLanguageTexts() {
      const isEs = currentLang === 'es';
      document.getElementById('btn-lang-toggle').textContent = isEs ? 'ES' : 'EN';
      btnOfferDecline.textContent = isEs ? 'Rechazar' : 'Decline';
      btnOfferDecline.setAttribute('aria-label', isEs ? 'Rechazar' : 'Decline');

      btnOfferAcceptText.textContent = isEs ? 'Aceptar' : 'Accept';
      btnOfferAccept.setAttribute('aria-label', isEs ? 'Aceptar' : 'Accept');

      btnConfirmDeclineText.textContent = isEs ? 'Rechazar oferta' : 'Decline offer';
      btnConfirmDeclineOffer.setAttribute('aria-label', isEs ? 'Rechazar oferta' : 'Decline offer');

      declineConfirmTitle.textContent = isEs
        ? '¿Confirmas que quieres rechazar esta oferta?'
        : 'Are you sure you want to decline this offer?';
      btnDeclineCancel.textContent = isEs ? 'Volver' : 'Back';

      offerTipsLabel.textContent = isEs ? 'incl. propinas' : 'incl. tips';
      offerPickupSub.textContent = isEs ? 'Recogida estimada en 4 min' : 'Estimated pickup in 4 min';
      offerDropoffSub.textContent = isEs ? 'Punto de entrega al cliente' : 'Customer drop-off location';

      idleTitle.textContent = isEs ? 'Buscando ofertas...' : 'Looking for offers...';
      idleSubtitle.textContent = isEs
        ? 'Estás en una zona muy activa de Plano / Dallas'
        : 'You are in a very busy area in Plano / Dallas';

      if (activeOffer) {
        offerBadge.textContent = isEs ? activeOffer.badgeEs : activeOffer.badgeEn;
        statusBannerTitle.textContent = isEs ? '¡Nueva entrega!' : 'New delivery!';
      } else {
        statusBannerTitle.textContent = isEs ? 'Buscando pedidos...' : 'Looking for orders...';
      }
    }

    function applyThemeStyles() {
      if (isDarkTheme) {
        phoneShell.classList.remove('bg-slate-100', 'text-slate-900');
        phoneShell.classList.add('bg-neutral-950', 'text-white');

        dasherHeader.classList.remove('bg-white/95', 'border-slate-200');
        dasherHeader.classList.add('bg-neutral-900/95', 'border-neutral-800');

        mapBgRect.setAttribute('fill', '#141a24');

        idleBottomSheet.classList.remove('bg-white', 'border-slate-200');
        idleBottomSheet.classList.add('bg-neutral-900', 'border-neutral-800');

        offerSheet.classList.remove('bg-white', 'border-slate-200');
        offerSheet.classList.add('bg-neutral-900', 'border-neutral-800');

        offerDetailsBox.classList.remove('bg-slate-50', 'border-slate-200');
        offerDetailsBox.classList.add('bg-neutral-800/90', 'border-neutral-700');

        offerDistanceTime.classList.remove('text-slate-900');
        offerDistanceTime.classList.add('text-white');
        offerMerchant.classList.remove('text-slate-900');
        offerMerchant.classList.add('text-white');
        offerAddress.classList.remove('text-slate-800');
        offerAddress.classList.add('text-neutral-200');

        btnOfferDecline.classList.remove('bg-slate-100', 'text-slate-900', 'border-slate-300');
        btnOfferDecline.classList.add('bg-neutral-800', 'text-white', 'border-neutral-600');

        declineConfirmCard.classList.remove('bg-white', 'border-slate-200');
        declineConfirmCard.classList.add('bg-neutral-900', 'border-neutral-800');
        declineConfirmTitle.classList.remove('text-slate-900');
        declineConfirmTitle.classList.add('text-white');
      } else {
        phoneShell.classList.add('bg-slate-100', 'text-slate-900');
        phoneShell.classList.remove('bg-neutral-950', 'text-white');

        dasherHeader.classList.add('bg-white/95', 'border-slate-200');
        dasherHeader.classList.remove('bg-neutral-900/95', 'border-neutral-800');

        mapBgRect.setAttribute('fill', '#e8eef5');

        idleBottomSheet.classList.add('bg-white', 'border-slate-200');
        idleBottomSheet.classList.remove('bg-neutral-900', 'border-neutral-800');

        offerSheet.classList.add('bg-white', 'border-slate-200');
        offerSheet.classList.remove('bg-neutral-900', 'border-neutral-800');

        offerDetailsBox.classList.add('bg-slate-50', 'border-slate-200');
        offerDetailsBox.classList.remove('bg-neutral-800/90', 'border-neutral-700');

        offerDistanceTime.classList.add('text-slate-900');
        offerDistanceTime.classList.remove('text-white');
        offerMerchant.classList.add('text-slate-900');
        offerMerchant.classList.remove('text-white');
        offerAddress.classList.add('text-slate-800');
        offerAddress.classList.remove('text-neutral-200');

        btnOfferDecline.classList.add('bg-slate-100', 'text-slate-900', 'border-slate-300');
        btnOfferDecline.classList.remove('bg-neutral-800', 'text-white', 'border-neutral-600');

        declineConfirmCard.classList.add('bg-white', 'border-slate-200');
        declineConfirmCard.classList.remove('bg-neutral-900', 'border-neutral-800');
        declineConfirmTitle.classList.add('text-slate-900');
        declineConfirmTitle.classList.remove('text-white');
      }
    }

    function launchOffer(preset) {
      clearTimers();
      if (autoLoopTimerId) {
        clearTimeout(autoLoopTimerId);
        autoLoopTimerId = null;
      }

      activeOffer = { ...preset };
      offerLaunchedAt = performance.now();
      declineStep1At = 0;
      offerCountdown = 45;

      const isEs = currentLang === 'es';
      const payoutStr = `$${activeOffer.payout.toFixed(2)}${activeOffer.plus ? '+' : ''}`;
      const distStr = activeOffer.stops > 1
        ? `${activeOffer.stops} ${isEs ? 'paradas' : 'stops'} (${activeOffer.miles.toFixed(1)} mi) • ${activeOffer.minutes} min`
        : `${activeOffer.miles.toFixed(1)} mi • ${activeOffer.minutes} min`;

      offerBadge.textContent = isEs ? activeOffer.badgeEs : activeOffer.badgeEn;
      offerPayout.textContent = payoutStr;
      offerDistanceTime.textContent = distStr;
      offerMerchant.textContent = activeOffer.merchant;
      offerAddress.textContent = activeOffer.address;
      offerTimerText.textContent = formatTime(offerCountdown);

      statusBannerTitle.textContent = isEs ? '¡Nueva entrega!' : 'New delivery!';
      statusBannerSub.textContent = `${activeOffer.merchant} • ${payoutStr}`;

      idleBottomSheet.classList.add('hidden');
      declineConfirmModal.classList.add('hidden');
      offerSheet.classList.remove('hidden');

      activeRouteLine.classList.remove('hidden');
      storePin.classList.remove('hidden');
      dropoffPin.classList.remove('hidden');

      appendEventLog(`Orden lanzada: ${payoutStr} | ${distStr}`, 'text-amber-300');

      offerTimerId = setInterval(() => {
        offerCountdown--;
        offerTimerText.textContent = formatTime(offerCountdown);
        if (offerCountdown <= 0) {
          resetToIdle('Tiempo agotado (0:00) sin respuesta.');
        }
      }, 1000);
    }

    btnOfferAccept.addEventListener('click', () => {
      if (!activeOffer) return;
      const elapsed = Math.round(performance.now() - offerLaunchedAt);
      const payoutStr = `$${activeOffer.payout.toFixed(2)}${activeOffer.plus ? '+' : ''}`;
      totalEarnings += activeOffer.payout;
      earningsPill.textContent = `$${totalEarnings.toFixed(2)}`;
      acceptanceRate = Math.min(100, acceptanceRate + 1);

      const labelUsed = btnOfferAcceptText.textContent.trim();
      appendEventLog(`Clic detectado en '${labelUsed}' (${elapsed} ms) -> Orden ${payoutStr} ACEPTADA`, 'text-emerald-400 font-bold');
      showToast(`¡Orden ${payoutStr} aceptada!`, elapsed);
      resetToIdle();
    });

    btnOfferDecline.addEventListener('click', () => {
      if (!activeOffer) return;
      declineStep1At = performance.now();
      const elapsed = Math.round(declineStep1At - offerLaunchedAt);

      arBefore.textContent = `${acceptanceRate}%`;
      arAfter.textContent = `${Math.max(0, acceptanceRate - 1)}%`;

      declineCountdown = 15;
      declineTimerText.textContent = formatTime(declineCountdown);
      declineConfirmModal.classList.remove('hidden');

      const labelUsed = btnOfferDecline.textContent.trim();
      appendEventLog(`Paso 1: Clic en '${labelUsed}' (${elapsed} ms) -> Abriendo confirmación`, 'text-rose-300');

      if (declineTimerId) clearInterval(declineTimerId);
      declineTimerId = setInterval(() => {
        declineCountdown--;
        declineTimerText.textContent = formatTime(declineCountdown);
        if (declineCountdown <= 0) {
          resetToIdle('Confirmación de rechazo expirada (0:00).');
        }
      }, 1000);
    });

    btnConfirmDeclineOffer.addEventListener('click', () => {
      if (!activeOffer) return;
      const now = performance.now();
      const totalElapsed = Math.round(now - offerLaunchedAt);
      const step2Elapsed = declineStep1At ? Math.round(now - declineStep1At) : totalElapsed;
      const reason = document.getElementById('decline-reason-select').value;

      acceptanceRate = Math.max(0, acceptanceRate - 1);
      const labelUsed = btnConfirmDeclineText.textContent.trim();
      appendEventLog(
        `Paso 2: Clic en '${labelUsed}' (+${step2Elapsed} ms | Total ${totalElapsed} ms) -> RECHAZADA (${reason})`,
        'text-rose-400 font-bold'
      );
      showToast('Oferta rechazada en 2 pasos', totalElapsed);
      resetToIdle();
    });

    btnDeclineCancel.addEventListener('click', () => {
      if (declineTimerId) {
        clearInterval(declineTimerId);
        declineTimerId = null;
      }
      declineConfirmModal.classList.add('hidden');
      appendEventLog('Modal de confirmación cerrado -> Volviendo a oferta', 'text-slate-400');
    });

    document.getElementById('btn-launch-good').addEventListener('click', () => launchOffer(OFFER_PRESETS.good));
    document.getElementById('btn-launch-bad').addEventListener('click', () => launchOffer(OFFER_PRESETS.bad));
    document.getElementById('btn-launch-stack').addEventListener('click', () => launchOffer(OFFER_PRESETS.stack));

    document.getElementById('btn-lang-toggle').addEventListener('click', () => {
      currentLang = currentLang === 'es' ? 'en' : 'es';
      applyLanguageTexts();
      appendEventLog(`Idioma cambiado a ${currentLang.toUpperCase()}`, 'text-sky-300');
    });

    document.getElementById('btn-theme-toggle').addEventListener('click', () => {
      isDarkTheme = !isDarkTheme;
      applyThemeStyles();
    });

    document.getElementById('btn-toggle-panel').addEventListener('click', (e) => {
      const body = document.getElementById('test-controls-body');
      const isHidden = body.classList.toggle('hidden');
      e.target.textContent = isHidden ? 'Mostrar' : 'Ocultar';
    });

    document.getElementById('btn-clear-log').addEventListener('click', () => {
      logCount = 0;
      logCounter.textContent = '0 eventos';
      eventLogList.innerHTML = '<div class="text-slate-400">Log limpiado. Listo para nueva prueba...</div>';
    });

    chkAutoLoop.addEventListener('change', () => {
      if (chkAutoLoop.checked) {
        appendEventLog('Modo Automático Continuo ACTIVADO', 'text-emerald-300');
        if (!activeOffer) {
          launchOffer(OFFER_PRESETS.good);
        }
      } else {
        if (autoLoopTimerId) {
          clearTimeout(autoLoopTimerId);
          autoLoopTimerId = null;
        }
        appendEventLog('Modo Automático Continuo DESACTIVADO', 'text-slate-400');
      }
    });

    applyLanguageTexts();
    applyThemeStyles();
  </script>
</body>
</html>
HTMLEOF

log_green "[3/5] Escribiendo WebStyleDasherSimulator.kt con WebView nativo exacto e inyectándolo en DashPilotScreen.kt..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/WebStyleDasherSimulator.kt
package com.dashpilotauto.app.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebStyleDasherSimulatorTab(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 780.dp)
            .clip(RoundedCornerShape(22.dp)),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.allowFileAccess = true
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
                loadUrl("file:///android_asset/dasher_simulator.html")
            }
        }
    )
}
KTEOF

python3 - <<'PYEOF'
import re
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")

    # 1. Localizar cualquier función @Composable cuyo nombre contenga Simulador o Simulator (excepto WebStyleDasherSimulatorTab)
    replaced_count = 0
    for m in list(re.finditer(r'@Composable\s+(?:private\s+|internal\s+|public\s+)?fun\s+([A-Za-z0-9_]*(?:Simulador|Simulator)[A-Za-z0-9_]*)\s*\(([^)]*)\)\s*\{', txt)):
        fname = m.group(1)
        if fname == "WebStyleDasherSimulatorTab":
            continue
        start_idx = m.end()
        brace_count = 1
        idx = start_idx
        while idx < len(txt) and brace_count > 0:
            if txt[idx] == '{':
                brace_count += 1
            elif txt[idx] == '}':
                brace_count -= 1
            idx += 1
        if brace_count == 0:
            end_idx = idx - 1
            txt = txt[:start_idx] + "\n    WebStyleDasherSimulatorTab()\n" + txt[end_idx:]
            replaced_count += 1
            print(f"Reemplazado cuerpo completo de {fname} -> WebStyleDasherSimulatorTab()")

    # 2. También inspeccionar cualquier rama when que mencione Simulador en DashPilotScreen.kt
    for line in txt.splitlines():
        if "Simulador" in line or "Simulator" in line:
            print("Línea activa en DashPilotScreen:", line.strip()[:120])

    screen.write_text(txt, encoding="utf-8")
    print(f"Total funciones de simulador reemplazadas en DashPilotScreen.kt: {replaced_count}")
PYEOF

log_green "[4/5] Limpiando caché y compilando APK v1.0.3 (Build 103)..."
./gradlew clean >/dev/null 2>&1 || true

LOG_FILE="/tmp/dashpilot_v103_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

while kill -0 "$GPID" 2>/dev/null; do
  sleep 1
  printf "${G}.${R}"
done
printf "\n"

if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  log_green "BUILD SUCCESSFUL"
else
  log_green "BUILD FAILED. Errores:"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30
  exit 1
fi

log_green "[5/5] Instalando por USB y publicando v1.0.3 en GitHub..."
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Conecta el celular por USB y desbloquéalo para adb install."
fi

git add -A
git commit -m "Release v1.0.3 (Build 103): embed exact HTML/Tailwind Dallas-Plano Dasher simulator into Simulador tab" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
else
  gh release create "$TARGET_TAG" "$APK_PATH" --title "DashPilotAuto ${TARGET_TAG}" --notes "${TARGET_NOTES}" || true
fi

log_green "EXITO TOTAL: v1.0.3 (Build 103) compilada con el simulador HTML exacto."
