import type { Schema } from '@/api/types'
import { correlation, drawdown, monteCarlo, overlap, portfolio } from './accounts'
import { riskContributions } from './xray'

type Q = Schema<'Question'>
const five = (labels: string[]) => labels.map((label, i) => ({ id: String(i), label, points: i }))
const bet = [{ id: 'sure', label: 'The sure 5 %', points: 0 }, { id: 'chance', label: 'The even chance', points: 4 }]

/** docs/risk-profile.md, version 1. Points 0 (least tolerant) to 4. */
export const QUESTIONNAIRE: Schema<'Questionnaire'> = {
  version: 1, estimatedMinutes: 4,
  disclaimer: 'A planning aid, not investment advice or a suitability test.',
  parts: [
    { id: 'A', title: 'What this account can afford', scores: 'CAPACITY' },
    { id: 'B', title: 'What you can stomach', scores: 'WILLINGNESS' },
    { id: 'C', title: 'What you want from this account', scores: 'WILLINGNESS' },
  ],
  questions: ([
    { id: 'A1', part: 'A', text: 'When will you first need to take money out of this account?', options: five(['Under 2 years', '2 to 5 years', '5 to 10 years', '10 to 20 years', 'Over 20 years']) },
    { id: 'A2', part: 'A', text: 'How would you cover a sudden expense of 3 months of living costs?', options: five(['I would have to sell investments', 'I would borrow', 'Savings would cover part of it', 'Savings would cover it fully', 'Savings would cover it and I would keep a cushion']) },
    { id: 'A3', part: 'A', text: 'How stable is your income over the next 5 years?', options: five(['I may lose it soon', 'It varies a lot', 'Mostly stable', 'Stable', 'Stable and likely to grow']) },
    { id: 'A4', part: 'A', text: 'What share of everything you own does this account hold?', options: five(['Over 75 %', '50 to 75 %', '25 to 50 %', '10 to 25 %', 'Under 10 %']) },
    { id: 'A5', part: 'A', text: 'How many people depend on this money or your income?', options: five(['Several, and this money matters to them', 'One or two', 'One, partly', 'None, but I have commitments', 'None']) },
    { id: 'A6', part: 'A', text: 'Will you withdraw regularly from this account?', options: five(['Most of it soon', 'A large part each year', 'A small part each year', 'Only rarely', 'Never, it only grows']) },
    { id: 'B1', part: 'B', text: 'The account is worth 10,000. At which loss would you sell everything?', options: five(['At a 5 % loss', 'At 10 %', 'At 20 %', 'At 30 %', 'I would hold even at 40 % or more']) },
    { id: 'B2', part: 'B', text: 'Think of the last big market fall you lived through. What did you do?', note: 'If you have never invested, choose "I have never invested". It counts as less reliable.',
      options: [...five(['Sold everything', 'Sold some', 'Did nothing, but felt sick', 'Did nothing and stayed calm', 'Bought more']), { id: 'never', label: 'I have never invested', points: 1 }] },
    { id: 'B3', part: 'B', text: 'Choose one: a sure gain of 5 %, or an even chance of +20 % or −5 %?', options: bet },
    { id: 'B4', part: 'B', text: 'Choose one: a sure gain of 5 %, or an even chance of +35 % or −15 %?', options: bet },
    { id: 'B5', part: 'B', text: 'Choose one: a sure gain of 5 %, or an even chance of +60 % or −30 %?', options: bet },
    { id: 'B6', part: 'B', text: 'Your portfolio drops 15 % in one month with no news. How do you feel?', options: five(['I panic', 'I worry a lot', 'I worry a little', 'I accept it as normal', 'I see a chance to buy']) },
    { id: 'B7', part: 'B', text: 'How often do you check your balance when markets are falling?', options: five(['Many times a day', 'Daily', 'Weekly', 'Monthly', 'Rarely']) },
    { id: 'C1', part: 'C', text: 'What matters most for this account?', options: five(['Keep what I have', 'Income with little loss', 'Balanced', 'Growth with some losses', 'Highest growth, large swings are fine']) },
    { id: 'C2', part: 'C', text: 'Compared with people you know, how much risk do you take with money?', options: five(['Much less', 'Less', 'The same', 'More', 'Much more']) },
  ] as Q[]).map((q) => ({ note: null, ...q })),
}

