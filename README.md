# Inducement Signals — Android App

A real-time BUY/SELL confluence-signal app for Android, built from the concepts in
**Algorithm Theory** and **Inducement Cycles V2/V3**, converted into measurable,
code-checkable rules. Free data source (Binance public API — crypto pairs only,
no API key needed).

---

## ⚠️ Read this first

**No strategy is 100% accurate — including this one.** The source material itself
states an ~80% HTF-continuation rate and a "75% edge" at best, never 100%. Any
signal generator that claims zero error margin is misleading you. This app:

- Generates **signals only** — it does **not** place trades automatically.
- Will produce **losing signals**. Confluence score (e.g. "4/5") means "how many
  of the app's own rules agreed," **not** a win probability.
- Only covers **crypto pairs** via Binance (BTCUSDT, ETHUSDT, etc.) out of the box.
  For forex/XAUUSD you need to swap in a broker feed (see "Adding Forex" below).
- Requires you to **set your own stop loss / position size** based on your account
  risk tolerance — the suggested SL/TP are starting points from swing structure,
  not financial advice.

---

## What it actually detects

Each concept from the source PDFs was translated into a precise, testable rule:

| Source concept | Code rule |
|---|---|
| HTF Market Structure / bias | Last 2 swing highs + lows: higher-high & higher-low = bullish, lower-high & lower-low = bearish |
| Liquidity Sweep / "Algo Candle" trap / Inducement | Price wicks beyond a prior swing high/low, then **closes back inside** within 3 candles (rejects pure wick noise) |
| Fair Value Gap / Imbalance / Liquidity Void | Classic 3-candle FVG: candle1 high < candle3 low (bullish) or candle1 low > candle3 high (bearish) |
| Market Structure Shift / Momentum Shift | Latest candle **closes** beyond the most recent opposite swing point (not just a wick) |
| Premium / Discount | Price vs. midpoint of recent HTF range (50% split, ~5% buffer band) |
| Sessions (Asia/London/NY) | UTC hour windows, informational tag on each signal |
| 90-min cycle / "manipulation window" | First 15 minutes of each 90-min block from 00:00 UTC, flagged as a caution note |

**STRICT mode** requires all of: HTF bias + liquidity sweep + FVG + structure shift
+ correct premium/discount zone — fewer signals, higher rule-agreement.
**MEDIUM mode** requires HTF bias + liquidity sweep (the core "trap"), with FVG/
structure shift/zone scored but optional — more signals, lower bar.

---

## Project structure

```
app/src/main/java/com/inducement/signals/
├── model/        Candle, Signal, Direction, ConfluenceMode, ConfluenceReason
├── data/         BinanceClient (REST), SignalScanService (foreground polling service)
├── logic/        SwingStructure, LiquiditySweepDetector, FvgDetector,
│                 SessionClock, PremiumDiscount, ConfluenceEngine (combines all)
├── notification/ SignalNotifier (posts Android notifications)
└── ui/           MainActivity, SignalAdapter (signal history list)
```

---

## How to build it (you'll need Android Studio — this sandbox has no internet
to download Gradle/AndroidX dependencies, so the project is provided as source
ready to open)

1. Install **Android Studio** (Hedgehog or newer) on your PC.
2. Copy this whole `InducementSignals/` folder to your computer.
3. Open Android Studio → **Open** → select the `InducementSignals` folder.
4. Let Gradle sync (downloads dependencies automatically — needs internet).
5. Connect your Android phone via USB (enable Developer Options + USB
   debugging), or use an emulator.
6. Click **Run ▶**. The app installs and launches on your phone.
7. On first launch, allow the **notification permission** when prompted
   (Android 13+).

No Play Store account, no signing key, no API key needed for the Binance crypto
flow described above.

---

## Using the app

1. Enter a symbol (e.g. `BTCUSDT`, `ETHUSDT` — must exist on Binance spot).
2. Enter HTF interval (e.g. `4h`, `1d`) and LTF interval (e.g. `15m`, `5m`).
   Valid Binance intervals: `1m 3m 5m 15m 30m 1h 2h 4h 6h 8h 12h 1d 3d 1w`.
3. Choose **Strict** or **Medium** confluence mode.
4. Tap **Start Scanning**. A persistent notification shows the service is
   running in the background (Android requires this for any always-on scanner).
5. When a signal fires, you get a push notification with entry/SL/TP and the
   list of reasons. It also appears in the in-app history list.
6. Tap **Stop Scanning** to end the background service.

The service polls every 60 seconds but only evaluates once per **newly closed**
LTF candle, so you won't get duplicate alerts mid-candle.

---

## Adding Forex / XAUUSD (optional, requires a broker account)

Binance has no forex data. To add EURUSD, GBPUSD, XAUUSD, etc.:

1. Get a free **OANDA practice account** + API token (or another broker with a
   REST candle endpoint).
2. Create `OandaClient.kt` in `data/` mirroring `BinanceClient.kt`'s shape:
   same `getKlines(symbol, interval, limit): List<Candle>` signature.
3. Swap the client instance in `SignalScanService.kt`.
4. Everything else (ConfluenceEngine, detectors, UI) works unchanged because
   they only depend on the `Candle` model, not the data source.

---

## Tuning / extending

- `swingLookback` (default 2) in `ConfluenceEngine` controls how strict swing
  high/low detection is — higher = fewer, more significant swings.
- `sweepRejectionWindow` (default 3 candles) controls how quickly price must
  reject back through a swept level to count as a valid trap.
- `fvgWindow` (default 10 candles) controls how far back to look for a fresh FVG.
- Stop loss is currently `swept level ± 25% of last candle's range`; take profit
  is a fixed 2:1 reward-to-risk. Adjust in `ConfluenceEngine.evaluate()`.
- To add the 90-min/3-6-9 cycle as a hard filter (currently informational only),
  gate signal emission on `SessionClock.isInManipulationWindow()` returning false.

---

## Honest limitations

- Swing detection is fractal-based (N candles either side) — it will lag at the
  very latest candle and can repaint slightly until candles "settle."
- This is a **rule-based heuristic**, not a backtested, statistically validated
  system. Before risking real money, paper-trade it and track results yourself
  (the source material itself recommends 200 logged trades before trusting any
  edge — that advice applies here too).
- Foreground services on Android can be killed by aggressive battery optimizers
  on some phone brands (Xiaomi, Huawei, etc.) — whitelist the app in battery
  settings if notifications stop arriving.
