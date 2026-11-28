import type { Schema } from '@/api/types'

export const BAND_LABEL: Record<Schema<'RiskBand'>, string> = { VERY_LOW: 'Very low', LOW: 'Low', MODERATE: 'Moderate', MODERATE_HIGH: 'Moderate to high', HIGH: 'High' }

export const FLAG_TEXT: Record<Schema<'RiskProfileFlag'>, { text: string; question?: string }> = {
  B1_B2_CONFLICT: { text: 'You said you would hold through a 40 % fall, but you sold everything in the last big fall. We used the more cautious answer.', question: 'B1' },
  LADDER_GAP: { text: 'You took a riskier bet but turned down an easier one. Check those three choices.', question: 'B3' },
  SCORE_GAP: { text: 'What this account can afford and what you can stomach are far apart. The lower one sets your tolerance.' },
  SAME_ANSWERS: { text: 'Every answer was the same option, so treat this result as low confidence.', question: 'A1' },
  NEVER_INVESTED: { text: 'You have not lived through a market fall yet, so your answers about losses are less reliable.', question: 'B2' },
}

export const dismissedKey = (accountId: number) => `finrisk.wizard.dismissed.${accountId}`