// Configurable band table (docs/risk-profile.md). Correlation, overlap and concentration limits above LOW are app defaults.
const BANDS: { band: Schema<'RiskBand'>; upTo: number; maxDrawdown: number; targetVolatility: number; corr: number; overlap: number; largest: number; top3: number }[] = [
  { band: 'VERY_LOW', upTo: 20, maxDrawdown: 0.08, targetVolatility: 0.05, corr: 0.6, overlap: 0.4, largest: 0.1, top3: 0.25 },
  { band: 'LOW', upTo: 40, maxDrawdown: 0.14, targetVolatility: 0.08, corr: 0.6, overlap: 0.4, largest: 0.15, top3: 0.35 },
  { band: 'MODERATE', upTo: 60, maxDrawdown: 0.22, targetVolatility: 0.12, corr: 0.7, overlap: 0.5, largest: 0.2, top3: 0.45 },
  { band: 'MODERATE_HIGH', upTo: 80, maxDrawdown: 0.32, targetVolatility: 0.16, corr: 0.8, overlap: 0.6, largest: 0.25, top3: 0.55 },
  { band: 'HIGH', upTo: 100, maxDrawdown: 0.45, targetVolatility: 0.21, corr: 0.85, overlap: 0.7, largest: 0.35, top3: 0.7 },
]
const bandFor = (score: number) => BANDS.find((b) => Math.round(score) <= b.upTo)!

export class InvalidAnswers extends Error {}

/** Scores answers exactly as docs/risk-profile.md describes. */
export function score(accountId: number, req: Schema<'RiskProfileRequest'>): Schema<'RiskProfile'> {
  const pts: Record<string, number> = {}
  for (const q of QUESTIONNAIRE.questions) {
    const o = q.options.find((x) => x.id === req.answers[q.id])
    if (!o) throw new InvalidAnswers(`Answer ${q.id}`)
    pts[q.id] = o.points
  }
  const flags: Schema<'RiskProfileFlag'>[] = []
  const mean = (ids: string[]) => ids.reduce((t, id) => t + pts[id], 0) / ids.length

  if (pts.B1 === 4 && req.answers.B2 === '0') { flags.push('B1_B2_CONFLICT'); pts.B1 = Math.min(pts.B1, pts.B2) }
  if (req.answers.B2 === 'never') flags.push('NEVER_INVESTED')
  const ladder = ['B3', 'B4', 'B5'].map((id) => req.answers[id] === 'chance')
  if (ladder.some((yes, i) => yes && ladder.slice(0, i).some((y) => !y))) flags.push('LADDER_GAP')
  const ladderPoints = Math.round((ladder.filter(Boolean).length * 4) / 3)

  let capacity = (mean(['A1', 'A2', 'A3', 'A4', 'A5', 'A6']) / 4) * 100
  if (pts.A1 === 0 || pts.A2 === 0) capacity = Math.min(capacity, 40)
  const willingness = ((mean(['B1', 'B2', 'B6', 'B7']) * 0.5 + ladderPoints * 0.3 + mean(['C1', 'C2']) * 0.2) / 4) * 100
  if (Math.abs(capacity - willingness) > 30) flags.push('SCORE_GAP')
  const fiveOption = QUESTIONNAIRE.questions.filter((q) => q.options.length >= 5).map((q) => req.answers[q.id])
  if (new Set(fiveOption).size === 1) flags.push('SAME_ANSWERS')

  const tolerance = Math.min(capacity, willingness), b = bandFor(tolerance), now = new Date()
  const due = new Date(now); due.setFullYear(due.getFullYear() + 1)
  return {
    accountId, questionnaireVersion: req.questionnaireVersion, answers: req.answers,
    capacityScore: Math.round(capacity), willingnessScore: Math.round(willingness), toleranceScore: Math.round(tolerance),
    limitedBy: capacity <= willingness ? 'CAPACITY' : 'WILLINGNESS', band: b.band, maxDrawdown: b.maxDrawdown, targetVolatility: b.targetVolatility,
    flags, completedAt: now.toISOString(), reviewDueAt: due.toISOString(),
  }
}

// In-memory store for the demo. Account 1 starts with a profile; account 2 has none, so its Risk page opens the wizard.
const store = new Map<number, Schema<'RiskProfile'>>()
store.set(1, score(1, { questionnaireVersion: 1, answers: { A1: '3', A2: '3', A3: '3', A4: '2', A5: '3', A6: '3', B1: '2', B2: '2', B3: 'chance', B4: 'chance', B5: 'sure', B6: '2', B7: '2', C1: '3', C2: '2' } }))
// Saved wizard results survive reloads in the demo (placeholder mode only).
const KEY = 'finrisk.mock.riskProfiles'
try { Object.entries(JSON.parse(localStorage.getItem(KEY) ?? '{}') as Record<string, Schema<'RiskProfile'>>).forEach(([k, v]) => store.set(Number(k), v)) } catch { /* ignore */ }
export const getProfile = (id: number) => store.get(id)
export const saveProfile = (p: Schema<'RiskProfile'>) => {
  store.set(p.accountId, p)
  try { localStorage.setItem(KEY, JSON.stringify(Object.fromEntries(store))) } catch { /* ignore */ }
  return p
}

const status = (value: number | null, limit: number | null): Schema<'RiskFitRow'>['status'] =>
  value === null || limit === null ? 'UNKNOWN' : value <= limit * 0.9 ? 'WITHIN' : value <= limit ? 'NEAR' : 'ABOVE'

export function fit(id: number): Schema<'RiskFit'> | undefined {
  const p = store.get(id)
  if (!p) return undefined
  const b = BANDS.find((x) => x.band === p.band)!
  const port = portfolio(id), weights = port.holdings.map((h) => h.currentValue / port.totalHoldingsValue).sort((x, y) => y - x)
  const dd = drawdown(id), ov = overlap(id), stale = port.dataNotices.filter((n) => n.stale)
  const row = (metric: Schema<'RiskFitRow'>['metric'], label: string, value: number | null, limit: number | null, note: string | null = null): Schema<'RiskFitRow'> =>
    ({ metric, label, value, limit, status: status(value, limit), note })
  const maxOverlap = ov.pairs.length ? Math.max(...ov.pairs.map((x) => x.overlap)) : null
  return {
    accountId: id, band: p.band, toleranceScore: p.toleranceScore, limitedBy: p.limitedBy, dataNotices: port.dataNotices,
    rows: [
      row('VOLATILITY', 'Annual volatility', riskContributions(id).volatility, p.targetVolatility),
      row('MAX_DRAWDOWN', 'Largest fall, last 12 months', Math.abs(dd.maxDrawdown ?? 0), p.maxDrawdown),
      stale.length
        ? { metric: 'CURRENT_DRAWDOWN', label: 'Current fall from peak', value: null, limit: p.maxDrawdown, status: 'UNKNOWN', note: `${stale.map((n) => n.symbol).join(', ')} prices are stale, so today's value is not reliable.` }
        : row('CURRENT_DRAWDOWN', 'Current fall from peak', Math.abs(dd.currentDrawdown ?? 0), p.maxDrawdown),
      row('MONTE_CARLO_LOSS_95', 'Bad-year loss (95 %, simulated)', Math.abs(monteCarlo(id).var95), p.maxDrawdown),
      row('AVG_CORRELATION', 'Average correlation', correlation(id).averagePairwiseCorrelation ?? null, b.corr),
      maxOverlap === null ? { metric: 'MAX_ETF_OVERLAP', label: 'Largest fund overlap', value: null, limit: b.overlap, status: 'WITHIN', note: 'Fewer than two funds, so nothing overlaps.' }
        : row('MAX_ETF_OVERLAP', 'Largest fund overlap', maxOverlap, b.overlap),
      row('LARGEST_HOLDING', 'Largest single holding', weights[0] ?? null, b.largest),
      row('TOP3_WEIGHT', 'Top 3 holdings', weights.slice(0, 3).reduce((t, w) => t + w, 0), b.top3),
    ],
  }
}
